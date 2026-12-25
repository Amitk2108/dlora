package com.amitdevstudio.dlora.download

import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.media.MediaScannerConnection
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.os.BatteryManager
import androidx.core.content.ContextCompat
import com.amitdevstudio.dlora.data.Settings
import com.amitdevstudio.dlora.data.db.AppDatabase
import com.amitdevstudio.dlora.data.db.Download
import com.amitdevstudio.dlora.data.db.Kind
import com.amitdevstudio.dlora.data.db.Status
import com.amitdevstudio.dlora.data.db.formatHeaders
import com.amitdevstudio.dlora.data.db.parseHeaders
import com.amitdevstudio.dlora.engine.Checksum
import com.amitdevstudio.dlora.engine.DownloadError
import com.amitdevstudio.dlora.engine.DownloadListener
import com.amitdevstudio.dlora.engine.DownloadSpec
import com.amitdevstudio.dlora.engine.FileInfo
import com.amitdevstudio.dlora.engine.FileNames
import com.amitdevstudio.dlora.engine.HttpDownload
import com.amitdevstudio.dlora.engine.Outcome
import com.amitdevstudio.dlora.engine.SavedState
import com.amitdevstudio.dlora.engine.SpeedLimiter
import com.amitdevstudio.dlora.stream.StreamRunner
import com.amitdevstudio.dlora.stream.streamFileName
import com.amitdevstudio.dlora.util.Category
import com.amitdevstudio.dlora.util.Diagnostics
import java.io.File
import java.util.Calendar
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.async
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient

/** What the user asked to download. */
data class NewDownload(
    val url: String,
    val fileName: String? = null,
    val dir: String? = null,
    val headers: Map<String, String> = emptyMap(),
    val parts: Int = 0,
    val checksum: String? = null,
    val speedLimit: Long = 0,
    val start: Boolean = true,
    val scheduled: Boolean = false,
    val kind: String = Kind.HTTP,
    val referer: String? = null,
    val extra: String? = null,
    /** Already known from the link check, so the list shows them before the download starts. */
    val total: Long? = null,
    val mime: String? = null,
    val queue: Int = 0,
)

/** Live numbers that change every second; kept out of the database. */
data class Live(val speed: Long = 0, val connections: Int = 0)

/**
 * Owns the queue: starts queued downloads up to the "simultaneous downloads" setting, in list order, while the
 * network, battery and scheduler rules allow, and records every outcome in the database.
 */
class DownloadManager(private val app: Context, db: AppDatabase, val settings: Settings) {
    private val dao = db.downloads()
    val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val mutex = Mutex()
    private val tasks = ConcurrentHashMap<Long, Task>()
    /** Why a running download was stopped by the app rather than the user: it goes back to WAITING, not PAUSED. */
    private val requeue = ConcurrentHashMap.newKeySet<Long>()
    /** "Start now": these may run even when the simultaneous-downloads limit is reached. */
    private val forced = ConcurrentHashMap.newKeySet<Long>()
    val limiter = SpeedLimiter()

    private val _live = MutableStateFlow<Map<Long, Live>>(emptyMap())
    val live: StateFlow<Map<Long, Live>> = _live
    val downloads = dao.observeAll()

    /** Extra kinds (streams, torrents) register here; HTTP is built in. */
    val runners = ConcurrentHashMap<String, Runner>()

    @Volatile private var client = buildClient()
    private var clientKey = clientKey()

    /** [http]: a plain link download, the only kind Boost helps. */
    private class Task(val stop: () -> Unit, val job: Job, val http: Boolean = false)

    /** The user's extra queues, each with its own number at once and hours. */
    val queues = Queues(app)

    /** A download type other than plain HTTP. */
    interface Runner {
        /** Runs [d] until it ends; [stop] asks it to pause. Report through [Reporter]. */
        suspend fun run(d: Download, reporter: Reporter): Outcome
        fun stop(id: Long)
        /** The download was removed from the list: drop any state kept for it. */
        fun forget(d: Download) {}
        fun onSettingsChanged() {}
    }

    /** Lets runners publish progress and info without knowing the database. */
    inner class Reporter(val id: Long) {
        fun progress(received: Long, total: Long?, speed: Long, connections: Int) = onProgress(id, received, total, speed, connections)
        fun update(block: (Download) -> Download) = runBlocking { dao.get(id)?.let { dao.update(block(it)) } }
    }

    init {
        scope.launch {
            // A crash or reboot leaves RUNNING rows behind: they are simply queued again.
            if (dao.withStatus(Status.RUNNING).isNotEmpty()) KillWatch.onStartWithRunning(app, settings)
            else KillWatch.onStart(app, settings)
            dao.moveStatus(Status.RUNNING, Status.QUEUED)
            cleanupOld()
            schedule()
        }
        // The torrent watch folder: new .torrent files there start by themselves (checked once a minute while Dlora runs).
        scope.launch {
            while (true) {
                val tree = settings.torrentWatch
                if (tree.isNotBlank() && !settings.torrentsOff) runCatching { watchTorrents(tree) }
                kotlinx.coroutines.delay(60_000)
            }
        }
        scope.launch {
            settings.changes.collect {
                limiter.bytesPerSecond = settings.speedLimit
                runners.values.forEach { runCatching { it.onSettingsChanged() } }
                if (clientKey() != clientKey) {
                    clientKey = clientKey()
                    client = buildClient()
                }
                schedule()
            }
        }
        val cm = app.getSystemService(ConnectivityManager::class.java)
        runCatching {
            cm.registerDefaultNetworkCallback(object : ConnectivityManager.NetworkCallback() {
                override fun onAvailable(network: Network) = schedule()
                override fun onCapabilitiesChanged(network: Network, caps: NetworkCapabilities) = schedule()
                override fun onLost(network: Network) = schedule()
            })
        }
    }

    private fun clientKey() = listOf(settings.timeoutSec, settings.userAgent, settings.doh, settings.proxyType, settings.proxyHost,
        settings.proxyPort, settings.proxyUser, settings.proxyPass).joinToString("|")

    private fun buildClient(): OkHttpClient = OkHttpClient.Builder()
        .apply { NetConfig.configure(this, settings) }
        .connectTimeout(settings.timeoutSec.toLong(), TimeUnit.SECONDS)
        .readTimeout(settings.timeoutSec.toLong(), TimeUnit.SECONDS)
        .followRedirects(true)
        .followSslRedirects(true)
        .retryOnConnectionFailure(true)
        .addInterceptor { chain ->
            val req = chain.request()
            if (req.header("User-Agent") != null) return@addInterceptor chain.proceed(req)
            // Some servers drop a "browser" that does not behave like one: fall back to Dlora's own name and remember the host.
            val host = req.url.host
            val first = uaByHost[host] ?: settings.userAgent.ifBlank { DEFAULT_UA }
            try {
                chain.proceed(req.newBuilder().header("User-Agent", first).build())
            } catch (e: java.io.IOException) {
                if (first == FALLBACK_UA || chain.call().isCanceled()) throw e
                chain.proceed(req.newBuilder().header("User-Agent", FALLBACK_UA).build()).also { uaByHost[host] = FALLBACK_UA }
            }
        }
        .build()

    private val uaByHost = ConcurrentHashMap<String, String>()

    fun httpClient() = client

    // ---- user actions -------------------------------------------------------------------------------------------

    suspend fun add(new: NewDownload): Long {
        // Stream links from automation apps, the LAN remote or an imported list are videos, not playlist files.
        val n = StreamRunner.isStream(new.url, new.mime)?.takeIf { new.kind == Kind.HTTP }
            ?.let { new.copy(kind = it, fileName = streamFileName(new.url, new.fileName)) }
            ?: new.takeIf { it.kind == Kind.HTTP && Regex("(?i)^ftps?://").containsMatchIn(it.url.trim()) }?.copy(kind = Kind.FTP)
            ?: new
        if (settings.skipDuplicates && n.kind == Kind.HTTP) findByUrl(n.url)?.let { return it.id }
        mergeDuplicateTorrent(n)?.let { return it }
        val scheduled = n.scheduled || (settings.scheduleNew && n.start)
        val d = Download(
            url = n.url.trim(),
            fileName = n.fileName.orEmpty(),
            dir = n.dir ?: defaultDir(n),
            kind = n.kind,
            status = if (n.start && !scheduled) Status.QUEUED else if (scheduled) Status.WAITING else Status.PAUSED,
            headers = formatHeaders(n.headers),
            maxParts = n.parts,
            speedLimit = n.speedLimit,
            checksum = n.checksum,
            scheduled = scheduled,
            referer = n.referer ?: n.headers["Referer"],
            extra = n.extra,
            total = n.total,
            mime = n.mime,
            queue = n.queue,
        )
        val id = dao.insert(d)
        schedule()
        return id
    }

    /**
     * A file that is already complete (a page's blob: or data: file, saved to [temp]): moved into the download
     * folder and listed as finished. Returns the saved file name.
     */
    suspend fun addFinished(temp: File, name: String, mime: String?, referer: String?): String = withContext(Dispatchers.IO) {
        var clean = FileNames.sanitize(name.ifBlank { "download" })
        // A page's file with no name of its own (a data: image) gets its ending from the type, else from its first bytes.
        if (clean.substringAfterLast('.', "").isEmpty()) {
            val head = ByteArray(512).let { b -> temp.inputStream().use { b.copyOf(it.read(b).coerceAtLeast(0)) } }
            (FileNames.extensionFor(mime) ?: FileNames.extensionFromBytes(head))?.let { clean = "$clean.$it" }
        }
        val dir = File(defaultDir(NewDownload(url = "", fileName = clean, mime = mime))).apply { mkdirs() }
        val out = File(dir, FileNames.unique(dir, clean))
        // The cache is on internal storage and downloads usually are not, so a rename can fail: copy instead.
        if (!temp.renameTo(out)) {
            temp.copyTo(out)
            temp.delete()
        }
        val now = System.currentTimeMillis()
        val d = Download(url = referer ?: "blob:", fileName = out.name, dir = dir.path, status = Status.DONE, total = out.length(),
            received = out.length(), mime = mime, finishedAt = now, referer = referer)
        val id = dao.insert(d)
        mediaScan(arrayOf(out.path), null, null)
        Notifications.done(app, d.copy(id = id))
        out.name
    }

    private fun toast(text: String) = android.os.Handler(android.os.Looper.getMainLooper()).post {
        android.widget.Toast.makeText(app, text, android.widget.Toast.LENGTH_SHORT).show()
    }

    /** The same torrent again (same info hash): its trackers join the one in the list, which is returned. */
    private suspend fun mergeDuplicateTorrent(n: NewDownload): Long? {
        if (n.kind != Kind.TORRENT || !settings.torrentMerge) return null
        val torrents = runners[Kind.TORRENT] as? com.amitdevstudio.dlora.torrent.TorrentEngine ?: return null
        val hash = com.amitdevstudio.dlora.torrent.TorrentChoice.decode(n.extra)?.hash ?: torrents.hashOf(n.url) ?: return null
        val existing = dao.all().firstOrNull { it.kind == Kind.TORRENT && com.amitdevstudio.dlora.torrent.TorrentChoice.decode(it.extra)?.hash == hash } ?: return null
        if (n.url.startsWith("magnet:", true)) torrents.addTrackers(hash, torrents.magnetTrackers(n.url))
        return existing.id
    }

    /** "Create empty file": really reserves the blocks where the file system can; otherwise sets the size. */
    private fun reserve(file: File, size: Long) {
        java.io.RandomAccessFile(file, "rw").use { raf ->
            runCatching { android.system.Os.posix_fallocate(raf.fd, 0, size) }.onFailure { raf.setLength(size) }
        }
    }

    /** Category folder when the type is already known; otherwise the engine picks it once the server names the file. */
    private fun defaultDir(n: NewDownload): String {
        if (!settings.categoryFolders) return settings.folder
        // Streams are always videos.
        if (n.kind == Kind.HLS || n.kind == Kind.DASH) return File(settings.folder, Category.VIDEO.folder).path
        if (n.kind == Kind.TORRENT) return File(settings.folder, Category.TORRENT.folder).path
        val name = n.fileName ?: return settings.folder
        return File(settings.folder, Category.of(name, n.mime).folder).path
    }

    suspend fun findByUrl(url: String): Download? = dao.all().firstOrNull { it.url == url.trim() }

    suspend fun all(): List<Download> = dao.all()

    /** Tells gallery and music apps about a new file, unless downloads are hidden from them. */
    private fun mediaScan(paths: Array<String>, mimes: Array<String>?, callback: android.media.MediaScannerConnection.OnScanCompletedListener?) {
        if (!settings.hideMedia) MediaScannerConnection.scanFile(app, paths, mimes, callback)
    }

    /**
     * "Hide downloads from gallery and music apps": a .nomedia file in the download folder keeps everything under it
     * out of their lists; switched off, it goes and the folder is scanned again.
     */
    fun applyHideMedia() = scope.launch(kotlinx.coroutines.Dispatchers.IO) {
        val root = File(settings.folder)
        val marker = File(root, ".nomedia")
        runCatching {
            if (settings.hideMedia) { root.mkdirs(); marker.createNewFile() }
            else if (marker.delete()) MediaScannerConnection.scanFile(app, arrayOf(root.path), null, null)
        }
    }

    /** ".part" files under the download folder that no unfinished download owns (left by deleted or crashed ones). */
    suspend fun leftoverParts(): List<File> = withContext(Dispatchers.IO) {
        val owned = dao.all().filter { it.status != Status.DONE }.map { File(it.dir, it.fileName + FileNames.PART).path }.toSet()
        val roots = (listOf(settings.folder) + dao.all().map { it.dir }).toSet().map(::File).filter { it.isDirectory }
        roots.flatMap { root -> root.walkTopDown().maxDepth(3).filter { it.isFile && it.name.endsWith(FileNames.PART) && it.path !in owned }.toList() }
            .distinctBy { it.path }
    }

    /** Removes "finished" and "failed" notifications, and progress ones of downloads that are not running. */
    suspend fun clearInactiveNotifications() {
        dao.all().filter { it.status != Status.RUNNING }.forEach { Notifications.cancel(app, it.id); Notifications.cancelResult(app, it.id) }
    }

    fun forceStart(id: Long) {
        forced += id
        resume(listOf(id))
    }

    fun resume(ids: Collection<Long>) = scope.launch {
        ids.forEach { id ->
            val d = dao.get(id) ?: return@forEach
            if (d.status == Status.PAUSED || d.status == Status.FAILED || d.status == Status.WAITING) {
                dao.update(d.copy(status = Status.QUEUED, error = null, position = d.position))
            }
        }
        schedule()
    }

    fun pause(ids: Collection<Long>) = scope.launch {
        android.util.Log.i("Dlora", "pause asked for $ids")
        ids.forEach { id ->
            val running = tasks[id]
            if (running != null) running.stop() else {
                val d = dao.get(id) ?: return@forEach
                if (d.status == Status.QUEUED || d.status == Status.WAITING) dao.setStatus(id, Status.PAUSED)
            }
        }
    }

    fun startAll() = scope.launch {
        dao.withStatus(Status.PAUSED, Status.FAILED).forEach { dao.setStatus(it.id, Status.QUEUED) }
        schedule()
    }

    fun pauseAll() = scope.launch {
        dao.withStatus(Status.QUEUED, Status.WAITING).forEach { dao.setStatus(it.id, Status.PAUSED) }
        tasks.values.forEach { it.stop() }
    }

    /** Throws away what was downloaded and starts again from the beginning. */
    fun restart(ids: Collection<Long>) = scope.launch {
        ids.forEach { id ->
            stopAndWait(id)
            val d = dao.get(id) ?: return@forEach
            partFile(d)?.delete()
            if (d.status == Status.DONE) ownFile(d)?.delete()
            dao.update(d.copy(status = Status.QUEUED, received = 0, pieces = "", validator = null, error = null, finishedAt = null))
        }
        schedule()
    }

    /** Replaces an expired address and continues where it stopped (same file, same pieces). */
    /**
     * Continues [id] from [newUrl]: a fresh link to an expired one, or the same file on another server ("refresh
     * link"). The new link must have the same size; the old server's ETag is dropped so a mirror or a
     * re-signed link does not restart from zero. [headers] (cookies, login, referer from the browser) are kept.
     * Returns null when the download continues, else why it did not.
     */
    fun refreshLink(id: Long, newUrl: String, headers: Map<String, String> = emptyMap()): kotlinx.coroutines.Deferred<String?> = scope.async {
        stopAndWait(id)
        val d = dao.get(id) ?: return@async null
        val merged = parseHeaders(d.headers) + headers
        val probe = com.amitdevstudio.dlora.engine.Probe.run(httpClient(), newUrl, withSiteCookies(newUrl, merged)).getOrNull()
        val oldSize = d.total?.takeIf { it > 0 }
        if (probe != null && oldSize != null && probe.size != null && probe.size != oldSize) {
            return@async app.getString(com.amitdevstudio.dlora.R.string.refresh_other_file,
                com.amitdevstudio.dlora.util.Format.size(probe.size), com.amitdevstudio.dlora.util.Format.size(oldSize))
        }
        if (probe?.isWebPage == true && !d.fileName.endsWith(".html", true)) return@async app.getString(com.amitdevstudio.dlora.R.string.refresh_web_page)
        dao.update(d.copy(url = newUrl, finalUrl = probe?.finalUrl ?: newUrl, validator = null, headers = formatHeaders(merged),
            referer = headers["Referer"] ?: d.referer, status = Status.QUEUED, error = null))
        schedule()
        null
    }

    fun delete(ids: Collection<Long>, withFiles: Boolean) = scope.launch {
        ids.forEach { id ->
            stopAndWait(id)
            runners.values.forEach { r -> runCatching { r.stop(id) } }
            val d = dao.get(id) ?: return@forEach
            runners[d.kind]?.let { r -> runCatching { r.forget(d) } }
            partFile(d)?.delete()
            if (withFiles) ownFile(d)?.let { if (it.isDirectory) it.deleteRecursively() else it.delete() }
        }
        dao.delete(ids.toList())
        schedule()
    }

    fun move(id: Long, up: Boolean) = scope.launch {
        val list = dao.all().sortedByDescending { it.position }
        val i = list.indexOfFirst { it.id == id }
        val j = if (up) i - 1 else i + 1
        if (i < 0 || j !in list.indices) return@launch
        val a = list[i]
        val b = list[j]
        dao.update(a.copy(position = b.position))
        dao.update(b.copy(position = a.position))
    }

    fun update(d: Download) = scope.launch { dao.update(d) }

    /** Renames a finished file (or torrent folder) on disk and in the list. Returns false when the name is taken. */
    suspend fun rename(id: Long, newName: String): Boolean {
        val d = dao.get(id) ?: return false
        val name = FileNames.sanitize(newName)
        val from = ownFile(d) ?: return false
        val to = File(d.dir, name)
        if (to.exists() || !from.renameTo(to)) return false
        dao.update(d.copy(fileName = name))
        mediaScan(arrayOf(to.path), null, null)
        return true
    }

    /** Moves a finished file or folder into [dir] (copy and delete when it changes storage). */
    suspend fun moveTo(id: Long, dir: String): Boolean = kotlinx.coroutines.withContext(Dispatchers.IO) {
        val d = dao.get(id) ?: return@withContext false
        val from = ownFile(d) ?: return@withContext false
        val target = File(dir).apply { mkdirs() }
        val to = File(target, FileNames.unique(target, d.fileName))
        val ok = from.renameTo(to) || runCatching { from.copyRecursively(to); from.deleteRecursively() }.getOrDefault(false)
        if (ok) {
            dao.update(d.copy(dir = target.path, fileName = to.name))
            mediaScan(arrayOf(to.path), null, null)
        }
        ok
    }

    /** Saves new parts / speed / headers for an unfinished download; a running one restarts its connections to use them. */
    fun edit(d: Download) = scope.launch {
        val wasRunning = tasks.containsKey(d.id)
        if (wasRunning) stopAndWait(d.id)
        val fresh = dao.get(d.id) ?: return@launch
        dao.update(fresh.copy(maxParts = d.maxParts, speedLimit = d.speedLimit, headers = d.headers, referer = d.referer,
            status = if (wasRunning) Status.QUEUED else fresh.status))
        schedule()
    }

    private suspend fun stopAndWait(id: Long) {
        tasks[id]?.let {
            it.stop()
            it.job.join()
        }
    }

    /** Cookies from the browser (or an imported cookies.txt) for this site, unless the download brought its own. */
    fun withSiteCookies(url: String, headers: Map<String, String>): Map<String, String> {
        if (headers.keys.any { it.equals("Cookie", true) }) return headers
        val c = runCatching { android.webkit.CookieManager.getInstance().getCookie(url) }.getOrNull() ?: return headers
        return headers + ("Cookie" to c)
    }

    /** An unfinished download of the same file (name and size), for "continue instead of starting over". */
    suspend fun findUnfinished(fileName: String, size: Long?): Download? = dao.withStatus(Status.PAUSED, Status.FAILED, Status.QUEUED, Status.WAITING)
        .firstOrNull { it.kind == Kind.HTTP && it.fileName == fileName && it.received > 0 && (size == null || it.total == size) }

    private fun partFile(d: Download): File? = ownFile(d, FileNames.PART)

    /**
     * The download's file (or torrent folder), or null when its name would point anywhere but straight inside its
     * folder. Names come from servers and torrent files ("..", "a/../../b"): nothing outside the folder is ever
     * deleted, renamed or moved.
     */
    private fun ownFile(d: Download, suffix: String = ""): File? {
        if (d.fileName.isBlank()) return null
        val dir = runCatching { File(d.dir).canonicalFile }.getOrNull() ?: return null
        val f = runCatching { File(dir, d.fileName + suffix).canonicalFile }.getOrNull() ?: return null
        return f.takeIf { it.parentFile == dir }
    }

    // ---- queue --------------------------------------------------------------------------------------------------

    fun schedule() {
        scope.launch { mutex.withLock { scheduleLocked() } }
    }

    private suspend fun scheduleLocked() {
        val netOk = networkAllowed()
        val batteryOk = batteryAllowed()
        val windowOpen = scheduleWindowOpen()
        // Running downloads that lost their permission to run go back to waiting.
        if (!netOk || !batteryOk) tasks.keys.forEach { id -> requeue += id; tasks[id]?.stop() }
        val candidates = dao.withStatus(Status.QUEUED, Status.WAITING)
        val capOk = usage.underCap(settings.dailyCapMb)
        if (!capOk) tasks.keys.forEach { id -> requeue += id; tasks[id]?.stop() }
        val perSite = settings.perSiteConcurrent
        val runningHosts = if (perSite > 0) dao.withStatus(Status.RUNNING).groupingBy { hostOf(it.url) }.eachCount().toMutableMap() else mutableMapOf()
        // Each extra queue has its own number at once and hours; the main queue follows the settings.
        val queueList = queues.all().associateBy { it.id }
        val nowMin = Calendar.getInstance().let { it.get(Calendar.HOUR_OF_DAY) * 60 + it.get(Calendar.MINUTE) }
        fun queueOf(d: Download) = if (d.queue in queueList) d.queue else 0
        val perQueue = dao.withStatus(Status.RUNNING).filter { tasks.containsKey(it.id) }.groupingBy { queueOf(it) }.eachCount().toMutableMap()
        for (d in candidates) {
            if (tasks.containsKey(d.id)) continue
            if (perSite > 0 && (runningHosts[hostOf(d.url)] ?: 0) >= perSite) continue
            val q = queueList[d.queue]
            val mayRun = netOk && batteryOk && capOk && (q?.openAt(nowMin) ?: (!d.scheduled || windowOpen))
            val limit = (q?.max ?: settings.maxConcurrent).coerceAtLeast(1)
            if (!mayRun || ((perQueue[queueOf(d)] ?: 0) >= limit && d.id !in forced)) {
                if (d.status != Status.WAITING && !mayRun) dao.setStatus(d.id, Status.WAITING)
                if (mayRun && d.status == Status.WAITING) dao.setStatus(d.id, Status.QUEUED)
                continue
            }
            forced -= d.id
            launch(d)
            perQueue.merge(queueOf(d), 1, Int::plus)
            if (perSite > 0) runningHosts.merge(hostOf(d.url), 1, Int::plus)
        }
        DownloadService.sync(app, tasks.isNotEmpty())
        boost.want(tasks.values.any { it.http })
    }

    private suspend fun launch(d: Download) {
        dao.update(d.copy(status = Status.RUNNING, error = null))
        Diagnostics.log(app, "start #${d.id} ${d.kind} ${d.fileName.ifBlank { d.url.take(80) }}")
        Sounds.play(app, Sounds.START)
        val runner = runners[d.kind]
        if (d.kind != Kind.HTTP && runner != null) {
            val job = scope.launch(Dispatchers.IO) {
                val outcome = runCatching { runner.run(d, Reporter(d.id)) }
                    .getOrElse { Outcome.Failed(DownloadError.Network(it.message ?: it.javaClass.simpleName)) }
                finish(d.id, outcome)
            }
            tasks[d.id] = Task({ runner.stop(d.id) }, job)
            return
        }
        val spec = DownloadSpec(
            url = d.url,
            dir = File(d.dir),
            fileName = d.fileName.takeIf { it.isNotBlank() },
            headers = withSiteCookies(d.url, parseHeaders(d.headers)),
            maxParts = (if (d.maxParts > 0) d.maxParts else settings.parts).coerceIn(1, 32).let { parts ->
                val host = runCatching { java.net.URI(d.url).host?.lowercase() }.getOrNull().orEmpty()
                settings.siteParts.entries.firstOrNull { host == it.key || host.endsWith("." + it.key) }?.value?.coerceIn(1, parts) ?: parts
            },
            checksum = d.checksum?.split(':', limit = 2)?.takeIf { it.size == 2 }?.let { Checksum(it[0], it[1]) },
            retryLimit = settings.retryLimit,
            retryDelayMs = settings.retryDelaySec * 1000L,
            speedLimit = d.speedLimit,
            dirFor = if (d.fileName.isBlank() && settings.categoryFolders && d.dir == settings.folder) {
                { name, mime -> File(d.dir, Category.of(name, mime).folder) }
            } else null,
            alwaysRetry = settings.alwaysRetry,
            preallocate = if (settings.preallocate) ::reserve else null,
        )
        val saved = if (d.pieces.isNotBlank() && d.fileName.isNotBlank()) {
            SavedState(d.finalUrl ?: d.url, d.fileName, d.total, d.resumable, d.pieces, d.validator, d.mime)
        } else if (d.fileName.isNotBlank()) {
            SavedState(d.url, d.fileName, null, false, "", null, d.mime)
        } else null
        // Boost never carries a signed-in download: a site may not like one login from two addresses.
        val signedIn = spec.headers.keys.any { it.equals("Cookie", true) || it.equals("Authorization", true) }
        val engine = HttpDownload(client, spec, saved, limiter, Bridge(d.id), extraClient = { if (signedIn) null else boost.client() })
        val job = scope.launch(Dispatchers.IO) { finish(d.id, engine.run()) }
        tasks[d.id] = Task(engine::pause, job, http = true)
    }

    private suspend fun finish(id: Long, outcome: Outcome) {
        tasks.remove(id)
        _live.update { it - id }
        val d = dao.get(id)
        Diagnostics.log(app, "end #$id " + when (outcome) {
            is Outcome.Finished -> "finished"
            is Outcome.Paused -> "paused"
            is Outcome.Failed -> "failed: ${outcome.error.message}"
        })
        if (d != null) when (outcome) {
            is Outcome.Finished -> {
                // A torrent keeps its names: renaming would break seeding.
                val f = if (d.kind == Kind.TORRENT) outcome.file else withEnding(outcome.file)
                // A multi-file torrent finishes as a folder.
                val size = if (f.isDirectory) f.walkTopDown().filter { it.isFile }.sumOf { it.length() } else f.length()
                dao.update(d.copy(status = Status.DONE, fileName = f.name, dir = f.parent ?: d.dir, received = size,
                    total = size, finishedAt = System.currentTimeMillis(), error = null, pieces = ""))
                mediaScan(arrayOf(f.path), null, null)
                stats.fileDone()
                Notifications.done(app, d.copy(fileName = f.name, dir = f.parent ?: d.dir))
                if (settings.unzip && f.isFile && AfterDownload.isArchive(f)) runCatching { AfterDownload.extract(f) }
                // Automation: move the file to a chosen folder and / or drop the finished entry (the file stays).
                if (settings.moveDoneTo.isNotBlank() && f.isFile) moveTo(id, settings.moveDoneTo)
                if (settings.removeDone) dao.delete(listOf(id))
                if (settings.toastDone) toast(app.getString(com.amitdevstudio.dlora.R.string.toast_done, f.name))
                Sounds.play(app, if (tasks.isEmpty() && dao.all().none { it.isActive && it.id != id }) Sounds.ALL_DONE else Sounds.DONE)
            }
            is Outcome.Paused -> {
                val requeued = requeue.remove(id)
                android.util.Log.i("Dlora", "#$id stopped: " + if (requeued) "waits for its rules (network, battery, schedule)" else "paused")
                dao.setStatus(id, if (requeued) Status.WAITING else Status.PAUSED)
            }
            is Outcome.Failed -> if (outcome.error is DownloadError.LinkExpired && mayFindFreshLink(d)) {
                // Looked for on the page it came from; it fails only if no matching link turns up there.
                dao.setStatus(id, Status.PAUSED, app.getString(com.amitdevstudio.dlora.R.string.finding_fresh_link))
                scope.launch {
                    if (runCatching { findFreshLink(d) }.getOrDefault(false)) Diagnostics.log(app, "#$id continues from a fresh link")
                    else {
                        dao.setStatus(id, Status.FAILED, outcome.error.message)
                        Notifications.failed(app, d, outcome.error.message)
                    }
                }
            } else {
                dao.setStatus(id, Status.FAILED, outcome.error.message)
                Sounds.play(app, Sounds.ERROR)
                if (settings.toastError) toast(app.getString(com.amitdevstudio.dlora.R.string.toast_failed, d.fileName.ifBlank { d.url }, outcome.error.message))
                Notifications.failed(app, d, outcome.error.message)
            }
        }
        schedule()
    }

    /** When each download last looked for a fresh link, so one that keeps expiring does not loop. */
    private val freshLinkTried = ConcurrentHashMap<Long, Long>()

    private fun mayFindFreshLink(d: Download): Boolean {
        if (!settings.autoRefreshLinks || d.kind != Kind.HTTP || d.referer?.startsWith("http") != true || d.referer == d.url) return false
        val last = freshLinkTried[d.id]
        if (last != null && System.currentTimeMillis() - last < 10 * 60_000) return false
        freshLinkTried[d.id] = System.currentTimeMillis()
        return true
    }

    /**
     * Opens [d]'s page out of sight and continues from a link there that is the same file: the same name, or the
     * same size when the name differs (never a different file at the old position).
     */
    private suspend fun findFreshLink(d: Download): Boolean {
        val page = d.referer ?: return false
        val wanted = d.fileName.ifBlank { LinkFinder.nameOf(d.url) }
        val oldSize = d.total?.takeIf { it > 0 }
        val headers = mapOf("Referer" to page)
        val found = LinkFinder.candidates(app, page, wanted).filter { it != d.url && it != d.finalUrl }
        Diagnostics.log(app, "#${d.id} fresh link: ${found.size} candidates on the page")
        for (u in found.take(10)) {
            val sameName = LinkFinder.nameOf(u).equals(wanted, ignoreCase = true)
            if (!sameName) {
                if (oldSize == null) continue
                val size = withContext(Dispatchers.IO) { com.amitdevstudio.dlora.engine.Probe.run(httpClient(), u, withSiteCookies(u, headers)).getOrNull()?.size }
                if (size != oldSize) continue
            }
            if (refreshLink(d.id, u, headers).await() == null) return true
        }
        return false
    }

    /**
     * A finished file whose name has no ending (the server gave neither a name nor a useful type) gets the one its
     * first bytes show: "download" becomes "download.zip". Anything else stays as it is.
     */
    private fun withEnding(f: File): File {
        if (!f.isFile || f.name.substringAfterLast('.', "").isNotEmpty()) return f
        val head = runCatching { f.inputStream().use { s -> ByteArray(1024).let { b -> b.copyOf(s.read(b).coerceAtLeast(0)) } } }.getOrNull() ?: return f
        val ext = FileNames.extensionFromBytes(head) ?: return f
        val renamed = File(f.parentFile, FileNames.unique(f.parentFile ?: return f, "${f.name}.$ext"))
        return if (f.renameTo(renamed)) renamed else f
    }

    /** Bytes downloaded today, for the daily data cap. */
    val usage = Usage(app)

    /** What was downloaded, day by day (the Stats screen). */
    val stats = Stats(app)

    /** Boost mode: some parts over mobile data while on Wi-Fi. */
    val boost = Boost(app, settings, stats) { client }

    private val lastReceived = ConcurrentHashMap<Long, Long>()
    /** Each download's file type for the stats (Category name, or TORRENT), read once. */
    private val types = ConcurrentHashMap<Long, String>()
    private val cm = app.getSystemService(android.net.ConnectivityManager::class.java)
    @Volatile private var mobileCheckedAt = 0L
    @Volatile private var mobileNow = false

    private fun typeOf(id: Long) = types.getOrPut(id) {
        val d = runBlocking { dao.get(id) }
        when (d?.kind) {
            null -> Category.OTHER.name
            Kind.TORRENT -> Kind.TORRENT
            Kind.HLS, Kind.DASH -> Category.VIDEO.name
            else -> Category.of(d.fileName, d.mime).name
        }
    }

    /** True when the phone's own connection is mobile data (asked at most every few seconds). */
    private fun onMobile(): Boolean {
        val now = System.currentTimeMillis()
        if (now - mobileCheckedAt > 5_000) {
            mobileCheckedAt = now
            mobileNow = runCatching {
                cm.activeNetwork?.let { cm.getNetworkCapabilities(it) }?.hasTransport(android.net.NetworkCapabilities.TRANSPORT_CELLULAR) == true
            }.getOrDefault(false)
        }
        return mobileNow
    }

    private fun hostOf(url: String) = runCatching { java.net.URI(url).host?.lowercase() }.getOrNull().orEmpty()

    private fun onProgress(id: Long, received: Long, total: Long?, speed: Long, connections: Int) {
        val before = lastReceived.put(id, received)
        if (before != null && received > before) {
            usage.add(received - before)
            stats.add(received - before, typeOf(id), onMobile())
            if (!usage.underCap(settings.dailyCapMb)) schedule()
        }
        _live.update { it + (id to Live(speed, connections)) }
        runBlocking { dao.setProgress(id, received, total) }
    }

    /** Engine callbacks arrive one at a time on the download's own coroutine, so writing synchronously keeps order. */
    private inner class Bridge(private val id: Long) : DownloadListener {
        override fun onInfo(info: FileInfo) = runBlocking {
            types.remove(id)
            dao.get(id)?.let {
                dao.update(it.copy(fileName = info.fileName, dir = info.dir.path, total = info.total, resumable = info.resumable,
                    mime = info.mime, finalUrl = info.finalUrl))
            }
            Unit
        }

        override fun onProgress(received: Long, total: Long?, bytesPerSecond: Long, connections: Int) =
            onProgress(id, received, total, bytesPerSecond, connections)

        override fun onCheckpoint(state: SavedState) = runBlocking {
            dao.get(id)?.let {
                dao.update(it.copy(pieces = state.pieces, validator = state.validator, received = state.received,
                    total = state.total, resumable = state.resumable, finalUrl = state.finalUrl))
            }
            Unit
        }
    }

    // ---- rules --------------------------------------------------------------------------------------------------

    private fun networkAllowed(): Boolean {
        val cm = app.getSystemService(ConnectivityManager::class.java)
        val caps = cm.getNetworkCapabilities(cm.activeNetwork) ?: return false
        if (!caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)) return false
        if (settings.vpnOnly && !caps.hasTransport(NetworkCapabilities.TRANSPORT_VPN)) return false
        if (!settings.wifiOnly) return true
        return caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) || caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET)
    }

    private fun batteryAllowed(): Boolean {
        val limit = settings.batteryStop
        if (limit <= 0 && !settings.chargingOnly) return true
        val status = ContextCompat.registerReceiver(app, null, IntentFilter(Intent.ACTION_BATTERY_CHANGED), ContextCompat.RECEIVER_NOT_EXPORTED)
            ?: return true
        val plugged = status.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0) != 0
        val level = status.getIntExtra(BatteryManager.EXTRA_LEVEL, 100) * 100 / status.getIntExtra(BatteryManager.EXTRA_SCALE, 100).coerceAtLeast(1)
        if (settings.chargingOnly) return plugged
        return plugged || level >= limit
    }

    fun scheduleWindowOpen(): Boolean =
        Window.open(settings.scheduleStart, settings.scheduleStop, Calendar.getInstance().let { it.get(Calendar.HOUR_OF_DAY) * 60 + it.get(Calendar.MINUTE) })

    /** Called by the scheduler alarm at the end of the window: scheduled downloads stop and wait for the next one. */
    fun closeScheduleWindow() = scope.launch {
        dao.all().filter { it.scheduled && it.status == Status.RUNNING && queues.get(it.queue) == null }.forEach { requeue += it.id; tasks[it.id]?.stop() }
    }

    /** End of an extra queue's hours: its running downloads stop and wait for the next time. */
    fun closeQueueWindow(queue: Int) = scope.launch {
        dao.all().filter { it.queue == queue && it.status == Status.RUNNING }.forEach { requeue += it.id; tasks[it.id]?.stop() }
    }

    fun setQueue(ids: Collection<Long>, queue: Int) = scope.launch {
        ids.forEach { id -> dao.get(id)?.let { dao.update(it.copy(queue = queue)) } }
        schedule()
    }

    /** A deleted queue's downloads go back to the main queue. */
    fun dropQueue(queue: Int) = scope.launch {
        dao.all().filter { it.queue == queue }.forEach { dao.update(it.copy(queue = 0)) }
        schedule()
    }

    private suspend fun watchTorrents(tree: String) = withContext(Dispatchers.IO) {
        com.amitdevstudio.dlora.torrent.WatchFolder.newTorrents(app, tree).forEach { (_, uri) ->
            runCatching {
                val bytes = app.contentResolver.openInputStream(uri)?.use { it.readBytes() } ?: return@runCatching
                val info = (runners[Kind.TORRENT] as? com.amitdevstudio.dlora.torrent.TorrentEngine ?: return@runCatching).keep(bytes)
                add(NewDownload(url = uri.toString(), fileName = info.name(), total = info.totalSize(), kind = Kind.TORRENT,
                    extra = com.amitdevstudio.dlora.torrent.TorrentChoice(info.infoHash().toHex()).encode()))
                android.util.Log.i("Dlora", "watch folder: added ${info.name()}")
            }
        }
    }

    private suspend fun cleanupOld() {
        val days = settings.removeFinishedDays
        if (days > 0) dao.deleteFinishedBefore(System.currentTimeMillis() - days * 86_400_000L)
    }

    fun activeCount() = tasks.size

    suspend fun get(id: Long) = dao.get(id)
    fun observe(id: Long) = dao.observe(id)

    companion object {
        val FALLBACK_UA = "Dlora/${com.amitdevstudio.dlora.BuildConfig.VERSION_NAME} (Android)"
        const val DEFAULT_UA = "Mozilla/5.0 (Linux; Android 14; Mobile) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0 Mobile Safari/537.36"
    }
}
