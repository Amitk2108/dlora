package com.amitdevstudio.dlora.player

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.annotation.OptIn
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.media3.common.MediaItem
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.ui.PlayerView
import com.amitdevstudio.dlora.data.db.parseHeaders

/**
 * Dlora's own player: plays finished files, files still downloading (when the format allows it) and media found
 * in the browser, sending that page's cookies, referer and user agent.
 */
@OptIn(UnstableApi::class)
class PlayerActivity : ComponentActivity() {
    private var player: ExoPlayer? = null

    override fun attachBaseContext(newBase: android.content.Context) = super.attachBaseContext(com.amitdevstudio.dlora.util.Lang.wrap(newBase))

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        WindowCompat.setDecorFitsSystemWindows(window, false)
        WindowInsetsControllerCompat(window, window.decorView).apply {
            hide(WindowInsetsCompat.Type.systemBars())
            systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        }
        val uri = intent.data ?: return finish()
        val headers = parseHeaders(intent.getStringExtra(EXTRA_HEADERS).orEmpty())
        val http = DefaultHttpDataSource.Factory().setAllowCrossProtocolRedirects(true).setDefaultRequestProperties(headers - "User-Agent")
        headers["User-Agent"]?.let { http.setUserAgent(it) }
        val p = ExoPlayer.Builder(this)
            .setMediaSourceFactory(DefaultMediaSourceFactory(DefaultDataSource.Factory(this, http)))
            .build()
        player = p
        val item = MediaItem.Builder().setUri(uri).apply { intent.getStringExtra(EXTRA_MIME)?.let { setMimeType(it) } }.build()
        p.setMediaItem(item)
        p.prepare()
        p.playWhenReady = true
        setContent {
            AndroidView(
                factory = { PlayerView(it).apply { this.player = p; setShowSubtitleButton(true); keepScreenOn = true } },
                modifier = Modifier.fillMaxSize().background(Color.Black),
            )
        }
    }

    override fun onStop() {
        super.onStop()
        player?.pause()
    }

    override fun onDestroy() {
        player?.release()
        player = null
        super.onDestroy()
    }

    companion object {
        private const val EXTRA_HEADERS = "headers"
        private const val EXTRA_MIME = "mime"

        /** [mime] helps for streams whose link has no .m3u8/.mpd ending. */
        fun play(context: Context, uri: Uri, headers: Map<String, String> = emptyMap(), mime: String? = null) {
            context.startActivity(
                Intent(context, PlayerActivity::class.java).setData(uri).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                    .putExtra(EXTRA_HEADERS, com.amitdevstudio.dlora.data.db.formatHeaders(headers)).putExtra(EXTRA_MIME, mime),
            )
        }
    }
}
