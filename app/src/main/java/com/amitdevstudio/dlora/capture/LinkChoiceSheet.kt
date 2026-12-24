package com.amitdevstudio.dlora.capture

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Public
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.amitdevstudio.dlora.R
import com.amitdevstudio.dlora.util.Category

/** What to do with a link another app shared: download it, open it in Dlora's browser or another one, or copy it. */
enum class LinkChoice { DOWNLOAD, BROWSER, OTHER_BROWSER, COPY }

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LinkChoiceSheet(link: String, onDismiss: () -> Unit, onChoose: (LinkChoice, remember: Boolean) -> Unit) {
    var rememberIt by remember { mutableStateOf(false) }
    // A link without a file name ending is usually a page: the browser comes first then, so its downloads get caught.
    val name = link.substringBefore('?').substringBefore('#').substringAfterLast('/')
    val looksLikeFile = name.contains('.') && Category.of(name, null) != Category.OTHER &&
        !name.substringAfterLast('.').lowercase().let { it in setOf("html", "htm", "php", "asp", "aspx", "jsp") }
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        Column(Modifier.padding(horizontal = 20.dp).navigationBarsPadding()) {
            Text(stringResource(R.string.link_choice_title), style = MaterialTheme.typography.titleLarge)
            Spacer(Modifier.height(4.dp))
            Text(link, style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace), maxLines = 3, overflow = TextOverflow.Ellipsis,
                color = MaterialTheme.colorScheme.onSurfaceVariant)
            Spacer(Modifier.height(4.dp))
            Text(stringResource(if (looksLikeFile) R.string.link_looks_file else R.string.link_looks_page), style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.primary)
            Spacer(Modifier.height(12.dp))
            val download = @Composable { Choice(Icons.Default.Download, R.string.link_choice_download, R.string.link_choice_download_sum) { onChoose(LinkChoice.DOWNLOAD, rememberIt) } }
            val browser = @Composable { Choice(Icons.Default.Public, R.string.link_choice_browser, R.string.link_choice_browser_sum) { onChoose(LinkChoice.BROWSER, rememberIt) } }
            if (looksLikeFile) { download(); browser() } else { browser(); download() }
            Choice(Icons.AutoMirrored.Filled.OpenInNew, R.string.link_choice_other, null) { onChoose(LinkChoice.OTHER_BROWSER, false) }
            Choice(Icons.Default.ContentCopy, R.string.copy_link, null) { onChoose(LinkChoice.COPY, false) }
            Row(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).toggleable(rememberIt, role = Role.Checkbox) { rememberIt = it }.padding(vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Checkbox(rememberIt, onCheckedChange = null)
                Spacer(Modifier.width(8.dp))
                Text(stringResource(R.string.link_choice_remember), style = MaterialTheme.typography.bodyMedium)
            }
            Spacer(Modifier.height(12.dp))
        }
    }
}

@Composable
private fun Choice(icon: ImageVector, title: Int, summary: Int?, onClick: () -> Unit) {
    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).clickable(onClick = onClick).padding(vertical = 12.dp, horizontal = 4.dp),
        verticalAlignment = Alignment.CenterVertically) {
        Icon(icon, null, Modifier.size(26.dp), tint = MaterialTheme.colorScheme.primary)
        Spacer(Modifier.width(16.dp))
        Column {
            Text(stringResource(title), style = MaterialTheme.typography.titleMedium)
            summary?.let { Text(stringResource(it), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
        }
    }
}
