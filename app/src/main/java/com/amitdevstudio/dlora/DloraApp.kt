package com.amitdevstudio.dlora

import android.app.Application
import android.content.Context
import com.amitdevstudio.dlora.data.Settings
import com.amitdevstudio.dlora.data.db.AppDatabase
import com.amitdevstudio.dlora.download.DownloadManager
import com.amitdevstudio.dlora.download.Notifications
import com.amitdevstudio.dlora.download.Scheduler
import com.amitdevstudio.dlora.data.db.Kind
import com.amitdevstudio.dlora.stream.StreamRunner
import com.amitdevstudio.dlora.torrent.TorrentEngine
import com.amitdevstudio.dlora.browser.Blocker
import com.amitdevstudio.dlora.browser.UserScriptStore
import com.amitdevstudio.dlora.download.RemoteServer
import kotlinx.coroutines.launch

class DloraApp : Application() {
    val settings by lazy { Settings(this) }
    val db by lazy { AppDatabase.create(this) }
    val downloads by lazy {
        // The queue must never start a second time inside the incognito browser's process.
        check(!acr.browser.lightning.Lightning.isIncognitoProcess(this)) { "download queue opened in the incognito process" }
        DownloadManager(this, db, settings)
    }
    val torrents by lazy { TorrentEngine(this, downloads, settings) }
    val blocker by lazy { Blocker(this, settings) { downloads.httpClient() } }
    val userScripts by lazy { UserScriptStore(this) }
    val siteSettings by lazy { com.amitdevstudio.dlora.browser.SiteSettings(this) }
    val logins by lazy { com.amitdevstudio.dlora.data.Logins(this) }
    val rss by lazy { com.amitdevstudio.dlora.rss.RssFeeds(this) }
    @Volatile var remote: RemoteServer? = null

    override fun onCreate() {
        super.onCreate()
        acr.browser.lightning.Lightning.onAppCreate(this)
        acr.browser.lightning.Lightning.host = com.amitdevstudio.dlora.web.DloraBrowserHost(this)
        // Every file type the phone knows gets its ending, not only the engine's own short list.
        com.amitdevstudio.dlora.engine.FileNames.systemExtension = { android.webkit.MimeTypeMap.getSingleton().getExtensionFromMimeType(it) }
        // Incognito tabs run in their own process: the download queue, services and alarms live in the main one only.
        if (acr.browser.lightning.Lightning.isIncognitoProcess(this)) return
        com.amitdevstudio.dlora.util.CrashLog.install(this)
        registerActivityLifecycleCallbacks(com.amitdevstudio.dlora.ui.lock.AppLock)
        Notifications.createChannels(this)
        downloads.runners[Kind.TORRENT] = torrents
        downloads.runners[Kind.FTP] = com.amitdevstudio.dlora.download.FtpRunner()
        StreamRunner(this, downloads, settings).let {
            downloads.runners[Kind.HLS] = it
            downloads.runners[Kind.DASH] = it
        }
        downloads.schedule()
        Scheduler.arm(this)
        // Automatic RSS feeds are read while Dlora runs, each when its interval has passed.
        downloads.scope.launch(kotlinx.coroutines.Dispatchers.IO) {
            while (true) {
                kotlinx.coroutines.delay(60_000)
                val every = settings.rssMinutes * 60_000L
                rss.all().filter { it.auto && System.currentTimeMillis() - it.lastCheck >= every }
                    .forEach { runCatching { rss.check(downloads.httpClient(), it, downloads) } }
            }
        }
        // The LAN remote follows its setting for as long as the app process lives.
        downloads.scope.launch {
            settings.changes.collect {
                com.amitdevstudio.dlora.util.Format.bits = settings.bitsPerSecond
                val want = settings.remote && settings.remotePin.isNotBlank()
                if (want && remote?.port != settings.remotePort) {
                    remote?.stop()
                    remote = runCatching { RemoteServer(downloads, settings.remotePin, settings.remotePort).also { it.start() } }.getOrNull()
                } else if (!want) {
                    remote?.stop()
                    remote = null
                }
            }
        }
    }
}

val Context.app: DloraApp get() = applicationContext as DloraApp
