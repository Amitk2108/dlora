package com.amitdevstudio.dlora.torrent

import android.content.Context
import android.net.Uri
import android.util.Log
import com.amitdevstudio.dlora.data.Settings
import com.amitdevstudio.dlora.data.db.Download
import com.amitdevstudio.dlora.download.DownloadManager
import com.amitdevstudio.dlora.engine.DownloadError
import com.amitdevstudio.dlora.engine.Outcome
import java.io.File
import java.io.IOException
import java.util.concurrent.ConcurrentHashMap
import kotlinx.coroutines.delay
import okhttp3.Request
import org.libtorrent4j.AddTorrentParams
import org.libtorrent4j.AlertListener
import org.libtorrent4j.AnnounceEntry
import org.libtorrent4j.ErrorCode
import org.libtorrent4j.Priority
import org.libtorrent4j.SessionHandle
import org.libtorrent4j.SessionManager
import org.libtorrent4j.SessionParams
import org.libtorrent4j.SettingsPack
import org.libtorrent4j.TorrentFlags
import org.libtorrent4j.TorrentHandle
import org.libtorrent4j.TorrentInfo
import org.libtorrent4j.Vectors
import org.libtorrent4j.alerts.Alert
import org.libtorrent4j.alerts.AlertType
import org.libtorrent4j.alerts.SaveResumeDataAlert
import org.libtorrent4j.alerts.TorrentErrorAlert
import org.libtorrent4j.swig.error_code
import org.libtorrent4j.swig.libtorrent
import org.libtorrent4j.swig.settings_pack

/** What the user chose for a torrent; stored in [Download.extra] as "key=value" lines. */
data class TorrentChoice(val hash: String, val files: List<Int>? = null, val sequential: Boolean = false, val uploadLimitKb: Int = 0) {
    fun encode() = listOfNotNull("hash=$hash", files?.let { "files=${it.joinToString(",")}" }, if (sequential) "seq=1" else null,
        uploadLimitKb.takeIf { it > 0 }?.let { "up=$it" }).joinToString("\n")

    companion object {
        fun decode(s: String?): TorrentChoice? {
            val m = s.orEmpty().lines().mapNotNull { l -> l.indexOf('=').takeIf { it > 0 }?.let { l.substring(0, it) to l.substring(it + 1) } }.toMap()
            val hash = m["hash"] ?: return null
            return TorrentChoice(hash, m["files"]?.split(',')?.mapNotNull { it.toIntOrNull() }, m["seq"] == "1", m["up"]?.toIntOrNull() ?: 0)
        }
    }
}

/**
 * One libtorrent session for the whole app. Torrents run through the download queue like any other download;
 * their .torrent metadata and resume data live in app-private storage so a restart continues where it was.
 */
class TorrentEngine(private val context: Context, private val manager: DownloadManager, private val settings: Settings) : DownloadManager.Runner {
    private val dir = File(context.filesDir, "torrents").apply { mkdirs() }
    private val stops = ConcurrentHashMap<Long, Boolean>()
    @Volatile private var session: SessionManager? = null
    /** The last disk error per torrent: libtorrent then only uploads, so the download must say why it stopped. */
    private val fileErrors = ConcurrentHashMap<String, String>()

    private val listener = object : AlertListener {
        override fun types() = intArrayOf(
            AlertType.SAVE_RESUME_DATA.swig(), AlertType.TORRENT_ERROR.swig(), AlertType.TRACKER_ERROR.swig(),
            AlertType.TRACKER_REPLY.swig(), AlertType.LISTEN_FAILED.swig(), AlertType.DHT_BOOTSTRAP.swig(),
            AlertType.LISTEN_SUCCEEDED.swig(), AlertType.FILE_ERROR.swig(),
        )
        override fun alert(alert: Alert<*>) {
            when (alert) {
                is SaveResumeDataAlert -> runCatching {
                    val hash = alert.handle().infoHash().toHex()
                    File(dir, "$hash.resume").writeBytes(AddTorrentParams.writeResumeDataBuf(alert.params()))
                }
                is TorrentErrorAlert -> Log.w("Dlora", "torrent error: ${alert.error().message}")
                is org.libtorrent4j.alerts.TrackerErrorAlert -> Log.w("Dlora", "tracker error ${alert.trackerUrl()}: ${alert.errorMessage()} ${alert.error().message}")
                is org.libtorrent4j.alerts.TrackerReplyAlert -> Log.i("Dlora", "tracker reply: ${alert.numPeers()} peers")
                is org.libtorrent4j.alerts.ListenFailedAlert -> Log.w("Dlora", "listen failed ${alert.listenInterface()}: ${alert.error().message}")
                is org.libtorrent4j.alerts.DhtBootstrapAlert -> Log.i("Dlora", "DHT bootstrapped")
                is org.libtorrent4j.alerts.FileErrorAlert -> {
                    val hash = alert.handle().infoHash().toHex()
                    fileErrors[hash] = "${alert.error().message}: ${alert.filename()}"
                    Log.w("Dlora", "torrent file error ${hash.take(8)} ${fileErrors[hash]}")
                }
                is org.libtorrent4j.alerts.ListenSucceededAlert -> Log.i("Dlora", "torrent socket open: ${alert.address()}:${alert.port()} ${alert.socketType()}")
                else -> Unit
            }
        }
    }

    /** Starts the session on first use with the current settings. */
    @Synchronized
    fun session(): SessionManager {
        session?.let { return it }
        val pack = SettingsPack()
            .downloadRateLimit(settings.speedLimit.coerceAtMost(Int.MAX_VALUE.toLong()).toInt())
            .uploadRateLimit((settings.torrentUploadLimit * 1024).coerceAtMost(Int.MAX_VALUE.toLong()).toInt())
            .activeDownloads(settings.maxConcurrent.coerceAtLeast(1))
            .connectionsLimit(200)
        pack.setEnableDht(settings.torrentDht)
        pack.setEnableLsd(settings.torrentLsd)
        lastListen = listenInterfaces()
        Log.i("Dlora", "torrent listening on $lastListen")
        pack.listenInterfaces(lastListen)
        pack.setBoolean(settings_pack.bool_types.announce_to_all_trackers.swigValue(), settings.torrentAllTrackers)
        pack.setBoolean(settings_pack.bool_types.announce_to_all_tiers.swigValue(), settings.torrentAllTrackers)
        pack.setBoolean(settings_pack.bool_types.validate_https_trackers.swigValue(), settings.torrentValidateHttps)
        settings.torrentClientName.takeIf { it.isNotBlank() }?.let { pack.setString(settings_pack.string_types.user_agent.swigValue(), it) }
        privacy(pack)
        refreshTrackerList()
        val s = SessionManager(false)
        s.addListener(listener)
        // Plain reads and writes: libtorrent's default memory-mapped files fail on Android's shared storage (and SD cards).
        s.start(SessionParams(pack).apply { setPosixDiskIO() })
        session = s
        watchNetwork()
        applyIpFilter(s, fetch = false)
        startSeedWatch()
        return s
    }

    /** Encryption and anonymous mode, from the Torrents settings. */
    private fun privacy(pack: SettingsPack) {
        val policy = when (settings.torrentEncryption) {
            "forced" -> settings_pack.enc_policy.pe_forced
            "disabled" -> settings_pack.enc_policy.pe_disabled
            else -> settings_pack.enc_policy.pe_enabled
        }.swigValue()
        pack.setInteger(settings_pack.int_types.out_enc_policy.swigValue(), policy)
        pack.setInteger(settings_pack.int_types.in_enc_policy.swigValue(), policy)
        pack.setInteger(settings_pack.int_types.allowed_enc_level.swigValue(), settings_pack.enc_level.pe_both.swigValue())
        pack.setBoolean(settings_pack.bool_types.anonymous_mode.swigValue(), settings.torrentAnonymous)
    }

    private val ipFilterFile get() = File(dir, "ipfilter.txt")

    /**
     * Blocks the peers in the blocklist from the settings. [fetch] downloads the list again (Update button);
     * otherwise the copy from last time is used. Returns how many ranges are blocked.
     */
    fun applyIpFilter(s: SessionManager? = session, fetch: Boolean): Int {
        val url = settings.torrentIpFilter
        val f = org.libtorrent4j.swig.ip_filter()
        var count = 0
        if (url.isNotBlank()) {
            if (fetch || !ipFilterFile.exists()) runCatching {
                manager.httpClient().newCall(Request.Builder().url(url).build()).execute().use { r ->
                    if (r.isSuccessful) ipFilterFile.writeText(r.body.string())
                }
            }
            val ranges = ipFilterFile.takeIf { it.exists() }?.let { IpFilterList.parse(it.readText()) }.orEmpty()
            ranges.forEach { (a, b) ->
                val ec = error_code()
                val from = org.libtorrent4j.swig.address.from_string(a, ec)
                val to = org.libtorrent4j.swig.address.from_string(b, ec)
                if (!ErrorCode(ec).isError) { f.add_rule(from, to, 1); count++ }
            }
        } else ipFilterFile.delete()
        s?.swig()?.set_ip_filter(f)
        return count
    }

    /** Hash -> when seeding began, for torrents that keep seeding after they finish. */
    private val seeding = ConcurrentHashMap<String, Long>()
    @Volatile private var seedWatch: Thread? = null

    /** Once a minute: stops seeding a torrent that reached the ratio or time limit from the settings. */
    /** The session's upload since the last call, for the stats (the session total starts again with the session). */
    @Volatile private var uploadSeen = 0L

    @Synchronized private fun countUpload() {
        val total = session?.totalUpload() ?: return
        if (total < uploadSeen) uploadSeen = 0
        manager.stats.uploaded(total - uploadSeen)
        uploadSeen = total
    }

    private fun startSeedWatch() {
        if (seedWatch != null) return
        seedWatch = Thread {
            while (true) {
                runCatching { Thread.sleep(60_000) }
                val s = session ?: continue
                countUpload()
                seeding.entries.toList().forEach { (hash, since) ->
                    val h = handle(hash)
                    if (h == null) { seeding.remove(hash); return@forEach }
                    val st = h.status()
                    val ratio = if (st.totalDone() > 0) st.allTimeUpload() * 100 / st.totalDone() else 0
                    val minutes = (System.currentTimeMillis() - since) / 60_000
                    val r = settings.torrentSeedRatio
                    val m = settings.torrentSeedMinutes
                    if ((r > 0 && ratio >= r) || (m > 0 && minutes >= m)) {
                        Log.i("Dlora", "torrent ${hash.take(8)} stops seeding (ratio $ratio%, $minutes min)")
                        h.saveResumeData(TorrentHandle.SAVE_INFO_DICT)
                        s.remove(h)
                        seeding.remove(hash)
                    }
                }
            }
        }.apply { isDaemon = true; name = "dlora-seed-watch"; start() }
    }

    /**
     * Where the session listens. Since Android 11 apps may not list network interfaces the way libtorrent does,
     * so "0.0.0.0" leaves it without a usable socket ("Network is unreachable", every tracker skipped). The phone's
     * own addresses on the current networks work; "0.0.0.0" stays as the fallback. Port 0: the system picks one.
     */
    private fun listenInterfaces(): String {
        val port = settings.torrentPort
        val cm = context.getSystemService(android.net.ConnectivityManager::class.java)
        val addresses = runCatching {
            cm.allNetworks.mapNotNull { cm.getLinkProperties(it) }.flatMap { it.linkAddresses }.map { it.address }
                .filter { !it.isLoopbackAddress && !it.isLinkLocalAddress && !it.isAnyLocalAddress }
        }.getOrDefault(emptyList())
        val list = addresses.map { if (it is java.net.Inet6Address) "[${it.hostAddress?.substringBefore('%')}]:$port" else "${it.hostAddress}:$port" }.distinct()
        return list.joinToString(",").ifEmpty { "0.0.0.0:$port,[::]:$port" }
    }

    private var networkCallback: android.net.ConnectivityManager.NetworkCallback? = null

    /** A new Wi-Fi or mobile address: listen on it, or torrents stop the moment the phone changes network. */
    private fun watchNetwork() {
        if (networkCallback != null) return
        val cm = context.getSystemService(android.net.ConnectivityManager::class.java)
        val callback = object : android.net.ConnectivityManager.NetworkCallback() {
            override fun onLinkPropertiesChanged(network: android.net.Network, lp: android.net.LinkProperties) = relisten()
            override fun onLost(network: android.net.Network) = relisten()
        }
        runCatching { cm.registerDefaultNetworkCallback(callback) }.onSuccess { networkCallback = callback }
            .onFailure { Log.w("Dlora", "cannot watch the network: $it") }
    }

    private var lastListen = ""

    private fun relisten() {
        val s = session ?: return
        val now = listenInterfaces()
        if (now == lastListen) return
        lastListen = now
        Log.i("Dlora", "torrent listening on $now")
        runCatching { s.applySettings(SettingsPack().listenInterfaces(now)) }
    }

    override fun onSettingsChanged() = applySettings()

    fun applySettings() {
        val s = session ?: return
        runCatching { s.applySettings(SettingsPack().also { privacy(it) }) }
        s.downloadRateLimit(settings.speedLimit.coerceAtMost(Int.MAX_VALUE.toLong()).toInt())
        s.uploadRateLimit((settings.torrentUploadLimit * 1024).coerceAtMost(Int.MAX_VALUE.toLong()).toInt())
    }

    fun handle(hash: String): TorrentHandle? = session?.let { s -> runCatching { s.find(org.libtorrent4j.Sha1Hash.parseHex(hash)) }.getOrNull()?.takeIf { it.isValid } }

    fun torrentFile(hash: String) = File(dir, "$hash.torrent")

    /**
     * How far "checking files" has got (0 to 1) for a running torrent, or null when it is not checking. A big torrent
     * takes minutes to check (plain disk reads), so the screens say so instead of "Connecting".
     */
    fun checking(d: Download): Float? {
        val hash = TorrentChoice.decode(d.extra)?.hash ?: return null
        val st = runCatching { handle(hash)?.status() }.getOrNull() ?: return null
        return if (isChecking(st)) st.progress() else null
    }

    /** Saves the .torrent bytes fetched in the add screen so the runner does not fetch them again. */
    fun keep(bytes: ByteArray): TorrentInfo {
        val info = TorrentInfo.bdecode(bytes)
        torrentFile(info.infoHash().toHex()).writeBytes(bytes)
        return info
    }

    /** Loads a .torrent from a link, a content:// or file:// address, or resolves a magnet link (waits up to [timeoutSec]). */
    fun metadata(source: String, headers: Map<String, String> = emptyMap(), timeoutSec: Int = 90): ByteArray {
        val bytes = when {
            source.startsWith("magnet:", true) -> {
                AddTorrentParams.parseMagnetUri(source).infoHashes.best.toHex().let { hash ->
                    torrentFile(hash).takeIf { it.exists() }?.let { return it.readBytes() }
                }
                session().fetchMagnet(source, timeoutSec, dir) ?: throw IOException("No peers sent the torrent details in time")
            }
            source.startsWith("content:", true) || source.startsWith("file:", true) ->
                context.contentResolver.openInputStream(Uri.parse(source))?.use { it.readBytes() } ?: throw IOException("Cannot read the torrent file")
            else -> {
                val b = Request.Builder().url(source)
                headers.forEach { (k, v) -> b.header(k, v) }
                manager.httpClient().newCall(b.build()).execute().use { r ->
                    if (!r.isSuccessful) throw IOException("HTTP ${r.code}")
                    r.body.bytes()
                }
            }
        }
        return bytes
    }

    override fun stop(id: Long) {
        stops[id] = true
    }

    override suspend fun run(d: Download, reporter: DownloadManager.Reporter): Outcome {
        stops.remove(d.id)
        if (settings.torrentsOff) return Outcome.Failed(DownloadError.Network(context.getString(com.amitdevstudio.dlora.R.string.torrents_off)))
        val choice = TorrentChoice.decode(d.extra)
        val info = try {
            choice?.hash?.let { torrentFile(it) }?.takeIf { it.exists() }?.let { TorrentInfo(it) } ?: keep(metadata(d.url))
        } catch (e: Exception) {
            return Outcome.Failed(DownloadError.Network(e.message ?: "cannot load the torrent"))
        }
        val hash = info.infoHash().toHex()
        val saveDir = File(d.dir).apply { mkdirs() }
        if (choice == null || d.fileName.isBlank()) reporter.update { it.copy(fileName = info.name(), extra = (choice ?: TorrentChoice(hash)).encode()) }

        val wanted = choice?.files?.toSet()
        // Files moved or deleted since the last run: libtorrent would quietly fetch everything again. Stop and say so;
        // putting the files back (Retry) or "Download again from the start" goes on from there.
        if (d.received > 0 && filesGone(info, saveDir, wanted)) {
            return Outcome.Failed(DownloadError.Disk(context.getString(com.amitdevstudio.dlora.R.string.torrent_files_missing, saveDir.path)))
        }
        val s = session()
        val params = try {
            addParams(hash, saveDir, info, wanted, choice?.sequential == true)
        } catch (e: Exception) {
            return Outcome.Failed(DownloadError.Network("cannot read the torrent: ${e.message}"))
        }
        handle(hash)?.let { s.remove(it) }
        fileErrors.remove(hash)
        val ec = ErrorCode(error_code())
        val h = SessionHandle(s.swig()).addTorrent(params, ec)
        if (ec.isError || !h.isValid) return Outcome.Failed(DownloadError.Network("libtorrent: ${ec.message ?: "cannot add the torrent"}"))
        h.setDownloadLimit(d.speedLimit.coerceIn(0, Int.MAX_VALUE.toLong()).toInt())
        h.setUploadLimit((choice?.uploadLimitKb ?: 0) * 1024)
        h.resume()

        var lastSave = System.currentTimeMillis()
        var lastLog = 0L
        // The last real progress: while libtorrent checks the files, its "done" counts up from zero again.
        var lastDone = d.received
        var lastTotal = d.total
        while (true) {
            val st = h.status()
            val checking = isChecking(st)
            if (stops.remove(d.id) == true) {
                // Resume data saved during a check lists only the pieces checked so far; the next start would
                // trust it and download the rest again over good data. Keep the last good resume data instead.
                if (!checking) {
                    h.saveResumeData(TorrentHandle.SAVE_INFO_DICT)
                    delay(500)
                }
                s.remove(h)
                return Outcome.Paused
            }
            if (checking) {
                reporter.progress(lastDone, lastTotal, 0, st.numPeers())
            } else {
                lastDone = st.totalWantedDone()
                lastTotal = st.totalWanted()
                reporter.progress(lastDone, lastTotal, st.downloadPayloadRate().toLong(), st.numPeers())
            }
            if (st.isFinished || st.isSeeding) {
                h.saveResumeData(TorrentHandle.SAVE_INFO_DICT)
                delay(500)
                if (!settings.torrentSeed) s.remove(h) else seeding.putIfAbsent(hash, System.currentTimeMillis())
                return Outcome.Finished(File(saveDir, info.name()))
            }
            st.errorCode()?.takeIf { it.isError }?.let { return Outcome.Failed(DownloadError.Disk(it.message ?: "torrent error")) }
            if (st.flags().and_(TorrentFlags.UPLOAD_MODE).non_zero()) fileErrors.remove(hash)?.let { msg ->
                s.remove(h)
                return Outcome.Failed(DownloadError.Disk(msg))
            }
            if (System.currentTimeMillis() - lastLog > 15_000) {
                // One line every 15 s for the event log and bug reports: why a torrent is not moving.
                lastLog = System.currentTimeMillis()
                val f = st.flags()
                Log.i("Dlora", "torrent ${hash.take(8)} ${st.state()} peers=${st.numPeers()}/${st.listPeers()} seeds=${st.numSeeds()}/${st.listSeeds()} " +
                    "candidates=${st.connectCandidates()} rate=${st.downloadRate()} paused=${f.and_(TorrentFlags.PAUSED).non_zero()} " +
                    "upload_only=${f.and_(TorrentFlags.UPLOAD_MODE).non_zero()} auto=${f.and_(TorrentFlags.AUTO_MANAGED).non_zero()}")
            }
            if (!checking && System.currentTimeMillis() - lastSave > 30_000) {
                h.saveResumeData(TorrentHandle.SAVE_INFO_DICT)
                lastSave = System.currentTimeMillis()
                countUpload()
            }
            delay(1000)
        }
    }

    /** True when not one of the torrent's chosen files (all of them when [wanted] is null) is in [saveDir] any more. */
    private fun filesGone(info: TorrentInfo, saveDir: File, wanted: Set<Int>?): Boolean {
        val fs = info.files()
        val chosen = (0 until fs.numFiles()).filter { (wanted == null || it in wanted) && fs.fileSize(it) > 0 }
        return chosen.isNotEmpty() && chosen.none { File(saveDir, fs.filePath(it)).exists() }
    }

    /**
     * libtorrent 2.1 keeps trackers in the add parameters, not in the torrent info: load them from saved resume data
     * (which also remembers finished pieces) or from the .torrent file itself.
     */
    private fun addParams(hash: String, saveDir: File, info: TorrentInfo, wanted: Set<Int>?, sequential: Boolean): AddTorrentParams {
        val resume = File(dir, "$hash.resume")
        val swigParams = resume.takeIf { it.exists() }?.let { f ->
            val ec = error_code()
            libtorrent.read_resume_data_ex(Vectors.bytes2byte_vector(f.readBytes()), ec).takeIf { !ErrorCode(ec).isError }
        } ?: libtorrent.load_torrent_file(torrentFile(hash).path)
        val p = AddTorrentParams(swigParams)
        p.savePath = saveDir.path
        // Extra public trackers help when a torrent's own tracker is down; private torrents must not get them.
        if (settings.torrentPublicTrackers && !info.isPrivate) {
            val have = p.trackers.toSet()
            p.trackers = p.trackers + (PUBLIC_TRACKERS + listedTrackers()).distinct().filter { it !in have }
        }
        // Trackers the user added for this torrent (or merged in from a duplicate link).
        extraTrackers(hash).takeIf { it.isNotEmpty() }?.let { extra -> p.trackers = (p.trackers + extra).distinct() }
        p.filePriorities(Array(info.numFiles()) { if (wanted == null || it in wanted) Priority.DEFAULT else Priority.IGNORE })
        // Resume data keeps "upload only" after an old disk error; start clean and let a new error show itself.
        var flags = p.flags.and_(TorrentFlags.PAUSED.inv()).and_(TorrentFlags.AUTO_MANAGED.inv()).and_(TorrentFlags.UPLOAD_MODE.inv())
        flags = if (sequential) flags.or_(TorrentFlags.SEQUENTIAL_DOWNLOAD) else flags.and_(TorrentFlags.SEQUENTIAL_DOWNLOAD.inv())
        flags = if (settings.torrentPex) flags.and_(TorrentFlags.DISABLE_PEX.inv()) else flags.or_(TorrentFlags.DISABLE_PEX)
        p.flags = flags
        return p
    }

    companion object {
        val PUBLIC_TRACKERS = listOf(
            "udp://tracker.opentrackr.org:1337/announce",
            "udp://open.stealth.si:80/announce",
            "udp://tracker.torrent.eu.org:451/announce",
            "udp://exodus.desync.com:6969/announce",
            "udp://open.demonii.com:1337/announce",
        )
    }

    private fun extraFile(hash: String) = File(dir, "$hash.trackers")

    private fun extraTrackers(hash: String) = extraFile(hash).takeIf { it.exists() }?.readLines()?.map { it.trim() }?.filter { it.contains("://") }.orEmpty()

    /** Adds trackers to a torrent: kept for later runs and given to it right away if it is running. */
    fun addTrackers(hash: String, urls: List<String>) {
        val fresh = urls.map { it.trim() }.filter { it.contains("://") }.distinct() - extraTrackers(hash).toSet()
        if (fresh.isEmpty()) return
        extraFile(hash).appendText(fresh.joinToString("\n", postfix = "\n"))
        handle(hash)?.let { h -> fresh.forEach { url -> runCatching { h.addTracker(AnnounceEntry(url)) } } }
    }

    /** Trackers named in a magnet link (for merging a duplicate into the torrent already in the list). */
    fun magnetTrackers(magnet: String): List<String> = runCatching { AddTorrentParams.parseMagnetUri(magnet).trackers }.getOrDefault(emptyList())

    fun hashOf(magnet: String): String? = runCatching { AddTorrentParams.parseMagnetUri(magnet).infoHashes.best.toHex() }.getOrNull()

    /** Per-torrent limits in bytes per second, applied right away when it is running. */
    fun setLimits(hash: String, down: Int, up: Int) {
        handle(hash)?.let { it.setDownloadLimit(down); it.setUploadLimit(up) }
    }

    private val listFile get() = File(dir, "tracker-list.txt")

    private fun listedTrackers() = listFile.takeIf { it.exists() }?.readLines()?.map { it.trim() }?.filter { it.contains("://") }.orEmpty()

    /** The user's tracker list (a plain-text URL, one tracker per line), fetched again once a day. */
    private fun refreshTrackerList() {
        val url = settings.torrentTrackerUrl.takeIf { it.startsWith("http") } ?: return listFile.delete().let { }
        if (listFile.exists() && System.currentTimeMillis() - listFile.lastModified() < 24 * 3600_000L) return
        Thread {
            runCatching {
                manager.httpClient().newCall(Request.Builder().url(url).build()).execute().use { r ->
                    if (r.isSuccessful) listFile.writeText(r.body.string().lines().map { it.trim() }.filter { it.contains("://") }.joinToString("\n"))
                }
            }
        }.apply { isDaemon = true }.start()
    }

    override fun forget(d: Download) {
        val hash = TorrentChoice.decode(d.extra)?.hash ?: return
        handle(hash)?.let { session?.remove(it) }
        File(dir, "$hash.resume").delete()
        extraFile(hash).delete()
        torrentFile(hash).delete()
    }
}

/** libtorrent is reading the files back to see which pieces are good (after "Check files again", or a start). */
fun isChecking(st: org.libtorrent4j.TorrentStatus): Boolean =
    st.state() == org.libtorrent4j.TorrentStatus.State.CHECKING_FILES || st.state() == org.libtorrent4j.TorrentStatus.State.CHECKING_RESUME_DATA

