package com.amitdevstudio.dlora.ui.main

import android.provider.Settings as AndroidSettings
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.InsertDriveFile
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.Android
import androidx.compose.material.icons.filled.Archive
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Hub
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Movie
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.LinearWavyProgressIndicator
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SwipeToDismissBox
import androidx.compose.material3.SwipeToDismissBoxValue
import androidx.compose.material3.Text
import androidx.compose.material3.rememberSwipeToDismissBoxState
import androidx.compose.material3.toShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.amitdevstudio.dlora.R
import com.amitdevstudio.dlora.app
import com.amitdevstudio.dlora.data.db.Download
import com.amitdevstudio.dlora.data.db.Kind
import com.amitdevstudio.dlora.data.db.Status
import com.amitdevstudio.dlora.download.Live
import com.amitdevstudio.dlora.util.Category
import com.amitdevstudio.dlora.util.Format
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

fun Category.icon(): ImageVector = when (this) {
    Category.VIDEO -> Icons.Default.Movie
    Category.AUDIO -> Icons.Default.MusicNote
    Category.IMAGE -> Icons.Default.Image
    Category.DOCUMENT -> Icons.Default.Description
    Category.ARCHIVE -> Icons.Default.Archive
    Category.APP -> Icons.Default.Android
    Category.TORRENT -> com.amitdevstudio.dlora.ui.DloraIcons.Magnet
    Category.OTHER -> Icons.AutoMirrored.Filled.InsertDriveFile
}

/** The file type, with torrents always shown as torrents (their names rarely have an extension). */
fun Download.category(): Category = if (kind == Kind.TORRENT) Category.TORRENT else Category.of(fileName, mime)

fun Download.title(): String = fileName.ifBlank { url.substringAfter("://").substringBefore('/') }

@Composable
private fun categoryColors(c: Category): Pair<Color, Color> {
    val s = MaterialTheme.colorScheme
    return when (c) {
        Category.VIDEO -> s.primaryContainer to s.onPrimaryContainer
        Category.AUDIO -> s.tertiaryContainer to s.onTertiaryContainer
        Category.IMAGE, Category.TORRENT -> s.secondaryContainer to s.onSecondaryContainer
        Category.ARCHIVE, Category.APP -> s.surfaceContainerHighest to s.onSurface
        else -> s.surfaceContainerHigh to s.onSurfaceVariant
    }
}

fun toggleIcon(status: Int): ImageVector = when (status) {
    Status.RUNNING, Status.QUEUED -> Icons.Default.Pause
    Status.DONE -> Icons.AutoMirrored.Filled.OpenInNew
    Status.FAILED -> Icons.Default.Refresh
    else -> Icons.Default.PlayArrow
}
