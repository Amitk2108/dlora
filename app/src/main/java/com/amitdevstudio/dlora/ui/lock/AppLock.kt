package com.amitdevstudio.dlora.ui.lock

import android.app.Activity
import android.app.Application
import android.app.KeyguardManager
import android.content.Context
import android.hardware.biometrics.BiometricManager
import android.hardware.biometrics.BiometricPrompt
import android.os.Build
import android.os.Bundle
import android.os.CancellationSignal
import androidx.activity.compose.LocalActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.amitdevstudio.dlora.R
import com.amitdevstudio.dlora.app

/**
 * Optional app lock: Dlora asks for the fingerprint, face or screen lock when it opens, and again after being
 * away for more than a minute. It uses only Android's own prompts; Dlora never sees or stores the secret.
 */
object AppLock : Application.ActivityLifecycleCallbacks {
    private const val GRACE_MS = 60_000L
    var locked by mutableStateOf(true)
        private set
    private var started = 0
    /** True while one of Dlora's screens is on display (the floating bubble hides then). */
    val visible get() = started > 0
    private var leftAt = 0L

    /** Only a phone with a screen lock can use the app lock (otherwise nobody could unlock it). */
    fun available(context: Context) = context.getSystemService(KeyguardManager::class.java).isDeviceSecure

    private fun enabled(context: Context) = context.app.settings.appLock && available(context)

    fun unlock() {
        locked = false
    }

    override fun onActivityStarted(activity: Activity) {
        if (started++ == 0 && enabled(activity) && System.currentTimeMillis() - leftAt > GRACE_MS) locked = true
        if (!enabled(activity)) locked = false
    }

    override fun onActivityStopped(activity: Activity) {
        if (--started == 0) leftAt = System.currentTimeMillis()
    }

    override fun onActivityCreated(activity: Activity, savedInstanceState: Bundle?) {
        // Keeps downloads and browsing out of the recent-apps preview while the lock is on.
        if (Build.VERSION.SDK_INT >= 33) activity.setRecentsScreenshotEnabled(!enabled(activity))
    }

    override fun onActivityResumed(activity: Activity) {}
    override fun onActivityPaused(activity: Activity) {}
    override fun onActivitySaveInstanceState(activity: Activity, outState: Bundle) {}
    override fun onActivityDestroyed(activity: Activity) {}

    /** Shows Android's prompt; Android 9 and older (or a prompt that fails) use the screen-lock confirmation ([fallback]). */
    fun prompt(activity: Activity, fallback: (android.content.Intent) -> Unit) {
        val title = activity.getString(R.string.unlock_dlora)
        if (Build.VERSION.SDK_INT >= 29 && runCatching { biometric(activity, title) }.isSuccess) return
        @Suppress("DEPRECATION")
        val intent = activity.getSystemService(KeyguardManager::class.java).createConfirmDeviceCredentialIntent(title, null)
        if (intent == null) unlock() else fallback(intent)
    }

    @androidx.annotation.RequiresApi(29)
    private fun biometric(activity: Activity, title: String) {
        val b = BiometricPrompt.Builder(activity).setTitle(title)
        if (Build.VERSION.SDK_INT >= 30) {
            b.setAllowedAuthenticators(BiometricManager.Authenticators.BIOMETRIC_WEAK or BiometricManager.Authenticators.DEVICE_CREDENTIAL)
        } else {
            @Suppress("DEPRECATION") b.setDeviceCredentialAllowed(true)
        }
        b.build().authenticate(CancellationSignal(), activity.mainExecutor, object : BiometricPrompt.AuthenticationCallback() {
            override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) = unlock()
        })
    }
}

/** Shows [content] only when the app is unlocked; otherwise a lock screen that asks right away. */
@Composable
fun LockGate(content: @Composable () -> Unit) {
    if (!AppLock.locked) return content()
    val activity = LocalActivity.current ?: return content()
    val confirm = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) {
        if (it.resultCode == Activity.RESULT_OK) AppLock.unlock()
    }
    val ask = { AppLock.prompt(activity) { intent -> confirm.launch(intent) } }
    LaunchedEffect(Unit) { ask() }
    Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.surface), contentAlignment = Alignment.Center) {
        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(16.dp)) {
            Icon(Icons.Default.Lock, null, Modifier.size(48.dp), tint = MaterialTheme.colorScheme.primary)
            Text(stringResource(R.string.dlora_locked), style = MaterialTheme.typography.titleLarge)
            FilledTonalButton(onClick = ask) { Text(stringResource(R.string.unlock)) }
        }
    }
}
