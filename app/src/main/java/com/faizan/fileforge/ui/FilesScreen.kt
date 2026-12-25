package com.faizan.fileforge.ui

import android.content.Intent
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Android
import androidx.compose.material.icons.outlined.ArrowUpward
import androidx.compose.material.icons.outlined.BookmarkBorder
import androidx.compose.material.icons.outlined.Code
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.CreateNewFolder
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.DriveFileMove
import androidx.compose.material.icons.outlined.DriveFileRenameOutline
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material.icons.outlined.FolderZip
import androidx.compose.material.icons.outlined.InsertDriveFile
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.material.icons.outlined.NoteAdd
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material.icons.outlined.Terminal
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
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
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.FileProvider
import com.faizan.fileforge.core.ArchiveEngine
import com.faizan.fileforge.core.BookmarkStore
import com.faizan.fileforge.core.PrivilegedManager
import com.faizan.fileforge.core.StorageBackend
import com.faizan.fileforge.model.AccessMode
import com.faizan.fileforge.model.Bookmark
import com.faizan.fileforge.model.FileItem
import com.faizan.fileforge.model.Formatters
import com.faizan.fileforge.model.SortBy
import com.faizan.fileforge.ui.theme.AccentAmber
import com.faizan.fileforge.ui.theme.AccentCyan
import com.faizan.fileforge.ui.theme.AccentEmerald
import com.faizan.fileforge.ui.theme.AccentIndigo
import com.faizan.fileforge.ui.theme.AccentRose
import com.faizan.fileforge.ui.theme.SlateBorder
import com.faizan.fileforge.ui.theme.SlateCard
import kotlinx.coroutines.launch
import java.io.File

private class PaneState(initialPath: String) {
    var path by mutableStateOf(initialPath)
    var mode by mutableStateOf(AccessMode.LOCAL)
    var items by mutableStateOf<List<FileItem>>(emptyList())
    var loading by mutableStateOf(false)
    var error by mutableStateOf<String?>(null)
    val selected = mutableStateListOf<String>()
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun FilesScreen(
    initialDir: String,
    hasStoragePermission: () -> Boolean,
    onRequestStoragePermission: () -> Unit,
    onOpenInEditor: (String, AccessMode) -> Unit,
    onOpenArchive: (String) -> Unit,
    onOpenApk: (String) -> Unit,
    onOpenTerminal: (String) -> Unit,
    onActiveDirChanged: (String) -> Unit,
    onToast: (String) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val bookmarkStore = remember { BookmarkStore(context) }

    val left = remember { PaneState(initialDir) }
    val right = remember { PaneState(initialDir) }
    var activePaneIdx by remember { mutableIntStateOf(0) }
    val activePane = if (activePaneIdx == 0) left else right
    val otherPane = if (activePaneIdx == 0) right else left

    var dualPane by remember { mutableStateOf(true) }
    var showHidden by remember { mutableStateOf(false) }
    var sortBy by remember { mutableStateOf(SortBy.NAME) }
    var bookmarks by remember { mutableStateOf(bookmarkStore.load()) }
    var showBookmarks by remember { mutableStateOf(false) }
    var showSearch by remember { mutableStateOf(false) }
    var searchQuery by remember { mutableStateOf("") }
    var searchResults by remember { mutableStateOf<List<FileItem>?>(null) }

    var dialogItem by remember { mutableStateOf<FileItem?>(null) }
    var showNewFolder by remember { mutableStateOf(false) }
    var showNewFile by remember { mutableStateOf(false) }
    var showRename by remember { mutableStateOf<FileItem?>(null) }
    var showChmod by remember { mutableStateOf<FileItem?>(null) }
    var showDeleteConfirm by remember { mutableStateOf<List<String>?>(null) }
    var showZipDialog by remember { mutableStateOf<List<String>?>(null) }
    var showOverflow by remember { mutableStateOf(false) }

    val shizukuRunning by PrivilegedManager.shizukuRunning.collectAsState()
    val shizukuReady by PrivilegedManager.shizukuReady.collectAsState()

    fun sortList(list: List<FileItem>): List<FileItem> {
        val cmp = when (sortBy) {
            SortBy.NAME -> compareByDescending<FileItem> { it.isDirectory }.thenBy { it.name.lowercase() }
            SortBy.SIZE -> compareByDescending<FileItem> { it.isDirectory }.thenByDescending { it.size }
            SortBy.DATE -> compareByDescending<FileItem> { it.isDirectory }.thenByDescending { it.lastModified }
            SortBy.TYPE -> compareByDescending<FileItem> { it.isDirectory }.thenBy { it.extension }.thenBy { it.name.lowercase() }
        }
        return list.sortedWith(cmp)
    }

    fun reload(pane: PaneState) {
        scope.launch {
            pane.loading = true
            pane.error = null
            val res = StorageBackend.listDir(pane.path, pane.mode, showHidden)
            res.onSuccess {
                pane.items = sortList(it)
                pane.selected.clear()
            }.onFailure {
                pane.items = emptyList()
                pane.error = it.message ?: "Failed to load directory"
            }
            pane.loading = false
            if (pane === activePane && pane.mode == AccessMode.LOCAL) {
                onActiveDirChanged(pane.path)
            }
        }
    }

    LaunchedEffect(showHidden, sortBy) {
        reload(left)
        reload(right)
    }

    fun openItem(pane: PaneState, item: FileItem) {
        if (pane.selected.isNotEmpty()) {
            if (pane.selected.contains(item.path)) pane.selected.remove(item.path)
            else pane.selected.add(item.path)
            return
        }
        if (item.isDirectory) {
            pane.path = item.path
            reload(pane)
        } else if (item.isApk && pane.mode == AccessMode.LOCAL) {
            onOpenApk(item.path)
        } else if (item.isArchive && pane.mode == AccessMode.LOCAL) {
            onOpenArchive(item.path)
        } else if (item.isLikelyText) {
            onOpenInEditor(item.path, pane.mode)
        } else if (pane.mode == AccessMode.LOCAL) {
            runCatching {
                val uri = FileProvider.getUriForFile(
                    context, "${context.packageName}.fileprovider", File(item.path)
                )
                val intent = Intent(Intent.ACTION_VIEW).apply {
                    setDataAndType(uri, "*/*")
                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                }
                context.startActivity(intent)
            }.onFailure {
                onToast("No viewer app — opening in editor")
                onOpenInEditor(item.path, pane.mode)
            }
        } else {
            onOpenInEditor(item.path, pane.mode)
        }
    }

    fun switchMode(pane: PaneState, target: AccessMode) {
        if (target == AccessMode.SHIZUKU && !shizukuReady) {
            if (shizukuRunning) PrivilegedManager.requestShizukuPermission()
            else onToast("Shizuku service is not running")
        }
        pane.mode = target
        reload(pane)
    }

    Column(Modifier.fillMaxSize()) {
        // Storage permission banner
        if (!hasStoragePermission()) {
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp, vertical = 4.dp)
            ) {
                Row(
                    Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        "Grant All Files Access to browse storage",
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.weight(1f)
                    )
                    Button(onClick = onRequestStoragePermission) {
                        Text("Grant")
                    }
                }
            }
        }

        // Top action bar
        Surface(tonalElevation = 3.dp, modifier = Modifier.fillMaxWidth()) {
            Column {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 4.dp, vertical = 2.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(onClick = { showBookmarks = true }) {
                        Icon(Icons.Outlined.BookmarkBorder, "Bookmarks")
                    }
                    IconButton(onClick = { showSearch = !showSearch; searchResults = null }) {
                        Icon(Icons.Outlined.Search, "Search")
                    }
                    IconButton(onClick = { showNewFolder = true }) {
                        Icon(Icons.Outlined.CreateNewFolder, "New Folder")
                    }
                    IconButton(onClick = { showNewFile = true }) {
                        Icon(Icons.Outlined.NoteAdd, "New File")
                    }
                    IconButton(onClick = { onOpenTerminal(activePane.path) }) {
                        Icon(Icons.Outlined.Terminal, "Terminal Here")
                    }
                    Spacer(Modifier.weight(1f))
                    FilterChip(
                        selected = dualPane,
                        onClick = { dualPane = !dualPane },
                        label = { Text(if (dualPane) "Dual" else "Single") }
                    )
                    Box {
                        IconButton(onClick = { showOverflow = true }) {
                            Icon(Icons.Outlined.MoreVert, "More")
                        }
                        DropdownMenu(expanded = showOverflow, onDismissRequest = { showOverflow = false }) {
                            DropdownMenuItem(
                                text = { Text(if (showHidden) "Hide dotfiles" else "Show dotfiles") },
                                leadingIcon = { Icon(if (showHidden) Icons.Outlined.VisibilityOff else Icons.Outlined.Visibility, null) },
                                onClick = { showHidden = !showHidden; showOverflow = false }
                            )
                            SortBy.entries.forEach { sb ->
                                DropdownMenuItem(
                                    text = { Text("Sort: ${sb.label}${if (sortBy == sb) " ✓" else ""}") },
                                    onClick = { sortBy = sb; showOverflow = false }
                                )
                            }
                            DropdownMenuItem(
                                text = { Text("Bookmark current folder") },
                                leadingIcon = { Icon(Icons.Outlined.BookmarkBorder, null) },
                                onClick = {
                                    val label = activePane.path.substringAfterLast('/').ifEmpty { "/" }
                                    bookmarkStore.add(Bookmark(label, activePane.path))
                                    bookmarks = bookmarkStore.load()
                                    onToast("Bookmarked $label")
                                    showOverflow = false
                                }
                            )
                            DropdownMenuItem(
                                text = { Text("Refresh both panes") },
                                leadingIcon = { Icon(Icons.Outlined.Refresh, null) },
                                onClick = { reload(left); reload(right); showOverflow = false }
                            )
                        }
                    }
                }

                // Mode chips for active pane
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState())
                        .padding(horizontal = 8.dp, vertical = 2.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    AccessMode.entries.forEach { m ->
                        val label = when (m) {
                            AccessMode.SHIZUKU -> if (shizukuReady) "Shizuku ●" else "Shizuku"
                            else -> m.label
                        }
                        FilterChip(
                            selected = activePane.mode == m,
                            onClick = { switchMode(activePane, m) },
                            label = { Text(label, fontSize = 11.sp) }
                        )
                    }
                    if (activePane.selected.isNotEmpty()) {
                        Spacer(Modifier.width(4.dp))
                        Text(
                            "${activePane.selected.size} sel",
                            style = MaterialTheme.typography.labelMedium,
                            color = AccentCyan
                        )
                        IconButton(
                            onClick = {
                                val sel = activePane.selected.toList()
                                scope.launch {
                                    var ok = 0
                                    for (p in sel) {
                                        val dst = "${otherPane.path.trimEnd('/')}/${p.substringAfterLast('/')}"
                                        if (StorageBackend.copy(p, dst, activePane.mode).isSuccess) ok++
                                    }
                                    onToast("Copied $ok/${sel.size} → other pane")
                                    reload(otherPane)
                                    activePane.selected.clear()
                                }
                            },
                            modifier = Modifier.size(32.dp)
                        ) { Icon(Icons.Outlined.ContentCopy, "Copy to other pane", modifier = Modifier.size(18.dp)) }
                        IconButton(
                            onClick = {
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
                            },
                            modifier = Modifier.size(32.dp)
                        ) { Icon(Icons.Outlined.DriveFileMove, "Move to other pane", modifier = Modifier.size(18.dp)) }
                        IconButton(
                            onClick = { showZipDialog = activePane.selected.toList() },
                            modifier = Modifier.size(32.dp)
                        ) { Icon(Icons.Outlined.FolderZip, "Zip selected", modifier = Modifier.size(18.dp)) }
                        IconButton(
                            onClick = { showDeleteConfirm = activePane.selected.toList() },
                            modifier = Modifier.size(32.dp)
                        ) { Icon(Icons.Outlined.Delete, "Delete selected", tint = AccentRose, modifier = Modifier.size(18.dp)) }
                    }
                }
            }
        }

        // Inline search bar
        if (showSearch) {
            Row(
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    placeholder = { Text("Search recursively in active pane…") },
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
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 8.dp)
                        .height(160.dp),
                    colors = CardDefaults.cardColors(containerColor = SlateCard)
                ) {
                    LazyColumn {
                        items(hits) { hit ->
                            FileRow(
                                item = hit,
                                selected = false,
                                compact = true,
                                onClick = {
                                    showSearch = false
                                    searchResults = null
                                    if (hit.isDirectory) {
                                        activePane.path = hit.path
                                        reload(activePane)
                                    } else {
                                        openItem(activePane, hit)
                                    }
                                },
                                onLongClick = { dialogItem = hit }
                            )
                        }
                    }
                }
            }
        }

        // Panes layout (Stacked dual-pane works great on portrait Android!)
        Column(
            Modifier
                .fillMaxSize()
                .padding(4.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            PaneView(
                title = "Pane A",
                pane = left,
                isActive = activePaneIdx == 0,
                onActivate = {
                    activePaneIdx = 0
                    if (left.mode == AccessMode.LOCAL) onActiveDirChanged(left.path)
                },
                onUp = {
                    val parent = File(left.path).parent ?: "/"
                    left.path = parent
                    reload(left)
                },
                onRefresh = { reload(left) },
                onItemClick = { activePaneIdx = 0; openItem(left, it) },
                onItemLongClick = { activePaneIdx = 0; dialogItem = it },
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
            )

            if (dualPane) {
                PaneView(
                    title = "Pane B",
                    pane = right,
                    isActive = activePaneIdx == 1,
                    onActivate = {
                        activePaneIdx = 1
                        if (right.mode == AccessMode.LOCAL) onActiveDirChanged(right.path)
                    },
                    onUp = {
                        val parent = File(right.path).parent ?: "/"
                        right.path = parent
                        reload(right)
                    },
                    onRefresh = { reload(right) },
                    onItemClick = { activePaneIdx = 1; openItem(right, it) },
                    onItemLongClick = { activePaneIdx = 1; dialogItem = it },
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                )
            }
        }
    }

    // --- Dialogs ---
    if (showBookmarks) {
        AlertDialog(
            onDismissRequest = { showBookmarks = false },
            title = { Text("Bookmarks") },
            text = {
                LazyColumn(Modifier.height(260.dp)) {
                    items(bookmarks) { bm ->
                        Row(
                            Modifier
                                .fillMaxWidth()
                                .combinedClickable(
                                    onClick = {
                                        activePane.path = bm.path
                                        if (bm.path == "/" || bm.path == "/data") {
                                            if (activePane.mode == AccessMode.LOCAL) {
                                                activePane.mode = AccessMode.ROOT
                                            }
                                        }
                                        reload(activePane)
                                        showBookmarks = false
                                    },
                                    onLongClick = {
                                        bookmarkStore.remove(bm.path)
                                        bookmarks = bookmarkStore.load()
                                    }
                                )
                                .padding(vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(Icons.Outlined.Folder, null, tint = AccentAmber, modifier = Modifier.size(20.dp))
                            Spacer(Modifier.width(10.dp))
                            Column {
                                Text(bm.label, fontWeight = FontWeight.Medium)
                                Text(bm.path, style = MaterialTheme.typography.bodySmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { showBookmarks = false }) { Text("Close") } }
        )
    }

    if (showNewFolder) {
        InputDialog(
            title = "New Folder",
            initial = "",
            onDismiss = { showNewFolder = false },
            onConfirm = { name ->
                showNewFolder = false
                if (name.isNotBlank()) {
                    val path = "${activePane.path.trimEnd('/')}/$name"
                    scope.launch {
                        StorageBackend.mkdir(path, activePane.mode)
                            .onSuccess { onToast("Created $name"); reload(activePane) }
                            .onFailure { onToast(it.message ?: "Failed") }
                    }
                }
            }
        )
    }

    if (showNewFile) {
        InputDialog(
            title = "New File",
            initial = "",
            onDismiss = { showNewFile = false },
            onConfirm = { name ->
                showNewFile = false
                if (name.isNotBlank()) {
                    val path = "${activePane.path.trimEnd('/')}/$name"
                    scope.launch {
                        StorageBackend.createFile(path, activePane.mode)
                            .onSuccess { onToast("Created $name"); reload(activePane) }
                            .onFailure { onToast(it.message ?: "Failed") }
                    }
                }
            }
        )
    }

    showRename?.let { item ->
        InputDialog(
            title = "Rename",
            initial = item.name,
            onDismiss = { showRename = null },
            onConfirm = { newName ->
                showRename = null
                if (newName.isNotBlank() && newName != item.name) {
                    val parent = File(item.path).parent ?: "/"
                    val dst = "${parent.trimEnd('/')}/$newName"
                    scope.launch {
                        StorageBackend.rename(item.path, dst, activePane.mode)
                            .onSuccess { onToast("Renamed"); reload(activePane) }
                            .onFailure { onToast(it.message ?: "Failed") }
                    }
                }
            }
        )
    }

    showChmod?.let { item ->
        InputDialog(
            title = "chmod (${item.name})",
            initial = "0755",
            onDismiss = { showChmod = null },
            onConfirm = { modeStr ->
                showChmod = null
                if (modeStr.isNotBlank()) {
                    scope.launch {
                        StorageBackend.chmod(item.path, modeStr, activePane.mode)
                            .onSuccess { onToast("chmod $modeStr OK"); reload(activePane) }
                            .onFailure { onToast(it.message ?: "chmod failed") }
                    }
                }
            }
        )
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
                        for (p in paths) {
                            if (StorageBackend.delete(p, activePane.mode).isSuccess) ok++
                        }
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
        InputDialog(
            title = "Create ZIP archive",
            initial = defaultName,
            onDismiss = { showZipDialog = null },
            onConfirm = { zipName ->
                showZipDialog = null
                val outPath = "${activePane.path.trimEnd('/')}/${if (zipName.endsWith(".zip")) zipName else "$zipName.zip"}"
                scope.launch {
                    ArchiveEngine.createZip(paths, outPath)
                        .onSuccess {
                            onToast("Created ${it.name} (${Formatters.size(it.length())})")
                            reload(activePane)
                        }
                        .onFailure { onToast("ZIP failed: ${it.message}") }
                }
            }
        )
    }

    dialogItem?.let { item ->
        AlertDialog(
            onDismissRequest = { dialogItem = null },
            title = { Text(item.name, maxLines = 1, overflow = TextOverflow.Ellipsis) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(item.path, style = MaterialTheme.typography.bodySmall, fontFamily = FontFamily.Monospace)
                    Text(
                        "Size: ${if (item.isDirectory) "Folder" else Formatters.size(item.size)}  •  Perms: ${item.permissions.ifEmpty { "-" }}",
                        style = MaterialTheme.typography.bodySmall
                    )
                    Text("Modified: ${Formatters.date(item.lastModified)}", style = MaterialTheme.typography.bodySmall)
                    Spacer(Modifier.height(8.dp))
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
                                Text("Edit as text")
                            }
                        }
                        if (item.isApk && activePane.mode == AccessMode.LOCAL) {
                            OutlinedButton(onClick = { onOpenApk(item.path); dialogItem = null }) {
                                Text("Inspect APK")
                            }
                        }
                        if (item.isArchive && activePane.mode == AccessMode.LOCAL) {
                            OutlinedButton(onClick = { onOpenArchive(item.path); dialogItem = null }) {
                                Text("Browse Zip")
                            }
                        }
                        if (activePane.mode == AccessMode.LOCAL) {
                            OutlinedButton(onClick = { showZipDialog = listOf(item.path); dialogItem = null }) {
                                Text("Zip")
                            }
                        }
                        OutlinedButton(onClick = {
                            val dst = "${otherPane.path.trimEnd('/')}/${item.name}"
                            scope.launch {
                                StorageBackend.copy(item.path, dst, activePane.mode)
                                    .onSuccess { onToast("Copied → ${otherPane.path}"); reload(otherPane) }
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
private fun PaneView(
    title: String,
    pane: PaneState,
    isActive: Boolean,
    onActivate: () -> Unit,
    onUp: () -> Unit,
    onRefresh: () -> Unit,
    onItemClick: (FileItem) -> Unit,
    onItemLongClick: (FileItem) -> Unit,
    modifier: Modifier = Modifier
) {
    val borderColor = if (isActive) AccentCyan else SlateBorder
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(10.dp))
            .border(if (isActive) 1.5.dp else 1.dp, borderColor, RoundedCornerShape(10.dp))
            .background(SlateCard)
    ) {
        // Pane header
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(if (isActive) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f) else SlateCard)
                .padding(horizontal = 6.dp, vertical = 2.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                "$title [${pane.mode.label}]",
                style = MaterialTheme.typography.labelMedium,
                color = if (isActive) AccentCyan else MaterialTheme.colorScheme.onSurfaceVariant,
                fontWeight = FontWeight.Bold
            )
            Spacer(Modifier.width(6.dp))
            Text(
                pane.path,
                style = MaterialTheme.typography.bodySmall,
                fontFamily = FontFamily.Monospace,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            IconButton(onClick = { onActivate(); onUp() }, modifier = Modifier.size(28.dp)) {
                Icon(Icons.Outlined.ArrowUpward, "Up", modifier = Modifier.size(16.dp))
            }
            IconButton(onClick = { onActivate(); onRefresh() }, modifier = Modifier.size(28.dp)) {
                Icon(Icons.Outlined.Refresh, "Refresh", modifier = Modifier.size(16.dp))
            }
        }
        if (pane.loading) LinearProgressIndicator(Modifier.fillMaxWidth())

        pane.error?.let { err ->
            Box(Modifier.fillMaxSize().padding(12.dp), contentAlignment = Alignment.Center) {
                Text(err, color = AccentRose, style = MaterialTheme.typography.bodySmall)
            }
        } ?: if (pane.items.isEmpty() && !pane.loading) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text("Empty folder", style = MaterialTheme.typography.bodySmall)
            }
        } else {
            LazyColumn(Modifier.fillMaxSize()) {
                items(pane.items, key = { it.path }) { item ->
                    FileRow(
                        item = item,
                        selected = pane.selected.contains(item.path),
                        compact = false,
                        onClick = { onItemClick(item) },
                        onLongClick = { onItemLongClick(item) }
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun FileRow(
    item: FileItem,
    selected: Boolean,
    compact: Boolean,
    onClick: () -> Unit,
    onLongClick: () -> Unit
) {
    val (icon, tint) = when {
        item.isDirectory -> Icons.Outlined.Folder to AccentAmber
        item.isApk -> Icons.Outlined.Android to AccentEmerald
        item.isArchive -> Icons.Outlined.FolderZip to AccentIndigo
        item.isLikelyText -> Icons.Outlined.Code to AccentCyan
        else -> Icons.Outlined.InsertDriveFile to MaterialTheme.colorScheme.onSurfaceVariant
    }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(if (selected) AccentCyan.copy(alpha = 0.18f) else androidx.compose.ui.graphics.Color.Transparent)
            .combinedClickable(onClick = onClick, onLongClick = onLongClick)
            .padding(horizontal = 10.dp, vertical = if (compact) 5.dp else 7.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(icon, null, tint = tint, modifier = Modifier.size(if (compact) 18.dp else 22.dp))
        Spacer(Modifier.width(10.dp))
        Column(Modifier.weight(1f)) {
            Text(
                item.name,
                style = MaterialTheme.typography.bodyMedium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            if (!compact) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        if (item.isDirectory) "Folder" else Formatters.size(item.size),
                        style = MaterialTheme.typography.bodySmall
                    )
                    if (item.permissions.isNotEmpty()) {
                        Text(item.permissions, style = MaterialTheme.typography.bodySmall, fontFamily = FontFamily.Monospace)
                    }
                    if (item.lastModified > 0) {
                        Text(Formatters.date(item.lastModified), style = MaterialTheme.typography.bodySmall)
                    }
                }
            }
        }
    }
}

@Composable
private fun InputDialog(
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
