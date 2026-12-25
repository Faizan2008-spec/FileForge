package com.faizan.fileforge.ui

import android.content.Intent
import android.os.StatFs
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.ArrowForward
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Android
import androidx.compose.material.icons.outlined.AudioFile
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Code
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.DriveFileMove
import androidx.compose.material.icons.outlined.DriveFileRenameOutline
import androidx.compose.material.icons.outlined.FolderZip
import androidx.compose.material.icons.outlined.Image
import androidx.compose.material.icons.outlined.InsertDriveFile
import androidx.compose.material.icons.outlined.PictureAsPdf
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material.icons.outlined.Storage
import androidx.compose.material.icons.outlined.SwapHoriz
import androidx.compose.material.icons.outlined.Terminal
import androidx.compose.material.icons.outlined.VideoFile
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.FileProvider
import com.faizan.fileforge.core.ArchiveEngine
import com.faizan.fileforge.core.IconCache
import com.faizan.fileforge.core.StorageBackend
import com.faizan.fileforge.model.AccessMode
import com.faizan.fileforge.model.FileItem
import com.faizan.fileforge.model.Formatters
import com.faizan.fileforge.model.SortBy
import com.faizan.fileforge.ui.theme.AccentAmber
import com.faizan.fileforge.ui.theme.AccentEmerald
import com.faizan.fileforge.ui.theme.AccentIndigo
import com.faizan.fileforge.ui.theme.AccentRose
import com.faizan.fileforge.ui.theme.DarkBar
import com.faizan.fileforge.ui.theme.DarkDivider
import com.faizan.fileforge.ui.theme.FolderBlue
import com.faizan.fileforge.ui.theme.LightBar
import com.faizan.fileforge.ui.theme.LightDivider
import com.faizan.fileforge.ui.theme.TopBarBlue
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

private class DualPaneState(initialPath: String) {
    var path by mutableStateOf(initialPath)
    var mode by mutableStateOf(AccessMode.LOCAL)
    var items by mutableStateOf<List<FileItem>>(emptyList())
    var loading by mutableStateOf(false)
    var error by mutableStateOf<String?>(null)
    val selected = mutableStateListOf<String>()
    val backStack = mutableStateListOf<String>()
    val forwardStack = mutableStateListOf<String>()
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun FilesScreen(
    initialDir: String,
    showHidden: Boolean,
    isDarkTheme: Boolean,
    navigateRequest: Triple<String, AccessMode?, Int>?,
    searchToggleSeq: Int,
    filterToggleSeq: Int,
    selectAllSeq: Int,
    sortDialogSeq: Int,
    hasStoragePermission: () -> Boolean,
    onRequestStoragePermission: () -> Unit,
    onStatsChanged: (TopBarStats) -> Unit,
    onRegisterBackHandler: ((() -> Boolean) -> Unit),
    onOpenInEditor: (String, AccessMode) -> Unit,
    onOpenArchive: (String) -> Unit,
    onOpenApk: (String) -> Unit,
    onOpenTerminal: (String) -> Unit,
    onActiveDirChanged: (String) -> Unit,
    onToast: (String) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    val left = remember { DualPaneState(initialDir) }
    val right = remember { DualPaneState(initialDir) }
    var activePaneIdx by remember { mutableIntStateOf(0) }
    val activePane = if (activePaneIdx == 0) left else right
    val otherPane = if (activePaneIdx == 0) right else left

    var sortBy by remember { mutableStateOf(SortBy.NAME) }
    var showSearch by remember { mutableStateOf(false) }
    var searchQuery by remember { mutableStateOf("") }
    var searchResults by remember { mutableStateOf<List<FileItem>?>(null) }

    var showFilter by remember { mutableStateOf(false) }
    var filterQuery by remember { mutableStateOf("") }

    var showSortDialog by remember { mutableStateOf(false) }
    var showCreateDialog by remember { mutableStateOf(false) }
    var showNewFolder by remember { mutableStateOf(false) }
    var showNewFile by remember { mutableStateOf(false) }
    var showSwapMenu by remember { mutableStateOf(false) }
    var dialogItem by remember { mutableStateOf<FileItem?>(null) }
    var showRename by remember { mutableStateOf<FileItem?>(null) }
    var showChmod by remember { mutableStateOf<FileItem?>(null) }
    var showDeleteConfirm by remember { mutableStateOf<List<String>?>(null) }
    var showZipDialog by remember { mutableStateOf<List<String>?>(null) }

    fun sortList(list: List<FileItem>): List<FileItem> {
        val cmp = when (sortBy) {
            SortBy.NAME -> compareByDescending<FileItem> { it.isDirectory }.thenBy { it.name.lowercase() }
            SortBy.SIZE -> compareByDescending<FileItem> { it.isDirectory }.thenByDescending { it.size }
            SortBy.DATE -> compareByDescending<FileItem> { it.isDirectory }.thenByDescending { it.lastModified }
            SortBy.TYPE -> compareByDescending<FileItem> { it.isDirectory }.thenBy { it.extension }.thenBy { it.name.lowercase() }
        }
        return list.sortedWith(cmp)
    }

    fun emitStats(pane: DualPaneState) {
        val dirs = pane.items.count { it.isDirectory }
        val files = pane.items.count { !it.isDirectory }
        val p = pane.path
        val m = pane.mode
        if (m == AccessMode.LOCAL) onActiveDirChanged(p)
        scope.launch {
            val (used, total, writable) = withContext(Dispatchers.IO) {
                val (u, t) = runCatching {
                    val s = StatFs(if (File(p).exists()) p else "/")
                    (s.totalBytes - s.availableBytes) to s.totalBytes
                }.getOrDefault(0L to 0L)
                val w = runCatching { File(p).canWrite() }.getOrDefault(m != AccessMode.LOCAL)
                Triple(u, t, w)
            }
            if (activePane === pane) {
                onStatsChanged(
                    TopBarStats(
                        path = p,
                        folderCount = dirs,
                        fileCount = files,
                        diskUsedBytes = used,
                        diskTotalBytes = total,
                        writable = writable,
                        mode = m
                    )
                )
            }
        }
    }

    fun reload(pane: DualPaneState) {
        scope.launch {
            pane.loading = true
            pane.error = null
            StorageBackend.listDir(pane.path, pane.mode, showHidden)
                .onSuccess {
                    pane.items = sortList(it)
                    pane.selected.clear()
                }
                .onFailure {
                    pane.items = emptyList()
                    pane.error = it.message ?: "Access denied"
                }
            pane.loading = false
            if (pane === activePane) emitStats(pane)
        }
    }

    fun navigateTo(pane: DualPaneState, targetPath: String, recordHistory: Boolean = true) {
        if (recordHistory && pane.path != targetPath) {
            pane.backStack.add(pane.path)
            if (pane.backStack.size > 40) pane.backStack.removeAt(0)
            pane.forwardStack.clear()
        }
        pane.path = targetPath
        reload(pane)
    }

    LaunchedEffect(showHidden, sortBy) {
        reload(left)
        reload(right)
    }

    LaunchedEffect(navigateRequest) {
        val req = navigateRequest ?: return@LaunchedEffect
        req.second?.let { activePane.mode = it }
        navigateTo(activePane, req.first)
    }

    LaunchedEffect(searchToggleSeq) {
        if (searchToggleSeq > 0) {
            showSearch = !showSearch
            if (!showSearch) searchResults = null
        }
    }

    LaunchedEffect(filterToggleSeq) {
        if (filterToggleSeq > 0) {
            showFilter = !showFilter
            if (!showFilter) filterQuery = ""
        }
    }

    LaunchedEffect(selectAllSeq) {
        if (selectAllSeq > 0) {
            if (activePane.selected.size == activePane.items.size) activePane.selected.clear()
            else {
                activePane.selected.clear()
                activePane.selected.addAll(activePane.items.map { it.path })
            }
        }
    }

    LaunchedEffect(sortDialogSeq) {
        if (sortDialogSeq > 0) showSortDialog = true
    }

    LaunchedEffect(Unit) {
        onRegisterBackHandler {
            when {
                showSearch -> {
                    showSearch = false
                    searchResults = null
                    true
                }
                showFilter -> {
                    showFilter = false
                    filterQuery = ""
                    true
                }
                activePane.selected.isNotEmpty() -> {
                    activePane.selected.clear()
                    true
                }
                activePane.backStack.isNotEmpty() -> {
                    val prev = activePane.backStack.removeAt(activePane.backStack.lastIndex)
                    activePane.forwardStack.add(activePane.path)
                    activePane.path = prev
                    reload(activePane)
                    true
                }
                activePane.path != initialDir && activePane.path != "/" -> {
                    val parent = File(activePane.path).parent ?: "/"
                    if (parent != activePane.path) {
                        navigateTo(activePane, parent, recordHistory = false)
                        true
                    } else false
                }
                else -> false
            }
        }
    }

    fun openItem(pane: DualPaneState, item: FileItem) {
        if (pane.selected.isNotEmpty()) {
            if (pane.selected.contains(item.path)) pane.selected.remove(item.path)
            else pane.selected.add(item.path)
            return
        }
        when {
            item.isDirectory -> navigateTo(pane, item.path)
            item.isApk && pane.mode == AccessMode.LOCAL -> onOpenApk(item.path)
            item.isArchive && pane.mode == AccessMode.LOCAL -> onOpenArchive(item.path)
            item.isLikelyText -> onOpenInEditor(item.path, pane.mode)
            pane.mode == AccessMode.LOCAL -> runCatching {
                val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", File(item.path))
                val intent = Intent(Intent.ACTION_VIEW).apply {
                    setDataAndType(uri, "*/*")
                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                }
                context.startActivity(intent)
            }.onFailure { onOpenInEditor(item.path, pane.mode) }
            else -> onOpenInEditor(item.path, pane.mode)
        }
    }

    val dividerColor = if (isDarkTheme) DarkDivider else LightDivider
    val barBg = if (isDarkTheme) DarkBar else LightBar

    Column(Modifier.fillMaxSize()) {
        if (!hasStoragePermission()) {
            Row(
                Modifier
                    .fillMaxWidth()
                    .background(MaterialTheme.colorScheme.primaryContainer)
                    .padding(horizontal = 12.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Grant All Files Access to browse storage", style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(1f))
                TextButton(onClick = onRequestStoragePermission) { Text("Grant") }
            }
        }

        // Inline selection action strip (only shown when items are selected)
        if (activePane.selected.isNotEmpty()) {
            Row(
                Modifier
                    .fillMaxWidth()
                    .background(TopBarBlue.copy(alpha = 0.16f))
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 8.dp, vertical = 2.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Text("${activePane.selected.size} selected", color = TopBarBlue, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(end = 6.dp))
                IconButton(onClick = {
                    val sel = activePane.selected.toList()
                    scope.launch {
                        var ok = 0
                        for (p in sel) {
                            val dst = "${otherPane.path.trimEnd('/')}/${p.substringAfterLast('/')}"
                            if (StorageBackend.copy(p, dst, activePane.mode).isSuccess) ok++
                        }
                        onToast("Copied $ok/${sel.size} → other pane")
                        reload(otherPane); activePane.selected.clear()
                    }
                }) { Icon(Icons.Outlined.ContentCopy, "Copy", modifier = Modifier.size(19.dp)) }
                IconButton(onClick = {
                    val sel = activePane.selected.toList()
                    scope.launch {
                        var ok = 0
                        for (p in sel) {
                            val dst = "${otherPane.path.trimEnd('/')}/${p.substringAfterLast('/')}"
                            if (StorageBackend.rename(p, dst, activePane.mode).isSuccess) ok++
                        }
                        onToast("Moved $ok/${sel.size} → other pane")
                        reload(activePane); reload(otherPane)
                    }
                }) { Icon(Icons.Outlined.DriveFileMove, "Move", modifier = Modifier.size(19.dp)) }
                IconButton(onClick = { showZipDialog = activePane.selected.toList() }) {
                    Icon(Icons.Outlined.FolderZip, "Zip", modifier = Modifier.size(19.dp))
                }
                IconButton(onClick = { showDeleteConfirm = activePane.selected.toList() }) {
                    Icon(Icons.Outlined.Delete, "Delete", tint = AccentRose, modifier = Modifier.size(19.dp))
                }
                IconButton(onClick = { activePane.selected.clear() }) {
                    Icon(Icons.Outlined.Close, "Clear", modifier = Modifier.size(19.dp))
                }
            }
        }

        // Inline search bar
        if (showSearch) {
            Row(
                Modifier.fillMaxWidth().background(barBg).padding(horizontal = 8.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    placeholder = { Text("Search recursively…") },
                    singleLine = true,
                    modifier = Modifier.weight(1f)
                )
                Spacer(Modifier.width(6.dp))
                Button(onClick = {
                    if (searchQuery.isNotBlank()) {
                        scope.launch {
                            searchResults = StorageBackend.search(activePane.path, searchQuery)
                            onToast("Found ${searchResults?.size ?: 0} matches")
                        }
                    }
                }) { Text("Go") }
            }
            searchResults?.let { hits ->
                Surface(color = barBg, modifier = Modifier.fillMaxWidth().height(170.dp)) {
                    LazyColumn {
                        items(hits) { h ->
                            FileListRow(
                                item = h,
                                selected = false,
                                onClick = {
                                    showSearch = false; searchResults = null
                                    if (h.isDirectory) navigateTo(activePane, h.path) else openItem(activePane, h)
                                },
                                onLongClick = { dialogItem = h }
                            )
                        }
                    }
                }
                HorizontalDivider(color = dividerColor)
            }
        }

        // Inline filter bar
        if (showFilter) {
            Row(
                Modifier.fillMaxWidth().background(barBg).padding(horizontal = 8.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                OutlinedTextField(
                    value = filterQuery,
                    onValueChange = { filterQuery = it },
                    placeholder = { Text("Filter current folder…") },
                    singleLine = true,
                    modifier = Modifier.weight(1f)
                )
                IconButton(onClick = { filterQuery = ""; showFilter = false }) {
                    Icon(Icons.Outlined.Close, "Close filter")
                }
            }
        }

        // Classic Side-by-Side 50/50 Dual-Pane Area (matching Screenshot 1!)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
        ) {
            SidePane(
                pane = left,
                isActive = activePaneIdx == 0,
                filterQuery = if (activePaneIdx == 0) filterQuery else "",
                onActivate = { activePaneIdx = 0; emitStats(left) },
                onUp = {
                    val parent = File(left.path).parent ?: "/"
                    navigateTo(left, parent)
                },
                onItemClick = { activePaneIdx = 0; emitStats(left); openItem(left, it) },
                onItemLongClick = { activePaneIdx = 0; emitStats(left); dialogItem = it },
                modifier = Modifier.weight(1f).fillMaxHeight()
            )
            // Thin 1dp center vertical divider
            Box(
                modifier = Modifier
                    .width(1.dp)
                    .fillMaxHeight()
                    .background(dividerColor)
            )
            SidePane(
                pane = right,
                isActive = activePaneIdx == 1,
                filterQuery = if (activePaneIdx == 1) filterQuery else "",
                onActivate = { activePaneIdx = 1; emitStats(right) },
                onUp = {
                    val parent = File(right.path).parent ?: "/"
                    navigateTo(right, parent)
                },
                onItemClick = { activePaneIdx = 1; emitStats(right); openItem(right, it) },
                onItemLongClick = { activePaneIdx = 1; emitStats(right); dialogItem = it },
                modifier = Modifier.weight(1f).fillMaxHeight()
            )
        }

        // Signature 5-Button Bottom Action Bar: ←  →  +  ⇄  ↻
        HorizontalDivider(thickness = 0.5.dp, color = dividerColor)
        Surface(color = barBg, modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .height(48.dp),
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(
                    enabled = activePane.backStack.isNotEmpty(),
                    onClick = {
                        val prev = activePane.backStack.removeAt(activePane.backStack.lastIndex)
                        activePane.forwardStack.add(activePane.path)
                        activePane.path = prev
                        reload(activePane)
                    }
                ) {
                    Icon(
                        Icons.AutoMirrored.Outlined.ArrowBack,
                        "Back",
                        tint = MaterialTheme.colorScheme.onSurface.copy(alpha = if (activePane.backStack.isNotEmpty()) 1f else 0.35f)
                    )
                }
                IconButton(
                    enabled = activePane.forwardStack.isNotEmpty(),
                    onClick = {
                        val next = activePane.forwardStack.removeAt(activePane.forwardStack.lastIndex)
                        activePane.backStack.add(activePane.path)
                        activePane.path = next
                        reload(activePane)
                    }
                ) {
                    Icon(
                        Icons.AutoMirrored.Outlined.ArrowForward,
                        "Forward",
                        tint = MaterialTheme.colorScheme.onSurface.copy(alpha = if (activePane.forwardStack.isNotEmpty()) 1f else 0.35f)
                    )
                }
                IconButton(onClick = { showCreateDialog = true }) {
                    Icon(Icons.Outlined.Add, "New", modifier = Modifier.size(26.dp))
                }
                IconButton(onClick = { showSwapMenu = true }) {
                    Icon(Icons.Outlined.SwapHoriz, "Sync / Swap Panes")
                }
                IconButton(onClick = { reload(activePane) }) {
                    Icon(Icons.Outlined.Refresh, "Refresh")
                }
            }
        }
    }

    // --- Dialogs ---
    if (showCreateDialog) {
        AlertDialog(
            onDismissRequest = { showCreateDialog = false },
            title = { Text("Create") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = { showCreateDialog = false; showNewFolder = true }, modifier = Modifier.fillMaxWidth()) {
                        Text("New Folder")
                    }
                    OutlinedButton(onClick = { showCreateDialog = false; showNewFile = true }, modifier = Modifier.fillMaxWidth()) {
                        Text("New File")
                    }
                }
            },
            confirmButton = { TextButton(onClick = { showCreateDialog = false }) { Text("Close") } }
        )
    }

    if (showSwapMenu) {
        AlertDialog(
            onDismissRequest = { showSwapMenu = false },
            title = { Text("Dual-Pane Sync") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = {
                        showSwapMenu = false
                        otherPane.mode = activePane.mode
                        navigateTo(otherPane, activePane.path)
                        onToast("Synced other pane to ${activePane.path}")
                    }, modifier = Modifier.fillMaxWidth()) { Text("Open active path in other pane") }
                    OutlinedButton(onClick = {
                        showSwapMenu = false
                        val lp = left.path; val lm = left.mode
                        left.mode = right.mode; left.path = right.path
                        right.mode = lm; right.path = lp
                        reload(left); reload(right)
                        onToast("Swapped panes")
                    }, modifier = Modifier.fillMaxWidth()) { Text("Swap left & right panes") }
                    OutlinedButton(onClick = {
                        showSwapMenu = false
                        onOpenTerminal(activePane.path)
                    }, modifier = Modifier.fillMaxWidth()) { Text("Open Terminal at active pane") }
                }
            },
            confirmButton = { TextButton(onClick = { showSwapMenu = false }) { Text("Close") } }
        )
    }

    if (showSortDialog) {
        AlertDialog(
            onDismissRequest = { showSortDialog = false },
            title = { Text("Sort by") },
            text = {
                Column {
                    SortBy.entries.forEach { sb ->
                        Row(
                            Modifier
                                .fillMaxWidth()
                                .combinedClickable(onClick = { sortBy = sb; showSortDialog = false })
                                .padding(vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(sb.label, modifier = Modifier.weight(1f))
                            if (sortBy == sb) Text("✓", color = TopBarBlue, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { showSortDialog = false }) { Text("Close") } }
        )
    }

    if (showNewFolder) {
        SimpleInputDialog("New Folder", "", { showNewFolder = false }) { name ->
            showNewFolder = false
            if (name.isNotBlank()) {
                val p = "${activePane.path.trimEnd('/')}/$name"
                scope.launch {
                    StorageBackend.mkdir(p, activePane.mode)
                        .onSuccess { onToast("Created $name"); reload(activePane) }
                        .onFailure { onToast(it.message ?: "Failed") }
                }
            }
        }
    }

    if (showNewFile) {
        SimpleInputDialog("New File", "", { showNewFile = false }) { name ->
            showNewFile = false
            if (name.isNotBlank()) {
                val p = "${activePane.path.trimEnd('/')}/$name"
                scope.launch {
                    StorageBackend.createFile(p, activePane.mode)
                        .onSuccess { onToast("Created $name"); reload(activePane) }
                        .onFailure { onToast(it.message ?: "Failed") }
                }
            }
        }
    }

    showRename?.let { item ->
        SimpleInputDialog("Rename", item.name, { showRename = null }) { newName ->
            showRename = null
            if (newName.isNotBlank() && newName != item.name) {
                val parent = File(item.path).parent ?: "/"
                val dst = "${parent.trimEnd('/')}/$newName"
                scope.launch {
                    StorageBackend.rename(item.path, dst, activePane.mode)
                        .onSuccess { onToast("Renamed → $newName"); reload(activePane) }
                        .onFailure { onToast(it.message ?: "Failed") }
                }
            }
        }
    }

    showChmod?.let { item ->
        SimpleInputDialog("chmod (${item.name})", "0755", { showChmod = null }) { modeStr ->
            showChmod = null
            if (modeStr.isNotBlank()) {
                scope.launch {
                    StorageBackend.chmod(item.path, modeStr, activePane.mode)
                        .onSuccess { onToast("chmod $modeStr OK"); reload(activePane) }
                        .onFailure { onToast(it.message ?: "chmod failed") }
                }
            }
        }
    }

    showDeleteConfirm?.let { paths ->
        AlertDialog(
            onDismissRequest = { showDeleteConfirm = null },
            title = { Text("Delete ${paths.size} item(s)?") },
            text = { Text(paths.take(5).joinToString("\n") { it.substringAfterLast('/') }) },
            confirmButton = {
                Button(onClick = {
                    showDeleteConfirm = null
                    scope.launch {
                        var ok = 0
                        for (p in paths) if (StorageBackend.delete(p, activePane.mode).isSuccess) ok++
                        onToast("Deleted $ok/${paths.size}")
                        reload(activePane)
                    }
                }) { Text("Delete") }
            },
            dismissButton = { TextButton(onClick = { showDeleteConfirm = null }) { Text("Cancel") } }
        )
    }

    showZipDialog?.let { paths ->
        val defaultName = if (paths.size == 1) "${paths.first().substringAfterLast('/')}.zip" else "archive.zip"
        SimpleInputDialog("Create ZIP archive", defaultName, { showZipDialog = null }) { zipName ->
            showZipDialog = null
            val out = "${activePane.path.trimEnd('/')}/${if (zipName.endsWith(".zip")) zipName else "$zipName.zip"}"
            scope.launch {
                ArchiveEngine.createZip(paths, out)
                    .onSuccess { onToast("Created ${it.name}"); reload(activePane) }
                    .onFailure { onToast("ZIP failed: ${it.message}") }
            }
        }
    }

    dialogItem?.let { item ->
        AlertDialog(
            onDismissRequest = { dialogItem = null },
            title = { Text(item.name, maxLines = 1, overflow = TextOverflow.Ellipsis) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(item.path, style = MaterialTheme.typography.bodySmall, fontFamily = FontFamily.Monospace)
                    Text(
                        "${if (item.isDirectory) "Folder" else Formatters.size(item.size)}  •  ${item.permissions.ifEmpty { "-" }}  •  ${Formatters.date(item.lastModified)}",
                        style = MaterialTheme.typography.bodySmall
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.horizontalScroll(rememberScrollState())) {
                        OutlinedButton(onClick = {
                            if (activePane.selected.contains(item.path)) activePane.selected.remove(item.path)
                            else activePane.selected.add(item.path)
                            dialogItem = null
                        }) { Text("Select") }
                        OutlinedButton(onClick = { showRename = item; dialogItem = null }) {
                            Icon(Icons.Outlined.DriveFileRenameOutline, null, Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp)); Text("Rename")
                        }
                        OutlinedButton(onClick = { showChmod = item; dialogItem = null }) {
                            Icon(Icons.Outlined.Shield, null, Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp)); Text("chmod")
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.horizontalScroll(rememberScrollState())) {
                        if (!item.isDirectory) {
                            OutlinedButton(onClick = { onOpenInEditor(item.path, activePane.mode); dialogItem = null }) {
                                Text("Edit text")
                            }
                        }
                        if (item.isApk && activePane.mode == AccessMode.LOCAL) {
                            OutlinedButton(onClick = { onOpenApk(item.path); dialogItem = null }) { Text("Inspect APK") }
                        }
                        if (item.isArchive && activePane.mode == AccessMode.LOCAL) {
                            OutlinedButton(onClick = { onOpenArchive(item.path); dialogItem = null }) { Text("Browse Zip") }
                        }
                        if (activePane.mode == AccessMode.LOCAL) {
                            OutlinedButton(onClick = { showZipDialog = listOf(item.path); dialogItem = null }) { Text("Compress") }
                        }
                        OutlinedButton(onClick = {
                            val dst = "${otherPane.path.trimEnd('/')}/${item.name}"
                            scope.launch {
                                StorageBackend.copy(item.path, dst, activePane.mode)
                                    .onSuccess { onToast("Copied → other pane"); reload(otherPane) }
                                    .onFailure { onToast(it.message ?: "Copy failed") }
                            }
                            dialogItem = null
                        }) { Text("Copy → Pane") }
                        OutlinedButton(onClick = { showDeleteConfirm = listOf(item.path); dialogItem = null }) {
                            Text("Delete", color = AccentRose)
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { dialogItem = null }) { Text("Close") } }
        )
    }
}

@Composable
private fun SidePane(
    pane: DualPaneState,
    isActive: Boolean,
    filterQuery: String,
    onActivate: () -> Unit,
    onUp: () -> Unit,
    onItemClick: (FileItem) -> Unit,
    onItemLongClick: (FileItem) -> Unit,
    modifier: Modifier = Modifier
) {
    val visibleItems = remember(pane.items, filterQuery) {
        if (filterQuery.isBlank()) pane.items
        else pane.items.filter { it.name.contains(filterQuery, ignoreCase = true) }
    }

    // Both panels render at full 100% crisp brightness (no offscreen alpha layer = zero lag!).
    // Active pane is indicated cleanly by a subtle 2dp top accent bar.
    Column(modifier = modifier) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(2.dp)
                .background(if (isActive) TopBarBlue else Color.Transparent)
        )
        if (pane.loading) LinearProgressIndicator(Modifier.fillMaxWidth().height(2.dp), color = TopBarBlue)

        pane.error?.let { err ->
            Box(
                Modifier.fillMaxSize().clickable(onClick = onActivate).padding(10.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(err, color = AccentRose, style = MaterialTheme.typography.bodySmall)
            }
        } ?: LazyColumn(Modifier.fillMaxSize()) {
            item(key = "__parent__", contentType = "parent") {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable(onClick = { onActivate(); onUp() })
                        .padding(horizontal = 8.dp, vertical = 9.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(Icons.Filled.Folder, null, tint = FolderBlue, modifier = Modifier.size(30.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("...", fontSize = 14.sp, fontWeight = FontWeight.Medium)
                }
            }
            items(
                items = visibleItems,
                key = { it.path },
                contentType = { if (it.isDirectory) "dir" else "file" }
            ) { item ->
                FileListRow(
                    item = item,
                    selected = pane.selected.contains(item.path),
                    onClick = { onItemClick(item) },
                    onLongClick = { onItemLongClick(item) }
                )
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun FileListRow(
    item: FileItem,
    selected: Boolean,
    onClick: () -> Unit,
    onLongClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(if (selected) TopBarBlue.copy(alpha = 0.22f) else Color.Transparent)
            .combinedClickable(onClick = onClick, onLongClick = onLongClick)
            .padding(horizontal = 8.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        FileItemIcon(item = item, sizeDp = 30)
        Spacer(Modifier.width(8.dp))
        Column(Modifier.weight(1f)) {
            Text(
                item.name,
                fontSize = 13.5.sp,
                lineHeight = 16.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            if (item.formattedShortMeta.isNotEmpty()) {
                Text(
                    item.formattedShortMeta,
                    fontSize = 10.sp,
                    lineHeight = 12.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
private fun FileItemIcon(item: FileItem, sizeDp: Int) {
    val context = LocalContext.current
    val supportsThumb = !item.isDirectory && item.extension in THUMB_EXTS
    val cached = remember(item.path, item.lastModified, supportsThumb) {
        if (supportsThumb) IconCache.peekFileThumb(item.path, item.lastModified) else null
    }
    val thumb by produceState<ImageBitmap?>(
        initialValue = cached,
        key1 = item.path,
        key2 = item.lastModified,
        key3 = supportsThumb
    ) {
        value = if (supportsThumb) {
            cached ?: IconCache.loadFileThumbnail(context, item.path, item.lastModified, sizePx = 84)
        } else {
            null
        }
    }

    val bmp = thumb
    if (bmp != null) {
        Image(
            bitmap = bmp,
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = Modifier
                .size(sizeDp.dp)
                .clip(RoundedCornerShape(if (item.isApk) 7.dp else 5.dp))
        )
        return
    }

    val (icon, tint) = when {
        item.isDirectory -> Icons.Filled.Folder to FolderBlue
        item.isApk -> Icons.Outlined.Android to AccentEmerald
        item.isArchive -> Icons.Outlined.FolderZip to AccentIndigo
        item.extension in IMAGE_EXTS -> Icons.Outlined.Image to Color(0xFF38BDF8)
        item.extension in VIDEO_EXTS -> Icons.Outlined.VideoFile to Color(0xFFF472B6)
        item.extension in AUDIO_EXTS -> Icons.Outlined.AudioFile to Color(0xFFA78BFA)
        item.extension == "pdf" -> Icons.Outlined.PictureAsPdf to AccentRose
        item.extension in DB_EXTS -> Icons.Outlined.Storage to AccentAmber
        item.extension in SCRIPT_EXTS -> Icons.Outlined.Terminal to AccentEmerald
        item.extension in CODE_EXTS -> Icons.Outlined.Code to FolderBlue
        item.isLikelyText -> Icons.Outlined.Description to FolderBlue
        else -> Icons.Outlined.InsertDriveFile to MaterialTheme.colorScheme.onSurfaceVariant
    }
    Icon(icon, null, tint = tint, modifier = Modifier.size(sizeDp.dp))
}

private val THUMB_EXTS = setOf("apk", "jpg", "jpeg", "png", "webp", "bmp")
private val IMAGE_EXTS = setOf("jpg", "jpeg", "png", "webp", "bmp", "gif", "svg", "heic", "ico")
private val VIDEO_EXTS = setOf("mp4", "mkv", "avi", "mov", "webm", "flv", "3gp", "m4v")
private val AUDIO_EXTS = setOf("mp3", "wav", "ogg", "flac", "m4a", "aac", "opus")
private val DB_EXTS = setOf("db", "sqlite", "sqlite3")
private val SCRIPT_EXTS = setOf("sh", "bash", "zsh", "bat", "ps1", "py")
private val CODE_EXTS = setOf("kt", "kts", "java", "xml", "json", "smali", "c", "h", "cpp", "hpp", "js", "ts", "html", "css", "rs", "go", "yaml", "yml", "gradle", "aidl", "sql")

@Composable
private fun SimpleInputDialog(
    title: String,
    initial: String,
    onDismiss: () -> Unit,
    onConfirm: (String) -> Unit
) {
    var value by remember { mutableStateOf(initial) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            OutlinedTextField(
                value = value,
                onValueChange = { value = it },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
        },
        confirmButton = { Button(onClick = { onConfirm(value.trim()) }) { Text("OK") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}
