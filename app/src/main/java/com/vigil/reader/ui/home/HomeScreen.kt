package com.vigil.reader.ui.home

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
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
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DoneAll
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.FileDownload
import androidx.compose.material.icons.filled.Inbox
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.StarBorder
import androidx.compose.material.icons.outlined.MarkEmailRead
import androidx.compose.material.icons.outlined.MarkEmailUnread
import androidx.compose.material.icons.outlined.RssFeed
import androidx.compose.material3.Button
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.DateRangePicker
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.InputChip
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalDrawerSheet
import androidx.compose.material3.ModalNavigationDrawer
import androidx.compose.material3.NavigationDrawerItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.SwipeToDismissBox
import androidx.compose.material3.SwipeToDismissBoxValue
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.DrawerValue
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.rememberDateRangePickerState
import androidx.compose.material3.rememberDrawerState
import androidx.compose.material3.rememberSwipeToDismissBoxState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavController
import androidx.paging.LoadState
import androidx.paging.compose.LazyPagingItems
import androidx.paging.compose.collectAsLazyPagingItems
import androidx.paging.compose.itemContentType
import androidx.paging.compose.itemKey
import coil.compose.AsyncImage
import com.vigil.reader.data.ArticleRow
import com.vigil.reader.data.Feed
import com.vigil.reader.data.FeedWithUnread
import com.vigil.reader.data.Folder
import com.vigil.reader.data.Mode
import com.vigil.reader.data.Settings
import com.vigil.reader.ui.Badge
import com.vigil.reader.ui.Dot
import com.vigil.reader.ui.Fmt
import com.vigil.reader.ui.SourceAvatar
import com.vigil.reader.ui.openUrl
import com.vigil.reader.ui.theme.LocalSignal
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZoneOffset

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(nav: NavController, vm: HomeViewModel = viewModel()) {
    val filter by vm.filter.collectAsStateWithLifecycle()
    val settings by vm.settings.collectAsStateWithLifecycle()
    val s = settings ?: return
    val feeds by vm.feeds.collectAsStateWithLifecycle()
    val folders by vm.folders.collectAsStateWithLifecycle()
    val unread by vm.totalUnread.collectAsStateWithLifecycle()
    val sync by vm.sync.collectAsStateWithLifecycle()
    val items = vm.items.collectAsLazyPagingItems()
    val drawer = rememberDrawerState(DrawerValue.Closed)
    val scope = rememberCoroutineScope()
    val snackbar = remember { SnackbarHostState() }
    val context = LocalContext.current
    var searching by rememberSaveable { mutableStateOf(filter.query.isNotEmpty()) }
    var query by rememberSaveable { mutableStateOf(filter.query) }
    var showRange by remember { mutableStateOf(false) }
    var editFeed by remember { mutableStateOf<Feed?>(null) }
    var editFolder by remember { mutableStateOf<Folder?>(null) }
    val listState = rememberLazyListState()

    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {}
    LaunchedEffect(Unit) {
        if (Build.VERSION.SDK_INT >= 33 && s.notifications &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) permission.launch(Manifest.permission.POST_NOTIFICATIONS)
    }

    LaunchedEffect(query) { delay(250); if (query != filter.query) vm.setQuery(query) }
    LaunchedEffect(filter.feedId, filter.folderId, filter.mode, filter.from, filter.query) { listState.scrollToItem(0) }

    BackHandler(enabled = drawer.isOpen) { scope.launch { drawer.close() } }
    BackHandler(enabled = !drawer.isOpen && (searching || filter.feedId != null || filter.folderId != null || filter.from != null)) {
        when {
            searching -> { searching = false; query = "" ; vm.setQuery("") }
            filter.from != null -> vm.setRange(null, null)
            else -> vm.showAll()
        }
    }

    if (s.markReadOnScroll) {
        var marked by remember(filter) { mutableStateOf(0) }
        LaunchedEffect(listState, items, filter) {
            snapshotFlow { listState.firstVisibleItemIndex }.collect { first ->
                if (first <= marked) return@collect
                val ids = (marked until minOf(first, items.itemCount)).mapNotNull { i ->
                    (items.peek(i) as? ListItem.Row)?.row?.takeIf { !it.isRead }?.id
                }
                marked = first
                if (ids.isNotEmpty()) vm.markRead(ids)
            }
        }
    }

    val title = when {
        filter.feedId != null -> feeds.firstOrNull { it.feed.id == filter.feedId }?.feed?.title ?: ""
        filter.folderId != null -> folders.firstOrNull { it.id == filter.folderId }?.name ?: ""
        else -> "Vigil"
    }

    ModalNavigationDrawer(
        drawerState = drawer,
        drawerContent = {
            ModalDrawerSheet(Modifier.width(320.dp)) {
                FeedDrawer(
                    feeds = feeds, folders = folders, totalUnread = unread,
                    selectedFeed = filter.feedId, selectedFolder = filter.folderId,
                    onAll = { vm.showAll(); scope.launch { drawer.close() } },
                    onFeed = { vm.showFeed(it); scope.launch { drawer.close() } },
                    onFolder = { vm.showFolder(it); scope.launch { drawer.close() } },
                    onFeedLong = { editFeed = it },
                    onFolderLong = { editFolder = it },
                    onNav = { route -> scope.launch { drawer.close() }; nav.navigate(route) },
                )
            }
        },
    ) {
        Scaffold(
            snackbarHost = { SnackbarHost(snackbar) },
            topBar = {
                if (searching) {
                    val focus = remember { FocusRequester() }
                    LaunchedEffect(Unit) { focus.requestFocus() }
                    TopAppBar(
                        navigationIcon = {
                            IconButton(onClick = { searching = false; query = ""; vm.setQuery("") }) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Close search") }
                        },
                        title = {
                            TextField(
                                value = query, onValueChange = { query = it },
                                placeholder = { Text("Search") }, singleLine = true,
                                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                                colors = TextFieldDefaults.colors(
                                    focusedContainerColor = Color.Transparent, unfocusedContainerColor = Color.Transparent,
                                    focusedIndicatorColor = Color.Transparent, unfocusedIndicatorColor = Color.Transparent,
                                ),
                                modifier = Modifier.fillMaxWidth().focusRequester(focus),
                            )
                        },
                        actions = {
                            if (query.isNotEmpty()) IconButton(onClick = { query = "" }) { Icon(Icons.Default.Close, "Clear") }
                        },
                    )
                } else {
                    TopAppBar(
                        navigationIcon = { IconButton(onClick = { scope.launch { drawer.open() } }) { Icon(Icons.Default.Menu, "Sources") } },
                        title = { Text(title, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                        actions = {
                            IconButton(onClick = { searching = true }) { Icon(Icons.Default.Search, "Search") }
                            IconButton(onClick = { showRange = true }) { Icon(Icons.Default.CalendarMonth, "Date range") }
                            IconButton(onClick = {
                                scope.launch {
                                    val ids = vm.markAllRead()
                                    if (ids.isNotEmpty()) {
                                        val r = snackbar.showSnackbar("${ids.size} marked read", "Undo", withDismissAction = false)
                                        if (r == SnackbarResult.ActionPerformed) vm.markUnread(ids)
                                    }
                                }
                            }) { Icon(Icons.Default.DoneAll, "Mark all read") }
                        },
                    )
                }
            },
        ) { pad ->
            Column(Modifier.padding(pad).fillMaxSize()) {
                FilterRow(
                    mode = filter.mode, from = filter.from, to = filter.to,
                    onMode = vm::setMode, onClearRange = { vm.setRange(null, null) }, onRange = { showRange = true },
                )
                Box(Modifier.fillMaxWidth().height(2.dp)) {
                    if (sync.running) {
                        if (sync.total > 0) LinearProgressIndicator(progress = { sync.done / sync.total.toFloat() }, Modifier.fillMaxWidth())
                        else LinearProgressIndicator(Modifier.fillMaxWidth())
                    }
                }
                PullToRefreshBox(isRefreshing = false, onRefresh = { vm.refresh() }, modifier = Modifier.fillMaxSize()) {
                    ArticleList(
                        items = items, state = listState, settings = s, hasFeeds = feeds.isNotEmpty(),
                        onOpen = { r ->
                            if (r.openInBrowser && r.url != null) { vm.markRead(listOf(r.id)); openUrl(context, r.url) }
                            else nav.navigate("reader/${r.id}")
                        },
                        onToggleRead = vm::toggleRead, onToggleStar = vm::toggleStar,
                        onAdd = { nav.navigate("add") },
                    )
                }
            }
        }
    }

    if (showRange) RangeDialog(filter.from, filter.to, onDismiss = { showRange = false }) { a, b -> vm.setRange(a, b); showRange = false }
    editFeed?.let { f ->
        FeedSheet(
            feed = f, folders = folders, base = s.baseIntervalMin, adaptive = s.adaptive,
            onDismiss = { editFeed = null },
            onSave = { feed, folder -> vm.saveFeed(feed, folder); editFeed = null },
            onDelete = { vm.deleteFeed(f); editFeed = null },
            onMarkRead = { vm.markFeedRead(f.id); editFeed = null },
            onRefresh = { vm.refreshFeed(f.id); editFeed = null },
        )
    }
    editFolder?.let { f ->
        FolderDialog(f, onDismiss = { editFolder = null }, onRename = { vm.renameFolder(f.id, it); editFolder = null }, onDelete = { vm.deleteFolder(f.id); editFolder = null })
    }
}

@Composable
private fun FilterRow(mode: Mode, from: Long?, to: Long?, onMode: (Mode) -> Unit, onClearRange: () -> Unit, onRange: () -> Unit) {
    val labels = listOf(Mode.ALL to "All", Mode.UNREAD to "Unread", Mode.STARRED to "Starred", Mode.WATCH to "Watchlist", Mode.CVE to "CVE")
    LazyRow(contentPadding = PaddingValues(horizontal = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        if (from != null) item {
            InputChip(
                selected = true, onClick = onRange,
                label = { Text(Fmt.short(from) + if (to != null && to - from > 86_400_000L) " – " + Fmt.short(to - 1) else "") },
                trailingIcon = { Icon(Icons.Default.Close, "Clear dates", Modifier.size(18.dp).clip(RoundedCornerShape(50)).clickable(onClick = onClearRange)) },
            )
        }
        items(labels) { (m, l) ->
            FilterChip(selected = mode == m, onClick = { onMode(m) }, label = { Text(l) }, colors = FilterChipDefaults.filterChipColors())
        }
    }
}

@Composable
private fun ArticleList(
    items: LazyPagingItems<ListItem>,
    state: androidx.compose.foundation.lazy.LazyListState,
    settings: Settings,
    hasFeeds: Boolean,
    onOpen: (ArticleRow) -> Unit,
    onToggleRead: (ArticleRow) -> Unit,
    onToggleStar: (ArticleRow) -> Unit,
    onAdd: () -> Unit,
) {
    val empty = items.loadState.refresh is LoadState.NotLoading && items.itemCount == 0
    if (empty) {
        Column(Modifier.fillMaxSize().padding(32.dp), verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally) {
            Icon(if (hasFeeds) Icons.Default.Inbox else Icons.Outlined.RssFeed, null, Modifier.size(48.dp), tint = MaterialTheme.colorScheme.outline)
            Spacer(Modifier.height(12.dp))
            Text(if (hasFeeds) "Nothing here" else "No sources yet", color = MaterialTheme.colorScheme.onSurfaceVariant)
            if (!hasFeeds) { Spacer(Modifier.height(16.dp)); Button(onClick = onAdd) { Text("Add source") } }
        }
        // Keep the list composed so pull-to-refresh still works on an empty screen.
        LazyColumn(Modifier.fillMaxSize()) {}
        return
    }
    val stickyLabel by remember(items) {
        derivedStateOf {
            if (state.firstVisibleItemIndex == 0 && state.firstVisibleItemScrollOffset == 0) null
            else {
                var i = minOf(state.firstVisibleItemIndex, items.itemCount - 1)
                var label: String? = null
                while (i >= 0) { val it = items.peek(i); if (it is ListItem.Header) { label = it.label; break }; i-- }
                label
            }
        }
    }
    Box(Modifier.fillMaxSize()) {
        LazyColumn(state = state, modifier = Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 24.dp)) {
            items(
                count = items.itemCount,
                key = items.itemKey { if (it is ListItem.Header) "h${it.day}" else "a${(it as ListItem.Row).row.id}" },
                contentType = items.itemContentType { if (it is ListItem.Header) 0 else 1 },
            ) { i ->
                when (val it = items[i]) {
                    is ListItem.Header -> DayHeader(it.label)
                    is ListItem.Row -> SwipeRow(it.row, settings, onOpen, onToggleRead, onToggleStar)
                    null -> Spacer(Modifier.height(72.dp))
                }
            }
        }
        AnimatedVisibility(stickyLabel != null, enter = fadeIn(), exit = fadeOut(), modifier = Modifier.align(Alignment.TopCenter).padding(top = 8.dp)) {
            Box(
                Modifier.clip(RoundedCornerShape(50)).background(MaterialTheme.colorScheme.secondaryContainer).padding(horizontal = 14.dp, vertical = 6.dp),
            ) { Text(stickyLabel ?: "", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSecondaryContainer) }
        }
    }
}

@Composable
private fun DayHeader(label: String) {
    Text(
        label, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 20.dp, bottom = 6.dp),
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SwipeRow(r: ArticleRow, s: Settings, onOpen: (ArticleRow) -> Unit, onToggleRead: (ArticleRow) -> Unit, onToggleStar: (ArticleRow) -> Unit) {
    var last by remember { mutableLongStateOf(0L) }
    val state = rememberSwipeToDismissBoxState(
        confirmValueChange = { v ->
            val now = System.currentTimeMillis()
            if (now - last > 600) {
                when (v) {
                    SwipeToDismissBoxValue.StartToEnd -> { last = now; onToggleRead(r) }
                    SwipeToDismissBoxValue.EndToStart -> { last = now; onToggleStar(r) }
                    else -> {}
                }
            }
            false
        },
        positionalThreshold = { it * 0.3f },
    )
    SwipeToDismissBox(
        state = state,
        backgroundContent = {
            val dir = state.dismissDirection
            val start = dir == SwipeToDismissBoxValue.StartToEnd
            Box(
                Modifier.fillMaxSize().background(MaterialTheme.colorScheme.surfaceContainerHigh).padding(horizontal = 24.dp),
                contentAlignment = if (start) Alignment.CenterStart else Alignment.CenterEnd,
            ) {
                if (dir != SwipeToDismissBoxValue.Settled) Icon(
                    when {
                        start && r.isRead -> Icons.Outlined.MarkEmailUnread
                        start -> Icons.Outlined.MarkEmailRead
                        r.isStarred -> Icons.Default.StarBorder
                        else -> Icons.Default.Star
                    },
                    null, tint = MaterialTheme.colorScheme.primary,
                )
            }
        },
    ) { ArticleRowItem(r, s, onOpen) }
}

@Composable
private fun ArticleRowItem(r: ArticleRow, s: Settings, onOpen: (ArticleRow) -> Unit) {
    val sig = LocalSignal.current
    val faded = if (r.isRead) 0.55f else 1f
    Row(
        Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.background)
            .combinedClickableCompat { onOpen(r) }
            .padding(horizontal = 16.dp, vertical = if (s.compact) 8.dp else 12.dp),
    ) {
        Column(Modifier.weight(1f).alpha(faded)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                SourceAvatar(r.feedTitle, 16.dp)
                Text(
                    r.feedTitle, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false),
                )
                Text("· " + Fmt.time(r.publishedAt), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                if (r.isStarred) Icon(Icons.Default.Star, "Starred", Modifier.size(14.dp), tint = MaterialTheme.colorScheme.tertiary)
            }
            Spacer(Modifier.height(4.dp))
            Text(
                r.title, style = if (s.compact) MaterialTheme.typography.bodyLarge else MaterialTheme.typography.titleMedium,
                fontWeight = if (r.isRead) FontWeight.Normal else FontWeight.SemiBold,
                maxLines = 3, overflow = TextOverflow.Ellipsis,
            )
            if (!s.compact && r.summary.isNotBlank()) {
                Spacer(Modifier.height(2.dp))
                Text(r.summary, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 2, overflow = TextOverflow.Ellipsis)
            }
            val cves = r.cves?.split(',')
            if (r.isKev || r.watchHit || cves != null || r.dupCount > 0) {
                Spacer(Modifier.height(6.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                    if (r.isKev) Badge("KEV", sig.kev, sig.onKev)
                    if (r.watchHit) Badge("WATCH", sig.watch, sig.onWatch)
                    if (cves != null) Badge(if (cves.size == 1) cves[0] else "${cves[0]} +${cves.size - 1}", MaterialTheme.colorScheme.secondaryContainer, MaterialTheme.colorScheme.onSecondaryContainer)
                    if (r.dupCount > 0) Text("+${r.dupCount} sources", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
        if (s.listImages && r.imageUrl != null && !s.compact) {
            Spacer(Modifier.width(12.dp))
            AsyncImage(
                model = r.imageUrl, contentDescription = null, contentScale = ContentScale.Crop,
                modifier = Modifier.padding(top = 20.dp).size(72.dp).clip(RoundedCornerShape(10.dp)).background(MaterialTheme.colorScheme.surfaceContainer).alpha(faded),
            )
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
private fun Modifier.combinedClickableCompat(onClick: () -> Unit): Modifier = this.combinedClickable(onClick = onClick)

@Composable
private fun FeedDrawer(
    feeds: List<FeedWithUnread>,
    folders: List<Folder>,
    totalUnread: Int,
    selectedFeed: Long?,
    selectedFolder: Long?,
    onAll: () -> Unit,
    onFeed: (Long) -> Unit,
    onFolder: (Long) -> Unit,
    onFeedLong: (Feed) -> Unit,
    onFolderLong: (Folder) -> Unit,
    onNav: (String) -> Unit,
) {
    val expanded = remember { mutableStateMapOf<Long, Boolean>() }
    val byFolder = remember(feeds) { feeds.groupBy { it.feed.folderId } }
    LazyColumn(contentPadding = PaddingValues(vertical = 12.dp)) {
        item {
            Text("Vigil", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold, modifier = Modifier.padding(start = 28.dp, top = 8.dp, bottom = 16.dp))
        }
        item {
            NavigationDrawerItem(
                label = { Text("All articles") }, icon = { Icon(Icons.Default.Inbox, null) },
                badge = { if (totalUnread > 0) Text(totalUnread.toString()) },
                selected = selectedFeed == null && selectedFolder == null, onClick = onAll,
                modifier = Modifier.padding(horizontal = 12.dp),
            )
        }
        for (folder in folders) {
            val list = byFolder[folder.id].orEmpty()
            val open = expanded[folder.id] == true
            item(key = "folder${folder.id}") {
                DrawerRow(
                    selected = selectedFolder == folder.id,
                    onClick = { onFolder(folder.id) }, onLong = { onFolderLong(folder) },
                    leading = {
                        IconButton(onClick = { expanded[folder.id] = !open }, modifier = Modifier.size(32.dp)) {
                            Icon(if (open) Icons.Default.ExpandLess else Icons.Default.ExpandMore, if (open) "Collapse" else "Expand")
                        }
                    },
                    title = folder.name, count = list.sumOf { it.unread }, bold = true,
                )
            }
            if (open) items(list, key = { "feed${it.feed.id}" }) { f ->
                FeedDrawerRow(f, selectedFeed == f.feed.id, indent = true, onFeed, onFeedLong)
            }
        }
        items(byFolder[null].orEmpty(), key = { "feed${it.feed.id}" }) { f -> FeedDrawerRow(f, selectedFeed == f.feed.id, indent = false, onFeed, onFeedLong) }
        item {
            HorizontalDivider(Modifier.padding(vertical = 12.dp, horizontal = 28.dp))
            listOf(
                Triple("Add source", Icons.Default.Add, "add"),
                Triple("Watchlist", Icons.Default.Notifications, "watch"),
                Triple("Export", Icons.Default.FileDownload, "export"),
                Triple("Settings", Icons.Default.Settings, "settings"),
            ).forEach { (l, i, r) ->
                NavigationDrawerItem(label = { Text(l) }, icon = { Icon(i, null) }, selected = false, onClick = { onNav(r) }, modifier = Modifier.padding(horizontal = 12.dp))
            }
        }
    }
}

@Composable
private fun FeedDrawerRow(f: FeedWithUnread, selected: Boolean, indent: Boolean, onFeed: (Long) -> Unit, onLong: (Feed) -> Unit) {
    DrawerRow(
        selected = selected, onClick = { onFeed(f.feed.id) }, onLong = { onLong(f.feed) },
        leading = {
            Box(Modifier.size(32.dp), contentAlignment = Alignment.Center) { SourceAvatar(f.feed.title, 20.dp) }
        },
        title = f.feed.title, count = f.unread, indent = indent, error = f.feed.errorCount >= 3,
    )
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun DrawerRow(
    selected: Boolean, onClick: () -> Unit, onLong: () -> Unit, leading: @Composable () -> Unit,
    title: String, count: Int, indent: Boolean = false, bold: Boolean = false, error: Boolean = false,
) {
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 12.dp).height(48.dp).clip(RoundedCornerShape(50))
            .background(if (selected) MaterialTheme.colorScheme.secondaryContainer else Color.Transparent)
            .combinedClickable(onClick = onClick, onLongClick = onLong)
            .padding(start = if (indent) 28.dp else 8.dp, end = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        leading()
        Spacer(Modifier.width(8.dp))
        Text(title, Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis, fontWeight = if (bold) FontWeight.SemiBold else FontWeight.Normal, style = MaterialTheme.typography.bodyLarge)
        if (error) { Dot(MaterialTheme.colorScheme.error); Spacer(Modifier.width(8.dp)) }
        if (count > 0) Text(count.toString(), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun RangeDialog(from: Long?, to: Long?, onDismiss: () -> Unit, onPick: (Long?, Long?) -> Unit) {
    val zone = ZoneId.systemDefault()
    fun toUtc(ms: Long) = Instant.ofEpochMilli(ms).atZone(zone).toLocalDate().atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()
    val state = rememberDateRangePickerState(
        initialSelectedStartDateMillis = from?.let(::toUtc),
        initialSelectedEndDateMillis = to?.let { toUtc(it - 1) },
    )
    DatePickerDialog(
        onDismissRequest = onDismiss,
        confirmButton = {
            TextButton(
                enabled = state.selectedStartDateMillis != null,
                onClick = {
                    val a = state.selectedStartDateMillis!!
                    val b = state.selectedEndDateMillis ?: a
                    val start = Instant.ofEpochMilli(a).atZone(ZoneOffset.UTC).toLocalDate()
                    val end = Instant.ofEpochMilli(b).atZone(ZoneOffset.UTC).toLocalDate()
                    onPick(start.atStartOfDay(zone).toInstant().toEpochMilli(), end.plusDays(1).atStartOfDay(zone).toInstant().toEpochMilli())
                },
            ) { Text("Apply") }
        },
        dismissButton = {
            if (from != null) TextButton(onClick = { onPick(null, null) }) { Text("Clear") }
            else TextButton(onClick = onDismiss) { Text("Cancel") }
        },
    ) {
        DateRangePicker(state = state, modifier = Modifier.weight(1f), title = null, showModeToggle = true)
    }
}

@Suppress("unused")
private fun today(): LocalDate = LocalDate.now()
