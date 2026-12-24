package com.amitdevstudio.dlora.util

import com.amitdevstudio.dlora.BuildConfig

/**
 * Google Play does not accept apps that download YouTube videos (YouTube's terms forbid it), so the Play build
 * neither catches nor adds them and says why. The GitHub/F-Droid build is not limited.
 */
object PlayRules {
    private val youtube = setOf("youtube.com", "youtu.be", "youtube-nocookie.com", "googlevideo.com", "youtubekids.com")

    fun isYouTube(url: String?): Boolean {
        val host = url?.substringAfter("://")?.substringBefore('/')?.substringBefore(':')?.lowercase() ?: return false
        return youtube.any { host == it || host.endsWith(".$it") }
    }

    /** True when this build must refuse [url] (or a video found on [page]). */
    fun refuses(url: String?, page: String? = null): Boolean = BuildConfig.PLAY && (isYouTube(url) || isYouTube(page))
}
