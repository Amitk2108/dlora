package com.amitdevstudio.dlora.util

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.Settings
import com.amitdevstudio.dlora.BuildConfig

/**
 * "All files access" (Android 11+). Without it Dlora can still save in its own Download/Dlora folder, but not into
 * folders other apps made, and after a reinstall it can no longer open its own unfinished files to resume them.
 * The Google Play build does not ask for it (Play allows it only for file managers).
 */
object StorageAccess {
    fun needed(): Boolean = !BuildConfig.PLAY && Build.VERSION.SDK_INT >= 30

    fun granted(): Boolean = !needed() || Environment.isExternalStorageManager()

    /** Opens Android's switch for Dlora; falls back to the list of all apps on phones that hide the direct page. */
    fun open(context: Context) {
        runCatching {
            context.startActivity(Intent(Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION, Uri.parse("package:${context.packageName}"))
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        }.onFailure {
            runCatching { context.startActivity(Intent(Settings.ACTION_MANAGE_ALL_FILES_ACCESS_PERMISSION).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
        }
    }
}
