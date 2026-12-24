package com.amitdevstudio.dlora.ui.main

import androidx.compose.material.icons.filled.ViewList
import com.amitdevstudio.dlora.ui.rememberHaptics
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.HelpOutline
import androidx.compose.material.icons.automirrored.filled.Sort
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AllInclusive
import androidx.compose.material.icons.filled.CalendarToday
import androidx.compose.material.icons.filled.CallSplit
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.DataUsage
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.DoneAll
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.Event
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.Hub
import androidx.compose.material.icons.filled.Layers
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Public
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.SelectAll
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material3.DrawerValue
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.LeadingIconTab
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalDrawerSheet
import androidx.compose.material3.ModalNavigationDrawer
import androidx.compose.material3.NavigationDrawerItem
import androidx.compose.material3.NavigationDrawerItemDefaults
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.PrimaryScrollableTabRow
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.rememberDrawerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.amitdevstudio.dlora.R
import com.amitdevstudio.dlora.app
import com.amitdevstudio.dlora.web.WebActivity
import com.amitdevstudio.dlora.data.Settings.K
import com.amitdevstudio.dlora.data.db.Download
import com.amitdevstudio.dlora.data.db.Kind
import com.amitdevstudio.dlora.data.db.Status
import com.amitdevstudio.dlora.download.Live
import com.amitdevstudio.dlora.ui.theme.StatusColors
import com.amitdevstudio.dlora.ui.theme.tint
import com.amitdevstudio.dlora.util.Category
import com.amitdevstudio.dlora.util.Files
import com.amitdevstudio.dlora.util.Format
import java.io.File
import kotlinx.coroutines.launch

/** The list's tabs. */
enum class Tab(val label: Int, val icon: androidx.compose.ui.graphics.vector.ImageVector) {
    ALL(R.string.tab_all, Icons.Default.AllInclusive), DOWNLOADING(R.string.tab_downloading, Icons.Default.Download),
    FINISHED(R.string.tab_finished, Icons.Default.DoneAll), ERROR(R.string.tab_error, Icons.Default.ErrorOutline),
    SCHEDULER(R.string.tab_scheduler, Icons.Default.Schedule);

    fun has(d: Download) = when (this) {
        ALL -> true
        DOWNLOADING -> d.status != Status.DONE && d.status != Status.FAILED
        FINISHED -> d.status == Status.DONE
        ERROR -> d.status == Status.FAILED
        SCHEDULER -> d.scheduled && d.status != Status.DONE
    }
}

/** The sort menu: date, name and size both ways, plus the queue order (move up / down). */
enum class Sort(val label: Int) {
    DATE_DESC(R.string.sort_date_desc), DATE_ASC(R.string.sort_date_asc), NAME_ASC(R.string.sort_name_asc), NAME_DESC(R.string.sort_name_desc),
    SIZE_DESC(R.string.sort_size_desc), SIZE_ASC(R.string.sort_size_asc), CUSTOM(R.string.sort_custom),
}

/** A menu entry added by later features (browser, torrents, import...). */
data class MenuEntry(val label: Int, val onClick: () -> Unit)

/**
 * The download list laid out with a side drawer with file types and quick settings, a toolbar with search,
 * sort, browser and torrent buttons, tabs, plain rows with a progress bar and their own button, and a + button.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MainScreen(
    snackbar: SnackbarHostState,
    onAdd: () -> Unit,
    onPaste: (() -> Unit)?,
    onSettings: () -> Unit,
    onImportFile: () -> Unit = {},
    onTorrentFile: () -> Unit = {},
    onTorrentSearch: () -> Unit = {},
    onScanQr: () -> Unit = {},
    onQrPicture: () -> Unit = {},
    extraMenu: List<MenuEntry> = emptyList(),
    onOpenTorrent: (Long) -> Unit = {},
    onOpenDetails: (Long) -> Unit = {},
    onHelp: () -> Unit = {},
    banner: (@Composable () -> Unit)? = null,
) {
    val context = LocalContext.current
    val haptics = LocalHapticFeedback.current
    val feel = rememberHaptics()
    val scope = rememberCoroutineScope()
    val manager = context.app.downloads
    val all by manager.downloads.collectAsStateWithLifecycle(emptyList())
    val live by manager.live.collectAsStateWithLifecycle()

    var tab by rememberSaveable { mutableStateOf(Tab.ALL) }
    var category by rememberSaveable { mutableStateOf<Category?>(null) }
    /** Added within this many days; 0 = any time. */
    var period by rememberSaveable { mutableIntStateOf(0) }
    var sort by rememberSaveable { mutableStateOf(Sort.DATE_DESC) }
    var query by rememberSaveable { mutableStateOf("") }
    var searching by rememberSaveable { mutableStateOf(false) }
    var selected by remember { mutableStateOf(setOf<Long>()) }
    var actionsFor by remember { mutableStateOf<Long?>(null) }
    var confirmDelete by remember { mutableStateOf<Set<Long>?>(null) }
    var addMenu by remember { mutableStateOf(false) }
    val drawer = rememberDrawerState(DrawerValue.Closed)
    val listState = rememberLazyListState()
    // Total speed of the last 40 seconds for the summary card's graph (only while this screen is open).
    val speedSamples = remember { mutableStateListOf<Long>() }
    LaunchedEffect(Unit) {
        while (true) {
            speedSamples.add(manager.live.value.values.sumOf { it.speed })
            if (speedSamples.size > 40) speedSamples.removeAt(0)
            kotlinx.coroutines.delay(1000)
        }
    }

    val filtered = all.asSequence()
        .filter { category == null || it.category() == category }
        .filter { period == 0 || it.createdAt >= startOfDay() - (period - 1) * 86_400_000L }
        .filter { query.isBlank() || it.fileName.contains(query, true) || it.url.contains(query, true) }
        .toList()
    val visible = filtered.filter { tab.has(it) }.let { l ->
        when (sort) {
            Sort.CUSTOM -> l
            Sort.DATE_DESC -> l.sortedByDescending { it.createdAt }
            Sort.DATE_ASC -> l.sortedBy { it.createdAt }
            Sort.NAME_ASC -> l.sortedBy { it.title().lowercase() }
            Sort.NAME_DESC -> l.sortedByDescending { it.title().lowercase() }
            Sort.SIZE_DESC -> l.sortedByDescending { it.total ?: 0 }
            Sort.SIZE_ASC -> l.sortedBy { it.total ?: 0 }
        }
    }

    val running = all.filter { it.status == Status.RUNNING }
    val waiting = all.count { it.status == Status.QUEUED || it.status == Status.WAITING || it.status == Status.PAUSED }
    val speed = running.sumOf { live[it.id]?.speed ?: 0 }
    val subtitle = when {
        running.isNotEmpty() -> pluralStringResource(R.plurals.summary_running, running.size, running.size, Format.speed(speed))
        waiting > 0 -> pluralStringResource(R.plurals.summary_waiting, waiting, waiting)
        all.isEmpty() -> stringResource(R.string.summary_empty)
        else -> pluralStringResource(R.plurals.summary_done, all.size, all.size)
    }

    BackHandler(enabled = selected.isNotEmpty() || searching || drawer.isOpen) {
        when {
            drawer.isOpen -> scope.launch { drawer.close() }
            selected.isNotEmpty() -> selected = emptySet()
            else -> { searching = false; query = "" }
        }
    }

    ModalNavigationDrawer(
        drawerState = drawer,
        drawerContent = {
            DloraDrawer(all, category, period,
                onCategory = { category = it; scope.launch { drawer.close() } },
                onPeriod = { period = it; scope.launch { drawer.close() } },
                onBrowser = { scope.launch { drawer.close() }; WebActivity.open(context) },
                onSettings = { scope.launch { drawer.close() }; onSettings() },
                onHelp = { scope.launch { drawer.close() }; onHelp() },
            )
        },
    ) {
        val scroll = TopAppBarDefaults.pinnedScrollBehavior()
        Scaffold(
            modifier = Modifier.nestedScroll(scroll.nestedScrollConnection),
            snackbarHost = { SnackbarHost(snackbar, Modifier.padding(bottom = 72.dp)) },
            topBar = {
                Column {
                    when {
                        selected.isNotEmpty() -> SelectionBar(selected, visible, all,
                            onClear = { selected = emptySet() }, onSelectAll = { selected = visible.map { it.id }.toSet() },
                            onDelete = { confirmDelete = selected })
                        searching -> TopAppBar(
                            title = {
                                TextField(
                                    value = query, onValueChange = { query = it }, singleLine = true,
                                    placeholder = { Text(stringResource(R.string.search_hint)) },
                                    colors = TextFieldDefaults.colors(
                                        focusedContainerColor = Color.Transparent, unfocusedContainerColor = Color.Transparent,
                                        focusedIndicatorColor = Color.Transparent, unfocusedIndicatorColor = Color.Transparent,
                                    ),
                                    modifier = Modifier.fillMaxWidth(),
                                )
                            },
                            navigationIcon = {
                                IconButton(onClick = { searching = false; query = "" }) { Icon(Icons.AutoMirrored.Filled.ArrowBack, stringResource(R.string.back)) }
                            },
                        )
                        else -> TopAppBar(
                            navigationIcon = { IconButton(onClick = { feel.click(); scope.launch { drawer.open() } }) { Icon(Icons.Default.Menu, stringResource(R.string.open_menu)) } },
                            title = {
                                Column {
                                    Text(stringResource(R.string.app_name), fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    Text(subtitle, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1, overflow = TextOverflow.Ellipsis)
                                }
                            },
                            actions = {
                                IconButton(onClick = { searching = true }) { Icon(Icons.Default.Search, stringResource(R.string.search)) }
                                Box {
                                    var open by remember { mutableStateOf(false) }
                                    IconButton(onClick = { open = true }) { Icon(Icons.AutoMirrored.Filled.Sort, stringResource(R.string.sort)) }
                                    DropdownMenu(open, { open = false }) {
                                        Sort.entries.forEach { s ->
                                            DropdownMenuItem(text = { Text(stringResource(s.label)) }, onClick = { feel.segment(); sort = s; open = false },
                                                trailingIcon = { if (s == sort) Icon(Icons.Default.Check, null) })
                                        }
                                    }
                                }
                                IconButton(onClick = { WebActivity.open(context) }) { Icon(Icons.Default.Public, stringResource(R.string.browser_title)) }
                                Box {
                                    var open by remember { mutableStateOf(false) }
                                    IconButton(onClick = { open = true }) { Icon(com.amitdevstudio.dlora.ui.DloraIcons.Magnet, stringResource(R.string.add_torrent)) }
                                    DropdownMenu(open, { open = false }) {
                                        DropdownMenuItem(text = { Text(stringResource(R.string.ts_title)) }, leadingIcon = { Icon(Icons.Default.Search, null) },
                                            onClick = { open = false; onTorrentSearch() })
                                        DropdownMenuItem(text = { Text(stringResource(R.string.magnet_link)) }, onClick = { open = false; onAdd() })
                                        DropdownMenuItem(text = { Text(stringResource(R.string.open_torrent)) }, onClick = { open = false; onTorrentFile() })
                                    }
                                }
                                Box {
                                    var open by remember { mutableStateOf(false) }
                                    IconButton(onClick = { open = true }) { Icon(Icons.Default.MoreVert, stringResource(R.string.more)) }
                                    DropdownMenu(open, { open = false }) {
                                        DropdownMenuItem(text = { Text(stringResource(R.string.start_all)) }, leadingIcon = { Icon(Icons.Default.PlayArrow, null) },
                                            onClick = { open = false; manager.startAll() })
                                        DropdownMenuItem(text = { Text(stringResource(R.string.pause_all)) }, leadingIcon = { Icon(Icons.Default.Pause, null) },
                                            onClick = { open = false; manager.pauseAll() })
                                        DropdownMenuItem(text = { Text(stringResource(R.string.select_all)) }, leadingIcon = { Icon(Icons.Default.SelectAll, null) },
                                            onClick = { open = false; selected = visible.map { it.id }.toSet() })
                                        DropdownMenuItem(text = { Text(stringResource(R.string.remove_finished)) },
                                            onClick = { open = false; manager.delete(all.filter { it.status == Status.DONE }.map { it.id }, withFiles = false) })
                                        HorizontalDivider()
                                        extraMenu.forEach { e -> DropdownMenuItem(text = { Text(stringResource(e.label)) }, onClick = { open = false; e.onClick() }) }
                                        HorizontalDivider()
                                        DropdownMenuItem(text = { Text(stringResource(R.string.settings)) }, leadingIcon = { Icon(Icons.Default.Settings, null) },
                                            onClick = { open = false; onSettings() })
                                    }
                                }
                            },
                            scrollBehavior = scroll,
                        )
                    }
                    PrimaryScrollableTabRow(selectedTabIndex = tab.ordinal, edgePadding = 8.dp) {
                        Tab.entries.forEach { t ->
                            val n = filtered.count { t.has(it) }
                            LeadingIconTab(selected = tab == t, onClick = { if (tab != t) feel.segment(); tab = t },
                                icon = { Icon(t.icon, null, Modifier.size(18.dp)) },
                                text = { Text(if (n > 0) "${stringResource(t.label)}  $n" else stringResource(t.label), maxLines = 1) })
                        }
                    }
                }
            },
            floatingActionButton = {
                if (selected.isEmpty()) ExtendedFloatingActionButton(
                    onClick = { feel.click(); addMenu = true }, expanded = listState.firstVisibleItemIndex == 0,
                    icon = { Icon(Icons.Default.Add, null) }, text = { Text(stringResource(R.string.add_short)) },
                )
            },
        ) { pad ->
            LazyColumn(Modifier.padding(pad).fillMaxSize(), state = listState, contentPadding = PaddingValues(top = 4.dp, bottom = 104.dp)) {
                banner?.let { b -> item(key = "banner") { Box(Modifier.padding(horizontal = 16.dp)) { b() } } }
                if (context.app.settings.killDetected && !context.app.settings.killHelpDismissed) item(key = "kill") { Box(Modifier.padding(horizontal = 16.dp)) { KillCard() } }
                if (category != null || period != 0) item(key = "filter") {
                    FilterLine(category, period) { category = null; period = 0 }
                }
                if (all.isNotEmpty() && tab == Tab.ALL && query.isBlank()) item(key = "summary") { SummaryCard(all, live, speedSamples) { tab = it } }
                if (tab == Tab.SCHEDULER) item(key = "sched") { SchedulerCard(onSettings) }
                if (visible.isEmpty()) {
                    item(key = "empty") { EmptyState(isFiltered = all.isNotEmpty(), onAdd = { addMenu = true }, onPaste = onPaste) }
                }
                items(visible, key = { it.id }) { d ->
                    DownloadListRow(
                        modifier = Modifier.animateItem(),
                        d = d, live = live[d.id], selected = d.id in selected, selectionMode = selected.isNotEmpty(),
                        onClick = {
                            if (selected.isNotEmpty()) { feel.segment(); selected = selected.toggle(d.id) } else { feel.click(); actionsFor = d.id }
                        },
                        onLongClick = {
                            haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                            selected = selected.toggle(d.id)
                        },
                        onToggle = {
                            when (d.status) {
                                Status.RUNNING, Status.QUEUED -> feel.toggle(false)
                                Status.DONE -> feel.click()
                                else -> feel.toggle(true)
                            }
                            when (d.status) {
                                Status.RUNNING, Status.QUEUED -> manager.pause(listOf(d.id))
                                Status.DONE -> if (d.kind == Kind.TORRENT) onOpenTorrent(d.id) else Files.open(context, File(d.dir, d.fileName), d.mime)
                                else -> manager.resume(listOf(d.id))
                            }
                        },
                    )
                }
            }
        }
    }

    if (addMenu) AddMenuSheet(
        onDismiss = { addMenu = false },
        onAdd = onAdd, onPaste = onPaste, onImportFile = onImportFile, onTorrentFile = onTorrentFile, onScanQr = onScanQr, onQrPicture = onQrPicture,
        onBrowser = { WebActivity.open(context) },
    )
    actionsFor?.let { id ->
        all.firstOrNull { it.id == id }?.let { d ->
            DownloadActions(d, onDismiss = { actionsFor = null }, onDelete = { confirmDelete = setOf(d.id); actionsFor = null },
                onDetails = { actionsFor = null; if (d.kind == Kind.TORRENT) onOpenTorrent(d.id) else onOpenDetails(d.id) })
        } ?: run { actionsFor = null }
    }
    confirmDelete?.let { ids ->
        DeleteDialog(count = ids.size, name = all.firstOrNull { it.id == ids.first() }?.title(), onDismiss = { confirmDelete = null }) { withFiles ->
            feel.confirm()
            manager.delete(ids, withFiles)
            selected = emptySet()
            confirmDelete = null
        }
    }
}

/** The toolbar while downloads are selected: resume, pause, share, delete and the rest in the menu. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SelectionBar(selected: Set<Long>, visible: List<Download>, all: List<Download>, onClear: () -> Unit, onSelectAll: () -> Unit, onDelete: () -> Unit) {
    val context = LocalContext.current
    val m = context.app.downloads
    val feel = rememberHaptics()
    val picked = all.filter { it.id in selected }
    TopAppBar(
        title = { Text(stringResource(R.string.n_selected, selected.size)) },
        navigationIcon = { IconButton(onClick = onClear) { Icon(Icons.Default.Close, stringResource(R.string.cancel)) } },
        actions = {
            IconButton(onClick = { feel.toggle(true); m.resume(selected) }) { Icon(Icons.Default.PlayArrow, stringResource(R.string.resume)) }
            IconButton(onClick = { feel.toggle(false); m.pause(selected) }) { Icon(Icons.Default.Pause, stringResource(R.string.pause)) }
            IconButton(onClick = onDelete) { Icon(Icons.Default.Delete, stringResource(R.string.delete)) }
            Box {
                var open by remember { mutableStateOf(false) }
                IconButton(onClick = { open = true }) { Icon(Icons.Default.MoreVert, stringResource(R.string.more)) }
                DropdownMenu(open, { open = false }) {
                    DropdownMenuItem(text = { Text(stringResource(R.string.select_all)) }, leadingIcon = { Icon(Icons.Default.SelectAll, null) },
                        onClick = { open = false; onSelectAll() })
                    DropdownMenuItem(text = { Text(stringResource(R.string.copy_links)) }, leadingIcon = { Icon(Icons.Default.ContentCopy, null) }, onClick = {
                        open = false
                        Files.copy(context, picked.joinToString(System.lineSeparator()) { it.url })
                    })
                    DropdownMenuItem(text = { Text(stringResource(R.string.share)) }, leadingIcon = { Icon(Icons.Default.Share, null) }, onClick = {
                        open = false
                        Files.share(context, picked.filter { it.status == Status.DONE }.map { File(it.dir, it.fileName) })
                    })
                    if (selected.size == 1) {
                        DropdownMenuItem(text = { Text(stringResource(R.string.move_up)) }, onClick = { open = false; m.move(selected.first(), up = true) })
                        DropdownMenuItem(text = { Text(stringResource(R.string.move_down)) }, onClick = { open = false; m.move(selected.first(), up = false) })
                    }
                    DropdownMenuItem(text = { Text(stringResource(R.string.redownload)) }, onClick = { open = false; m.restart(selected); onClear() })
                }
            }
        },
    )
}

/**
 * A download as a card: the file type's colour on its icon, progress bar and button; small icons for speed, time
 * left and size; the button morphs between pause, resume and open; a soft shine runs over the bar while it downloads.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun DownloadListRow(
    d: Download, live: Live?, selected: Boolean, selectionMode: Boolean,
    onClick: () -> Unit, onLongClick: () -> Unit, onToggle: () -> Unit, modifier: Modifier = Modifier,
) {
    val colors = MaterialTheme.colorScheme
    val cat = d.category()
    val tint = cat.tint()
    val accent = when (d.status) {
        Status.DONE -> StatusColors.done()
        Status.FAILED -> StatusColors.failed()
        else -> tint
    }
    val container by animateColorAsState(if (selected) colors.secondaryContainer else colors.surfaceContainerLow, label = "card")
    val tileColor by animateColorAsState(if (selected) colors.primary else tint.copy(alpha = 0.16f), label = "tile")
    // A finished download pops its icon once, with a small buzz.
    val haptics = LocalHapticFeedback.current
    val pop = remember { Animatable(1f) }
    var lastStatus by remember(d.id) { mutableIntStateOf(d.status) }
    LaunchedEffect(d.status) {
        if (lastStatus == Status.RUNNING && d.status == Status.DONE) {
            haptics.performHapticFeedback(HapticFeedbackType.Confirm)
            pop.animateTo(1.25f, spring(dampingRatio = 0.4f, stiffness = 700f))
            pop.animateTo(1f, spring(dampingRatio = 0.5f))
        }
        lastStatus = d.status
    }
    Row(
        modifier.padding(horizontal = 12.dp, vertical = 4.dp).fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(container)
            .combinedClickable(onClick = onClick, onLongClick = onLongClick).padding(start = 12.dp, end = 6.dp, top = 12.dp, bottom = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(46.dp).graphicsLayer { scaleX = pop.value; scaleY = pop.value }.clip(RoundedCornerShape(14.dp)).background(tileColor),
            contentAlignment = Alignment.Center) {
            Icon(if (selected) Icons.Default.Check else cat.icon(), null, Modifier.size(24.dp), tint = if (selected) colors.onPrimary else tint)
        }
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Text(d.title(), style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Medium,
                maxLines = if (LocalContext.current.app.settings.fullNames) 6 else 2, overflow = TextOverflow.Ellipsis)
            Spacer(Modifier.height(5.dp))
            MetaLine(d, live, accent)
            if (d.status != Status.DONE && d.status != Status.FAILED) {
                Spacer(Modifier.height(8.dp))
                ProgressLine(d.progress, d.status == Status.RUNNING, tint)
            }
        }
        if (!selectionMode) {
            Spacer(Modifier.width(4.dp))
            FilledTonalIconButton(onClick = onToggle, colors = IconButtonDefaults.filledTonalIconButtonColors(
                containerColor = accent.copy(alpha = 0.16f), contentColor = accent)) {
                AnimatedContent(targetState = toggleIcon(d.status), label = "toggle",
                    transitionSpec = { (scaleIn(initialScale = 0.5f) + fadeIn()) togetherWith (scaleOut(targetScale = 0.5f) + fadeOut()) }) { icon ->
                    Icon(icon, stringResource(R.string.toggle_download))
                }
            }
        } else Spacer(Modifier.width(10.dp))
    }
}

/** Status, size, speed and time left, each with its own small icon. */
@Composable
private fun MetaLine(d: Download, live: Live?, accent: Color) {
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    val size = "${Format.size(d.received)} / ${Format.size(d.total)}"
    Row(verticalAlignment = Alignment.CenterVertically) {
        @Composable
        fun Bit(icon: androidx.compose.ui.graphics.vector.ImageVector, text: String, tint: Color = muted, strong: Boolean = false, weight: Boolean = false) {
            Icon(icon, null, Modifier.size(14.dp), tint = tint)
            Spacer(Modifier.width(4.dp))
            Text(text, style = MaterialTheme.typography.labelMedium, color = if (strong) tint else muted, maxLines = 1, overflow = TextOverflow.Ellipsis,
                fontWeight = if (strong) FontWeight.SemiBold else null, modifier = if (weight) Modifier.weight(1f, fill = false) else Modifier)
            Spacer(Modifier.width(10.dp))
        }
        when (d.status) {
            Status.RUNNING -> {
                val speed = live?.speed ?: 0
                // A torrent reading its files back (after "Check files again" or a restart) says so, not "0 B/s".
                val checking = if (d.kind == com.amitdevstudio.dlora.data.db.Kind.TORRENT && speed == 0L)
                    androidx.compose.ui.platform.LocalContext.current.app.torrents.checking(d) else null
                if (checking != null) Bit(Icons.Default.Speed, stringResource(R.string.torrent_checking, (checking * 100).toInt()), accent, strong = true)
                else {
                    Bit(Icons.Default.Speed, Format.speed(speed), accent, strong = true)
                    Bit(Icons.Default.Timer, Format.eta(d.received, d.total, speed))
                }
                Bit(Icons.Default.DataUsage, size, weight = true)
            }
            Status.PAUSED -> { Bit(Icons.Default.Pause, stringResource(R.string.st_paused), StatusColors.waiting(), strong = true); Bit(Icons.Default.DataUsage, size, weight = true) }
            Status.QUEUED, Status.WAITING -> {
                val queue = androidx.compose.ui.platform.LocalContext.current.app.downloads.queues.get(d.queue)
                if (queue != null) Bit(Icons.Default.ViewList, queue.name, queueColor(queue.id), strong = true)
                else Bit(Icons.Default.Schedule, stringResource(if (d.scheduled) R.string.st_scheduled else if (d.status == Status.QUEUED) R.string.st_queued else R.string.st_waiting),
                    StatusColors.waiting(), strong = true)
                Bit(Icons.Default.DataUsage, size, weight = true)
            }
            Status.DONE -> {
                Bit(Icons.Default.CheckCircle, Format.size(d.total), accent, strong = true)
                d.finishedAt?.let { Bit(Icons.Default.Event, Format.date(it), weight = true) }
            }
            else -> Bit(Icons.Default.ErrorOutline, d.error ?: stringResource(R.string.st_failed), accent, strong = true, weight = true)
        }
    }
}

/** A rounded bar in the file's colour that glides to new values; a light sweeps over it while downloading. */
@Composable
private fun ProgressLine(progress: Float?, running: Boolean, tint: Color) {
    val track = tint.copy(alpha = 0.15f)
    Row(verticalAlignment = Alignment.CenterVertically) {
        if (progress == null) {
            LinearProgressIndicator(Modifier.weight(1f).height(6.dp).clip(RoundedCornerShape(3.dp)), color = tint, trackColor = track)
            return@Row
        }
        val p by animateFloatAsState(progress.coerceIn(0f, 1f), tween(600), label = "progress")
        val shine = if (running) rememberInfiniteTransition(label = "shine").animateFloat(
            -0.4f, 1.4f, infiniteRepeatable(tween(1600, easing = LinearEasing)), label = "x") else null
        Box(Modifier.weight(1f).height(6.dp).clip(RoundedCornerShape(3.dp)).background(track)) {
            Box(Modifier.fillMaxWidth(p).fillMaxHeight().clip(RoundedCornerShape(3.dp))
                .background(Brush.horizontalGradient(listOf(tint.copy(alpha = 0.65f), tint)))
                .drawWithContent {
                    drawContent()
                    shine?.let { x ->
                        val cx = size.width * x.value
                        drawRect(Brush.horizontalGradient(listOf(Color.Transparent, Color.White.copy(alpha = 0.45f), Color.Transparent),
                            startX = cx - size.width * 0.25f, endX = cx + size.width * 0.25f))
                    }
                })
        }
        Spacer(Modifier.width(10.dp))
        Text("${(progress * 100).toInt()}%", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold,
            color = if (running) tint else MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

/**
 * The colourful card on top of the list: total speed with a live graph, how many are downloading, and the
 * counts per tab (tap one to jump there).
 */
@Composable
private fun SummaryCard(all: List<Download>, live: Map<Long, Live>, samples: List<Long>, onTab: (Tab) -> Unit) {
    val colors = MaterialTheme.colorScheme
    val feel = rememberHaptics()
    val running = all.filter { it.status == Status.RUNNING }
    val speed = running.sumOf { live[it.id]?.speed ?: 0 }
    val active = all.filter { Tab.DOWNLOADING.has(it) }
    val total = active.sumOf { it.total ?: 0 }
    val got = active.sumOf { it.received }
    Column(
        Modifier.padding(horizontal = 12.dp, vertical = 8.dp).fillMaxWidth().clip(RoundedCornerShape(26.dp))
            .background(Brush.linearGradient(listOf(colors.primaryContainer, colors.tertiaryContainer)))
            .padding(18.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(if (running.isEmpty()) stringResource(R.string.summary_idle) else Format.speed(speed), style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.Bold, color = colors.onPrimaryContainer)
                Text(pluralStringResource(R.plurals.summary_active, active.size, active.size, Format.size(got), Format.size(total)),
                    style = MaterialTheme.typography.bodyMedium, color = colors.onPrimaryContainer.copy(alpha = 0.8f))
            }
            if (samples.any { it > 0 }) com.amitdevstudio.dlora.ui.details.Sparkline(samples, Modifier.width(96.dp).height(40.dp))
            else Icon(Icons.Default.Download, null, Modifier.size(36.dp), tint = colors.onPrimaryContainer.copy(alpha = 0.7f))
        }
        if (total > 0) {
            Spacer(Modifier.height(12.dp))
            val p by animateFloatAsState((got.toFloat() / total).coerceIn(0f, 1f), tween(600), label = "total")
            LinearProgressIndicator(progress = { p }, modifier = Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(3.dp)),
                color = colors.primary, trackColor = colors.onPrimaryContainer.copy(alpha = 0.12f), drawStopIndicator = {})
        }
        Spacer(Modifier.height(12.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf(Triple(Tab.DOWNLOADING, Icons.Default.Download, active.size), Triple(Tab.FINISHED, Icons.Default.DoneAll, all.count { it.status == Status.DONE }),
                Triple(Tab.ERROR, Icons.Default.ErrorOutline, all.count { it.status == Status.FAILED })).forEach { (t, icon, n) ->
                Row(Modifier.clip(RoundedCornerShape(50)).background(colors.surface.copy(alpha = 0.55f)).clickable { feel.segment(); onTab(t) }
                    .padding(horizontal = 12.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(icon, null, Modifier.size(16.dp), tint = colors.primary)
                    Spacer(Modifier.width(6.dp))
                    Text("$n ${stringResource(t.label)}", style = MaterialTheme.typography.labelMedium, color = colors.onSurface)
                }
            }
        }
    }
}

@Composable
private fun FilterLine(category: Category?, period: Int, onClear: () -> Unit) {
    val parts = listOfNotNull(
        category?.let { stringResource(it.label) },
        when (period) { 1 -> stringResource(R.string.time_today); 7 -> stringResource(R.string.time_week); 30 -> stringResource(R.string.time_month); else -> null },
    )
    Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = 8.dp, top = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(stringResource(R.string.showing_only, parts.joinToString(" · ")), style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.primary, modifier = Modifier.weight(1f))
        androidx.compose.material3.TextButton(onClick = onClear) { Text(stringResource(R.string.show_all)) }
    }
}

@Composable
private fun SchedulerCard(onSettings: () -> Unit) {
    val s = LocalContext.current.app.settings
    val start = s.scheduleStart
    val stop = s.scheduleStop
    fun hm(m: Int) = "%02d:%02d".format(m / 60, m % 60)
    Column(Modifier.fillMaxWidth().padding(16.dp).clip(RoundedCornerShape(16.dp)).background(MaterialTheme.colorScheme.surfaceContainer).padding(16.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Default.Schedule, null, tint = MaterialTheme.colorScheme.primary)
            Spacer(Modifier.width(12.dp))
            Text(if (start >= 0) stringResource(R.string.scheduler_window, hm(start), if (stop >= 0) hm(stop) else "—") else stringResource(R.string.scheduler_off),
                style = MaterialTheme.typography.titleSmall)
        }
        Text(stringResource(R.string.scheduler_help), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(top = 6.dp))
        OutlinedButton(onClick = onSettings, modifier = Modifier.padding(top = 8.dp)) { Text(stringResource(R.string.scheduler_settings)) }
    }
}

/** The side drawer: file types, time filter and the download settings people change most. */
@Composable
private fun DloraDrawer(
    all: List<Download>, category: Category?, period: Int,
    onCategory: (Category?) -> Unit, onPeriod: (Int) -> Unit, onBrowser: () -> Unit, onSettings: () -> Unit, onHelp: () -> Unit,
) {
    val context = LocalContext.current
    val s = context.app.settings
    val version by s.changes.collectAsStateWithLifecycle()
    val pickFolder = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
        val path = uri?.let { com.amitdevstudio.dlora.ui.settings.treeToPath(it) } ?: return@rememberLauncherForActivityResult
        if (File(path).canWrite() || File(path).mkdirs()) s.set(K.FOLDER, path) else Files.toast(context, R.string.folder_not_writable)
    }
    ModalDrawerSheet {
        Column(Modifier.verticalScroll(rememberScrollState()).padding(bottom = 16.dp)) {
            val stat = remember(version) { runCatching { android.os.StatFs(File(s.folder).let { f -> generateSequence(f) { it.parentFile }.firstOrNull { it.exists() } ?: f }.path) }.getOrNull() }
            Column(Modifier.padding(12.dp).fillMaxWidth().clip(RoundedCornerShape(24.dp))
                .background(Brush.linearGradient(listOf(MaterialTheme.colorScheme.primaryContainer, MaterialTheme.colorScheme.tertiaryContainer)))
                .padding(start = 18.dp, end = 18.dp, top = 20.dp, bottom = 16.dp)) {
                Text(stringResource(R.string.app_name), style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.SemiBold)
                stat?.let { st ->
                    Text(stringResource(R.string.storage_free, Format.size(st.availableBytes), Format.size(st.totalBytes)), style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 4.dp, bottom = 6.dp))
                    LinearProgressIndicator(progress = { 1f - st.availableBytes.toFloat() / st.totalBytes.coerceAtLeast(1) },
                        modifier = Modifier.fillMaxWidth().height(4.dp).clip(RoundedCornerShape(2.dp)), drawStopIndicator = {})
                }
            }
            Header(R.string.drawer_types)
            DrawerRow(stringResource(R.string.cat_everything), Icons.Default.AllInclusive, all.size, category == null) { onCategory(null) }
            Category.entries.forEach { c ->
                DrawerRow(stringResource(c.label), c.icon(), all.count { it.category() == c }, category == c, tint = c.tint()) { onCategory(c) }
            }
            Header(R.string.drawer_added)
            listOf(0 to R.string.time_any, 1 to R.string.time_today, 7 to R.string.time_week, 30 to R.string.time_month).forEach { (days, label) ->
                DrawerRow(stringResource(label), Icons.Default.CalendarToday, null, period == days) { onPeriod(days) }
            }
            Header(R.string.drawer_download)
            androidx.compose.runtime.key(version) {
                DrawerRow(stringResource(R.string.s_folder), Icons.Default.Folder, null, false, summary = s.folder) { pickFolder.launch(null) }
                Stepper(stringResource(R.string.s_simultaneous), Icons.Default.Layers, s.maxConcurrent, 1..30) { s.set(K.MAX_CONCURRENT, it) }
                Stepper(stringResource(R.string.s_parts), Icons.Default.CallSplit, s.parts, 1..32) { s.set(K.PARTS, it) }
                SpeedRow()
            }
            HorizontalDivider(Modifier.padding(vertical = 8.dp, horizontal = 28.dp))
            DrawerRow(stringResource(R.string.browser_title), Icons.Default.Public, null, false, onClick = onBrowser)
            DrawerRow(stringResource(R.string.settings), Icons.Default.Settings, null, false, onClick = onSettings)
            DrawerRow(stringResource(R.string.help), Icons.AutoMirrored.Filled.HelpOutline, null, false, onClick = onHelp)
        }
    }
}

@Composable
private fun Header(label: Int) = Text(stringResource(label), style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary,
    modifier = Modifier.padding(start = 28.dp, top = 16.dp, bottom = 4.dp))

@Composable
private fun DrawerRow(label: String, icon: androidx.compose.ui.graphics.vector.ImageVector, count: Int?, selected: Boolean, summary: String? = null,
    tint: Color? = null, onClick: () -> Unit) {
    val feel = rememberHaptics()
    NavigationDrawerItem(
        label = {
            Column {
                Text(label, maxLines = 1, overflow = TextOverflow.Ellipsis)
                summary?.let { Text(it, style = MaterialTheme.typography.bodySmall, maxLines = 1, overflow = TextOverflow.Ellipsis, color = MaterialTheme.colorScheme.onSurfaceVariant) }
            }
        },
        icon = { Icon(icon, null, tint = tint ?: LocalContentColor.current) },
        badge = { count?.takeIf { it > 0 }?.let { Text("$it", style = MaterialTheme.typography.labelMedium) } },
        selected = selected,
        onClick = { feel.segment(); onClick() },
        modifier = Modifier.padding(NavigationDrawerItemDefaults.ItemPadding),
    )
}

@Composable
private fun Stepper(label: String, icon: androidx.compose.ui.graphics.vector.ImageVector, value: Int, range: IntRange, onChange: (Int) -> Unit) {
    val feel = rememberHaptics()
    Row(Modifier.fillMaxWidth().padding(start = 28.dp, end = 16.dp, top = 2.dp, bottom = 2.dp), verticalAlignment = Alignment.CenterVertically) {
        Icon(icon, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(label, style = MaterialTheme.typography.labelLarge, modifier = Modifier.weight(1f).padding(start = 12.dp), maxLines = 2)
        IconButton(onClick = { feel.tick(); onChange((value - 1).coerceIn(range)) }, enabled = value > range.first) { Icon(Icons.Default.Remove, null) }
        Text("$value", style = MaterialTheme.typography.titleMedium, modifier = Modifier.width(28.dp), textAlign = androidx.compose.ui.text.style.TextAlign.Center)
        IconButton(onClick = { feel.tick(); onChange((value + 1).coerceIn(range)) }, enabled = value < range.last) { Icon(Icons.Default.Add, null) }
    }
}

@Composable
private fun SpeedRow() {
    val s = LocalContext.current.app.settings
    val feel = rememberHaptics()
    var open by remember { mutableStateOf(false) }
    val limits = listOf(0L, 128L, 256L, 512L, 1024L, 2048L, 5120L, 10240L).map { it * 1024 }
    Box {
        DrawerRow(stringResource(R.string.s_speed_limit), Icons.Default.Speed, null, false,
            summary = if (s.speedLimit <= 0) stringResource(R.string.no_limit) else Format.speed(s.speedLimit)) { open = true }
        DropdownMenu(open, { open = false }) {
            limits.forEach { l ->
                DropdownMenuItem(text = { Text(if (l == 0L) stringResource(R.string.no_limit) else Format.speed(l)) },
                    trailingIcon = { if (l == s.speedLimit) Icon(Icons.Default.Check, null) },
                    onClick = { feel.segment(); open = false; s.set(K.SPEED_LIMIT, l) })
            }
        }
    }
}

internal fun Set<Long>.toggle(id: Long) = if (id in this) this - id else this + id
