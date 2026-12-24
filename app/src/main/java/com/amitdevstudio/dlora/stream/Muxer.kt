package com.amitdevstudio.dlora.stream

import android.content.Context
import android.os.Handler
import android.os.Looper
import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.util.UnstableApi
import androidx.media3.transformer.Composition
import androidx.media3.transformer.EditedMediaItem
import androidx.media3.transformer.EditedMediaItemSequence
import androidx.media3.transformer.ExportException
import androidx.media3.transformer.ExportResult
import androidx.media3.transformer.Transformer
import kotlinx.coroutines.suspendCancellableCoroutine
import java.io.File
import kotlin.coroutines.resume

/** Remuxes with Media3: copies the audio and video samples into an MP4 without re-encoding whenever it can. */
@OptIn(UnstableApi::class)
object Muxer {
    /**
     * [video] may already hold audio; [audio] is a separate audio-only file or null. Returns null on success, else the error.
     * With [copyAudio] false the audio is converted (to AAC), for formats an MP4 cannot carry as they are, such as MP3.
     */
    suspend fun toMp4(context: Context, video: File, audio: File?, output: File, copyAudio: Boolean = true): String? {
        val sequences = buildList {
            val v = EditedMediaItem.Builder(MediaItem.fromUri(video.toURI().toString())).setRemoveAudio(audio != null).build()
            add(EditedMediaItemSequence.Builder(if (audio != null) setOf(C.TRACK_TYPE_VIDEO) else setOf(C.TRACK_TYPE_VIDEO, C.TRACK_TYPE_AUDIO)).addItem(v).build())
            if (audio != null) {
                val a = EditedMediaItem.Builder(MediaItem.fromUri(audio.toURI().toString())).setRemoveVideo(true).build()
                add(EditedMediaItemSequence.Builder(setOf(C.TRACK_TYPE_AUDIO)).addItem(a).build())
            }
        }
        val composition = Composition.Builder(sequences).setTransmuxAudio(copyAudio).setTransmuxVideo(true).build()
        output.delete()
        val main = Handler(Looper.getMainLooper())
        // Transformer must be created and started on a thread with a Looper; its callbacks come back there.
        return suspendCancellableCoroutine { cont ->
            main.post {
                val transformer = Transformer.Builder(context.applicationContext)
                    .addListener(object : Transformer.Listener {
                        override fun onCompleted(composition: Composition, exportResult: ExportResult) {
                            if (cont.isActive) cont.resume(null)
                        }

                        override fun onError(composition: Composition, exportResult: ExportResult, exportException: ExportException) {
                            output.delete()
                            if (cont.isActive) cont.resume(exportException.message ?: exportException.errorCodeName)
                        }
                    })
                    .build()
                transformer.start(composition, output.path)
                cont.invokeOnCancellation { main.post { transformer.cancel() } }
            }
        }
    }
}
