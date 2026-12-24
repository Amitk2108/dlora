package com.amitdevstudio.dlora.data

import android.content.Context
import android.os.Environment
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import java.io.File

/** App settings, kept in SharedPreferences and published as a [StateFlow] so screens and the engine react at once. */
class Settings(context: Context) {
    private val prefs = context.getSharedPreferences("settings", Context.MODE_PRIVATE)
    private val _changes = MutableStateFlow(0)
    /** Bumps on every change; collect it to re-read values. */
    val changes: StateFlow<Int> = _changes

    private fun int(key: String, def: Int) = prefs.getInt(key, def)
    private fun long(key: String, def: Long) = prefs.getLong(key, def)
    private fun bool(key: String, def: Boolean) = prefs.getBoolean(key, def)
    private fun str(key: String, def: String) = prefs.getString(key, def) ?: def

    fun set(key: String, value: Any?) {
        prefs.edit().apply {
            when (value) {
                null -> remove(key)
                is Int -> putInt(key, value)
                is Long -> putLong(key, value)
                is Boolean -> putBoolean(key, value)
                is String -> putString(key, value)
                else -> error("unsupported $value")
            }
        }.apply()
        _changes.value++
    }

    // Downloads
    val maxConcurrent get() = int(K.MAX_CONCURRENT, 3)
    val parts get() = int(K.PARTS, 8)
    val autoStart get() = bool(K.AUTO_START, true)
    val wifiOnly get() = bool(K.WIFI_ONLY, false)
    /** Global speed limit in bytes per second; 0 means none. */
    val speedLimit get() = long(K.SPEED_LIMIT, 0)
    val retryLimit get() = int(K.RETRY_LIMIT, 10)
    val retryDelaySec get() = int(K.RETRY_DELAY, 2)
    val timeoutSec get() = int(K.TIMEOUT, 30)
    val userAgent get() = str(K.USER_AGENT, "")
    val folder get() = str(K.FOLDER, defaultFolder().path)
    val categoryFolders get() = bool(K.CATEGORY_FOLDERS, true)
    val batteryStop get() = int(K.BATTERY_STOP, 0)
    val skipEditor get() = bool(K.SKIP_EDITOR, false)
    val watchClipboard get() = bool(K.CLIPBOARD, true)
    val duplicateAction get() = str(K.DUPLICATE, "ask")
    val removeFinishedDays get() = int(K.REMOVE_FINISHED_DAYS, 0)

    /** "host=parts" per line: sites that allow fewer connections. */
    val siteParts: Map<String, Int>
        get() = str(K.SITE_PARTS, "").lines().mapNotNull { l -> l.split('=').takeIf { it.size == 2 }?.let { it[0].trim().lowercase() to (it[1].trim().toIntOrNull() ?: return@mapNotNull null) } }.toMap()

    val chargingOnly get() = bool(K.CHARGING_ONLY, false)
    val vpnOnly get() = bool(K.VPN_ONLY, false)
    val skipDuplicates get() = bool(K.SKIP_DUPLICATES, false)
    val unzip get() = bool(K.UNZIP, false)
    /** Set when Android killed Dlora while it was downloading; shows a help card once. */
    val killDetected get() = bool(K.KILL_DETECTED, false)
    val killHelpDismissed get() = bool(K.KILL_HELP_DISMISSED, false)

    val remote get() = bool(K.REMOTE, false)
    val remotePin get() = str(K.REMOTE_PIN, "")
    val remotePort get() = int(K.REMOTE_PORT, 8765)

    val checkUpdates get() = bool(K.CHECK_UPDATES, true)
    /** At most this many downloads at once from one site; 0 = no limit. */
    val perSiteConcurrent get() = int(K.PER_SITE, 0)
    /** Megabytes per day; 0 = no cap. */
    val dailyCapMb get() = int(K.DAILY_CAP, 0)
    /** Boost mode: on Wi-Fi, some parts also come over mobile data. Off by default. */
    val boost get() = bool(K.BOOST, false)
    /** Mobile data Boost may use per day, in MB; 0 means no limit. */
    val boostCapMb get() = int(K.BOOST_CAP, 1024)
    val boostChargingOnly get() = bool(K.BOOST_CHARGING, false)

    // Video streams
    val convertTs get() = bool(K.CONVERT_TS, true)
    val streamParallel get() = int(K.STREAM_PARALLEL, 6)
    val subtitles get() = bool(K.SUBTITLES, true)
    /** The user's own free OpenSubtitles.com API key, for "Find subtitles" (empty: not set up). */
    val openSubtitlesKey get() = str(K.OPENSUBTITLES_KEY, "")
    /** Subtitle languages to look for, as two-letter codes ("en,hi"); empty: the phone's language and English. */
    val subtitleLanguages get() = str(K.SUBTITLE_LANGS, "").ifBlank { listOf(java.util.Locale.getDefault().language, "en").distinct().joinToString(",") }

    // Torrents
    val torrentDht get() = bool(K.TORRENT_DHT, true)
    val torrentLsd get() = bool(K.TORRENT_LSD, true)
    val torrentSeed get() = bool(K.TORRENT_SEED, false)
    val torrentPublicTrackers get() = bool(K.TORRENT_PUBLIC_TRACKERS, true)
    /** KB/s, 0 = no limit. */
    val torrentUploadLimit get() = long(K.TORRENT_UPLOAD, 0)

    // Privacy: DNS over HTTPS ("" = system DNS) and proxy for downloads and the browser
    val doh get() = str(K.DOH, "")
    val proxyType get() = str(K.PROXY_TYPE, "none")
    val proxyHost get() = str(K.PROXY_HOST, "")
    val proxyPort get() = int(K.PROXY_PORT, 8080)
    val proxyUser get() = str(K.PROXY_USER, "")
    val proxyPass get() = str(K.PROXY_PASS, "")

    // Browser
    val adblock get() = bool(K.ADBLOCK, true)
    /** The block lists switched on (addresses); a new install starts with the catalogue's defaults. */
    val adblockLists: List<String>
        get() = prefs.getString(K.ADBLOCK_LISTS, null)?.lines()?.filter { it.isNotBlank() } ?: com.amitdevstudio.dlora.browser.FilterSources.defaults()
    fun setAdblockLists(urls: List<String>) = set(K.ADBLOCK_LISTS, urls.distinct().joinToString("\n"))
    /** Lists the user added by address (kept while switched off). */
    val adblockCustomLists: List<String> get() = str(K.ADBLOCK_CUSTOM_LISTS, "").lines().filter { it.isNotBlank() }
    fun setAdblockCustomLists(urls: List<String>) = set(K.ADBLOCK_CUSTOM_LISTS, urls.distinct().joinToString("\n"))
    val adblockAllow: Set<String> get() = prefs.getStringSet(K.ADBLOCK_ALLOW, emptySet()).orEmpty()
    fun setAdblockAllow(hosts: Set<String>) {
        prefs.edit().putStringSet(K.ADBLOCK_ALLOW, hosts).apply()
        _changes.value++
    }

    // Notifications
    val notifyProgress get() = bool(K.NOTIFY_PROGRESS, true)
    val notifyDone get() = bool(K.NOTIFY_DONE, true)
    val bubble get() = bool(K.BUBBLE, false)
    val appLock get() = bool(K.APP_LOCK, false)
    val alwaysRetry get() = bool(K.ALWAYS_RETRY, false)
    val preallocate get() = bool(K.PREALLOCATE, false)
    val wakeLock get() = bool(K.WAKE_LOCK, true)
    val wifiLock get() = bool(K.WIFI_LOCK, true)
    val keepScreenOn get() = bool(K.KEEP_SCREEN_ON, false)
    val streamInternal get() = bool(K.STREAM_INTERNAL, false)
    val scheduleNew get() = bool(K.SCHEDULE_NEW, false)
    val removeDone get() = bool(K.REMOVE_DONE, false)
    val moveDoneTo get() = str(K.MOVE_DONE_TO, "")
    val exitWhenDone get() = bool(K.EXIT_WHEN_DONE, false)
    val diagnostics get() = bool(K.DIAGNOSTICS, false)
    /** Extensions the clipboard watcher ignores, like "html, php". */
    val clipExclude get() = str(K.CLIP_EXCLUDE, "").split(',', ' ', ';').map { it.trim().trimStart('.').lowercase() }.filter { it.isNotEmpty() }.toSet()
    val clipFilesOnly get() = bool(K.CLIP_FILES_ONLY, false)
    val autoOpenPages get() = bool(K.AUTO_OPEN_PAGES, false)
    val bitsPerSecond get() = bool(K.BITS, false)
    val fullNames get() = bool(K.FULL_NAMES, false)
    val toastDone get() = bool(K.TOAST_DONE, false)
    val toastError get() = bool(K.TOAST_ERROR, false)
    /** Sound per event: a ringtone URI, or "" for none. */
    fun sound(event: String) = str(K.SOUND_PREFIX + event, "")
    val vibrate get() = bool(K.VIBRATE, false)
    val notifyPrivate get() = bool(K.NOTIFY_PRIVATE, false)
    val clearDone get() = bool(K.CLEAR_DONE, false)
    val summaryDetailed get() = bool(K.SUMMARY_DETAILED, false)
    val bubbleSpeed get() = bool(K.BUBBLE_SPEED, true)
    val adblockVpn get() = bool(K.ADBLOCK_VPN, false)
    /** Incoming torrent port; 0 = a random one. */
    val torrentPort get() = int(K.TORRENT_PORT, 0)
    val torrentAllTrackers get() = bool(K.TORRENT_ALL_TRACKERS, false)
    val torrentTrackerUrl get() = str(K.TORRENT_TRACKER_URL, "")
    val torrentValidateHttps get() = bool(K.TORRENT_VALIDATE_HTTPS, true)
    val torrentPex get() = bool(K.TORRENT_PEX, true)
    /** File-name template for new downloads, e.g. "{site}_{name}_{date}"; blank = the server's name. */
    val nameTemplate get() = str(K.NAME_TEMPLATE, "")
    /** How often automatic RSS feeds are read, in minutes. */
    val rssMinutes get() = int(K.RSS_MINUTES, 30)
    /** An expired link is looked for again on the page it came from, and the download continues. */
    val autoRefreshLinks get() = bool(K.AUTO_REFRESH_LINKS, true)
    /** Stop seeding at this upload/download ratio in percent (150 = 1.5); 0 = no limit. */
    val torrentSeedRatio get() = int(K.TORRENT_SEED_RATIO, 0)
    /** Stop seeding after this many minutes; 0 = no limit. */
    val torrentSeedMinutes get() = int(K.TORRENT_SEED_MINUTES, 0)
    /** Peer connection encryption: "enabled" (prefer), "forced" (only encrypted) or "disabled". */
    val torrentEncryption get() = str(K.TORRENT_ENCRYPTION, "enabled")
    val torrentAnonymous get() = bool(K.TORRENT_ANONYMOUS, false)
    /** A blocklist link (P2P, eMule .dat or CIDR lines); blank = no IP filter. */
    val torrentIpFilter get() = str(K.TORRENT_IP_FILTER, "")
    /** A folder (Android folder-picker address) whose new .torrent files start by themselves; blank = off. */
    val torrentWatch get() = str(K.TORRENT_WATCH, "")
    val torrentClientName get() = str(K.TORRENT_CLIENT_NAME, "")
    val torrentMerge get() = bool(K.TORRENT_MERGE, true)
    val torrentsOff get() = bool(K.TORRENTS_OFF, false)
    /** No screenshots or recent-apps preview while an incognito tab is open. */
    val incognitoSecure get() = bool(K.INCOGNITO_SECURE, true)
    val onboarded get() = bool(K.ONBOARDED, false)
    /** What a link shared to Dlora does: "ask", "download" or "browser". */
    val shareAction get() = str(K.SHARE_ACTION, "ask")
    val browserDark get() = bool(K.BROWSER_DARK, false)
    val captureMedia get() = bool(K.CAPTURE_MEDIA, true)
    /** Downloads stay out of gallery and music apps (a .nomedia file in the download folder). */
    val hideMedia get() = bool(K.HIDE_MEDIA, false)
    val backgroundPlay get() = bool(K.BACKGROUND_PLAY, false)
    /** Small vibrations on taps, switches and steps. */
    val haptics get() = bool(K.HAPTICS, true)

    // Scheduler: minutes after midnight, -1 = off
    val scheduleStart get() = int(K.SCHEDULE_START, -1)
    val scheduleStop get() = int(K.SCHEDULE_STOP, -1)

    // Look
    val theme get() = str(K.THEME, "system")
    val dynamicColor get() = bool(K.DYNAMIC_COLOR, false)

    fun defaultFolder(): File = File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS), "Dlora")

    object K {
        const val MAX_CONCURRENT = "max_concurrent"
        const val PARTS = "parts"
        const val AUTO_START = "auto_start"
        const val WIFI_ONLY = "wifi_only"
        const val SPEED_LIMIT = "speed_limit"
        const val RETRY_LIMIT = "retry_limit"
        const val RETRY_DELAY = "retry_delay"
        const val TIMEOUT = "timeout"
        const val USER_AGENT = "user_agent"
        const val FOLDER = "folder"
        const val CATEGORY_FOLDERS = "category_folders"
        const val BATTERY_STOP = "battery_stop"
        const val SKIP_EDITOR = "skip_editor"
        const val CLIPBOARD = "clipboard"
        const val DUPLICATE = "duplicate"
        const val REMOVE_FINISHED_DAYS = "remove_finished_days"
        const val SITE_PARTS = "site_parts"
        const val CHECK_UPDATES = "check_updates"
        const val PER_SITE = "per_site"
        const val DAILY_CAP = "daily_cap"
        const val BOOST = "boost"
        const val BOOST_CAP = "boost_cap_mb"
        const val BOOST_CHARGING = "boost_charging"
        const val REMOTE = "remote"
        const val REMOTE_PIN = "remote_pin"
        const val REMOTE_PORT = "remote_port"
        const val CHARGING_ONLY = "charging_only"
        const val VPN_ONLY = "vpn_only"
        const val SKIP_DUPLICATES = "skip_duplicates"
        const val UNZIP = "unzip"
        const val KILL_DETECTED = "kill_detected"
        const val KILL_HELP_DISMISSED = "kill_help_dismissed"
        const val CONVERT_TS = "convert_ts"
        const val STREAM_PARALLEL = "stream_parallel"
        const val SUBTITLES = "subtitles"
        const val OPENSUBTITLES_KEY = "opensubtitles_key"
        const val SUBTITLE_LANGS = "subtitle_langs"
        const val TORRENT_DHT = "torrent_dht"
        const val TORRENT_LSD = "torrent_lsd"
        const val TORRENT_SEED = "torrent_seed"
        const val TORRENT_PUBLIC_TRACKERS = "torrent_public_trackers"
        const val TORRENT_UPLOAD = "torrent_upload"
        const val DOH = "doh"
        const val PROXY_TYPE = "proxy_type"
        const val PROXY_HOST = "proxy_host"
        const val PROXY_PORT = "proxy_port"
        const val PROXY_USER = "proxy_user"
        const val PROXY_PASS = "proxy_pass"
        const val ADBLOCK = "adblock"
        const val ADBLOCK_LISTS = "adblock_lists"
        const val ADBLOCK_CUSTOM_LISTS = "adblock_custom_lists"
        const val ADBLOCK_ALLOW = "adblock_allow"
        const val NOTIFY_PROGRESS = "notify_progress"
        const val NOTIFY_DONE = "notify_done"
        const val BUBBLE = "bubble"
        const val APP_LOCK = "app_lock"
        const val ALWAYS_RETRY = "always_retry"
        const val PREALLOCATE = "preallocate"
        const val WAKE_LOCK = "wake_lock"
        const val WIFI_LOCK = "wifi_lock"
        const val KEEP_SCREEN_ON = "keep_screen_on"
        const val STREAM_INTERNAL = "stream_internal"
        const val SCHEDULE_NEW = "schedule_new"
        const val REMOVE_DONE = "remove_done"
        const val MOVE_DONE_TO = "move_done_to"
        const val EXIT_WHEN_DONE = "exit_when_done"
        const val DIAGNOSTICS = "diagnostics"
        const val CLIP_EXCLUDE = "clip_exclude"
        const val CLIP_FILES_ONLY = "clip_files_only"
        const val AUTO_OPEN_PAGES = "auto_open_pages"
        const val BITS = "bits"
        const val FULL_NAMES = "full_names"
        const val TOAST_DONE = "toast_done"
        const val TOAST_ERROR = "toast_error"
        const val SOUND_PREFIX = "sound_"
        const val VIBRATE = "vibrate"
        const val NOTIFY_PRIVATE = "notify_private"
        const val CLEAR_DONE = "clear_done"
        const val SUMMARY_DETAILED = "summary_detailed"
        const val BUBBLE_SPEED = "bubble_speed"
        const val ADBLOCK_VPN = "adblock_vpn"
        const val TORRENT_PORT = "torrent_port"
        const val TORRENT_ALL_TRACKERS = "torrent_all_trackers"
        const val TORRENT_TRACKER_URL = "torrent_tracker_url"
        const val TORRENT_VALIDATE_HTTPS = "torrent_validate_https"
        const val TORRENT_PEX = "torrent_pex"
        const val NAME_TEMPLATE = "name_template"
        const val RSS_MINUTES = "rss_minutes"
        const val AUTO_REFRESH_LINKS = "auto_refresh_links"
        const val TORRENT_SEED_RATIO = "torrent_seed_ratio"
        const val TORRENT_SEED_MINUTES = "torrent_seed_minutes"
        const val TORRENT_ENCRYPTION = "torrent_encryption"
        const val TORRENT_ANONYMOUS = "torrent_anonymous"
        const val TORRENT_IP_FILTER = "torrent_ip_filter"
        const val TORRENT_WATCH = "torrent_watch"
        const val TORRENT_CLIENT_NAME = "torrent_client_name"
        const val TORRENT_MERGE = "torrent_merge"
        const val TORRENTS_OFF = "torrents_off"
        const val INCOGNITO_SECURE = "incognito_secure"
        const val ONBOARDED = "onboarded"
        const val SHARE_ACTION = "share_action"
        const val BROWSER_DARK = "browser_dark"
        const val CAPTURE_MEDIA = "capture_media"
        const val HIDE_MEDIA = "hide_media"
        const val BACKGROUND_PLAY = "background_play"
        const val HAPTICS = "haptics"
        const val SCHEDULE_START = "schedule_start"
        const val SCHEDULE_STOP = "schedule_stop"
        const val THEME = "theme"
        const val DYNAMIC_COLOR = "dynamic_color"
    }
}
