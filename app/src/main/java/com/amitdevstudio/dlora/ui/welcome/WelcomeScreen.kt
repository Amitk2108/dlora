package com.amitdevstudio.dlora.ui.welcome

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.PowerManager
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.BatteryChargingFull
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.toShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.core.content.ContextCompat
import com.amitdevstudio.dlora.BuildConfig
import com.amitdevstudio.dlora.R
import kotlinx.coroutines.launch

/**
 * First start: three short pages (what Dlora is, how parts make it fast, the permissions it needs and why).
 * Every page can be skipped; nothing is asked without the user tapping a button.
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun WelcomeScreen(onDone: () -> Unit) {
    val pager = rememberPagerState { 3 }
    val scope = rememberCoroutineScope()
    Column(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.surface).statusBarsPadding().navigationBarsPadding()) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp), horizontalArrangement = Arrangement.End) {
            TextButton(onClick = onDone) { Text(stringResource(R.string.skip)) }
        }
        HorizontalPager(pager, Modifier.weight(1f)) { page ->
            when (page) {
                0 -> Page(stringResource(R.string.welcome_title), stringResource(R.string.welcome_body)) { Hero() }
                1 -> Page(stringResource(R.string.welcome_parts_title), stringResource(R.string.welcome_parts_body)) { PartsDemo() }
                else -> Page(stringResource(R.string.welcome_permissions_title), stringResource(R.string.welcome_permissions_body)) { Permissions() }
            }
        }
        Row(Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 16.dp), verticalAlignment = Alignment.CenterVertically) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.weight(1f)) {
                repeat(3) { i ->
                    Box(Modifier.size(width = if (i == pager.currentPage) 24.dp else 8.dp, height = 8.dp).clip(CircleShape)
                        .background(if (i == pager.currentPage) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant))
                }
            }
            if (pager.currentPage > 0) TextButton(onClick = { scope.launch { pager.animateScrollToPage(pager.currentPage - 1) } }) { Text(stringResource(R.string.back)) }
            Spacer(Modifier.width(8.dp))
            Button(onClick = { if (pager.currentPage == 2) onDone() else scope.launch { pager.animateScrollToPage(pager.currentPage + 1) } }) {
                Text(stringResource(if (pager.currentPage == 2) R.string.start else R.string.next))
            }
        }
    }
}

@Composable
private fun Page(title: String, body: String, art: @Composable () -> Unit) {
    Column(Modifier.fillMaxSize().padding(horizontal = 28.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
        art()
        Spacer(Modifier.height(36.dp))
        Text(title, style = MaterialTheme.typography.headlineMedium, textAlign = TextAlign.Center)
        Spacer(Modifier.height(12.dp))
        Text(body, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center)
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun Hero() {
    Box(Modifier.size(168.dp).clip(MaterialShapes.Cookie12Sided.toShape()).background(MaterialTheme.colorScheme.primaryContainer), contentAlignment = Alignment.Center) {
        Icon(Icons.Default.Download, null, Modifier.size(72.dp), tint = MaterialTheme.colorScheme.onPrimaryContainer)
    }
}

/** Eight parts filling at different speeds, then the same bar as one file. */
@Composable
private fun PartsDemo() {
    val t by rememberInfiniteTransition(label = "parts").animateFloat(0f, 1f, infiniteRepeatable(tween(3200), RepeatMode.Restart), label = "t")
    val done = MaterialTheme.colorScheme.primary
    val track = MaterialTheme.colorScheme.surfaceContainerHighest
    val gap = MaterialTheme.colorScheme.surface
    val speeds = remember { floatArrayOf(1.0f, 0.8f, 1.3f, 0.9f, 1.1f, 0.7f, 1.2f, 1.0f) }
    Canvas(Modifier.fillMaxWidth().height(56.dp).clip(RoundedCornerShape(14.dp))) {
        drawRect(track)
        val w = size.width / speeds.size
        speeds.forEachIndexed { i, s ->
            val fill = (t * 1.25f * s).coerceAtMost(1f)
            drawRect(done, topLeft = Offset(i * w, 0f), size = Size(w * fill, size.height))
            if (i > 0 && t < 0.9f) drawRect(gap, topLeft = Offset(i * w - 1.5f, 0f), size = Size(3f, size.height))
        }
    }
}

@Composable
private fun Permissions() {
    val context = LocalContext.current
    var refresh by remember { mutableIntStateOf(0) }
    val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { refresh++ }
    // Check again whenever the user comes back (for example from the battery settings screen).
    LifecycleResumeEffect(Unit) {
        refresh++
        onPauseOrDispose { }
    }
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        val notifications = remember(refresh) {
            Build.VERSION.SDK_INT < 33 || ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED
        }
        PermissionRow(Icons.Default.Notifications, stringResource(R.string.perm_notifications), stringResource(R.string.perm_notifications_why), notifications) {
            if (Build.VERSION.SDK_INT >= 33) ask.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
        val pm = context.getSystemService(PowerManager::class.java)
        val battery = remember(refresh) { pm.isIgnoringBatteryOptimizations(context.packageName) }
        PermissionRow(Icons.Default.BatteryChargingFull, stringResource(R.string.perm_battery), stringResource(R.string.perm_battery_why), battery) {
            context.startActivity(
                if (BuildConfig.PLAY) Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS)
                else Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, Uri.parse("package:${context.packageName}")),
            )
        }
    }
}

@Composable
private fun PermissionRow(icon: ImageVector, title: String, why: String, granted: Boolean, onAllow: () -> Unit) {
    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(MaterialTheme.colorScheme.surfaceContainerLow).padding(16.dp),
        verticalAlignment = Alignment.CenterVertically) {
        Icon(icon, null, tint = MaterialTheme.colorScheme.primary)
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleSmall)
            Text(why, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Spacer(Modifier.width(8.dp))
        if (granted) Icon(Icons.Default.CheckCircle, stringResource(R.string.allowed), tint = MaterialTheme.colorScheme.primary)
        else FilledTonalButton(onClick = onAllow) { Text(stringResource(R.string.allow)) }
    }
}
