package com.faizan.fileforge.ui

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.os.StatFs
import android.webkit.MimeTypeMap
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
import androidx.compose.material.icons.outlined.BookmarkAdd
import androidx.compose.material.icons.outlined.Build
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Code
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.ContentCut
import androidx.compose.material.icons.outlined.DataObject
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.DriveFileMove
import androidx.compose.material.icons.outlined.DriveFileRenameOutline
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.FolderZip
import androidx.compose.material.icons.outlined.Image
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.InsertDriveFile
import androidx.compose.material.icons.outlined.OpenInNew
import androidx.compose.material.icons.outlined.PictureAsPdf
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.SendToMobile
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material.icons.outlined.Storage
import androidx.compose.material.icons.outlined.SwapHoriz
import androidx.compose.material.icons.outlined.Terminal
import androidx.compose.material.icons.outlined.Unarchive
import androidx.compose.material.icons.outlined.VideoFile
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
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
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableIntState
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.core.content.FileProvider
import com.faizan.fileforge.core.ArchiveEngine
import com.faizan.fileforge.core.IconCache
import com.faizan.fileforge.core.PrivilegedManager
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
import java.io.FileInputStream
import java.security.MessageDigest
import java.util.Locale

class DualPaneState(initialPath: String) {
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
    left: DualPaneState,
    right: DualPaneState,
    activePaneIdxState: MutableIntState,
    panesInitialized: MutableState<Boolean>,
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
    onOpenHex: (String) -> Unit,
    onAddBookmark: (String) -> Unit,
    onOpenArchive: (String) -> Unit,
    onOpenApk: (String) -> Unit,
    onOpenTerminal: (String) -> Unit,
    onRunScript: (String, AccessMode) -> Unit,
    onActiveDirChanged: (String) -> Unit,
    onToast: (String) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    fun curActivePane(): DualPaneState = if (activePaneIdxState.intValue == 0) left else right
    val activePaneIdx = activePaneIdxState.intValue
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
    var scriptItem by remember { mutableStateOf<Pair<FileItem, AccessMode>?>(null) }
    var syntaxResultDialog by remember { mutableStateOf<Pair<String, String>?>(null) }
    var propertyItem by remember { mutableStateOf<FileItem?>(null) }
    var toolItem by remember { mutableStateOf<FileItem?>(null) }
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
            if (curActivePane() === pane) {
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
            var result = StorageBackend.listDir(pane.path, pane.mode, showHidden)
            // Android 11-16 Scoped Storage blocks LOCAL access to /Android/data & /Android/obb.
            // Auto-elevate via Root first, then Shizuku so restricted folders open seamlessly.
            if (result.isFailure && pane.mode == AccessMode.LOCAL) {
                val errMsg = result.exceptionOrNull()?.message.orEmpty()
                val isRestricted = StorageBackend.isRestrictedAndroidPath(pane.path) ||
                    errMsg.contains("Access denied", ignoreCase = true) ||
                    errMsg.contains("Permission denied", ignoreCase = true)
                if (isRestricted) {
                    val hasRoot = withContext(Dispatchers.IO) { PrivilegedManager.checkRoot() }
                    if (hasRoot) {
                        val rootRes = StorageBackend.listDir(pane.path, AccessMode.ROOT, showHidden)
                        if (rootRes.isSuccess) {
                            pane.mode = AccessMode.ROOT
                            result = rootRes
                            onToast("Opened with Root")
                        }
                    } else if (PrivilegedManager.shizukuService != null) {
                        val shizRes = StorageBackend.listDir(pane.path, AccessMode.SHIZUKU, showHidden)
                        if (shizRes.isSuccess) {
                            pane.mode = AccessMode.SHIZUKU
                            result = shizRes
                            onToast("Opened with Shizuku")
                        }
                    }
                }
            }
            result
                .onSuccess {
                    pane.items = sortList(it)
                    pane.selected.clear()
                }
                .onFailure {
                    pane.items = emptyList()
                    pane.error = it.message ?: "Access denied"
                }
            pane.loading = false
            if (curActivePane() === pane) emitStats(pane)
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
        if (!panesInitialized.value) {
            panesInitialized.value = true
            reload(left)
            reload(right)
        } else {
            reload(left)
            reload(right)
        }
    }

    LaunchedEffect(navigateRequest) {
        val req = navigateRequest ?: return@LaunchedEffect
        val target = curActivePane()
        req.second?.let { target.mode = it }
        target.path = req.first
        reload(target)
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
            val ap = curActivePane()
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
                ap.selected.isNotEmpty() -> {
                    ap.selected.clear()
                    true
                }
                ap.backStack.isNotEmpty() -> {
                    val prev = ap.backStack.removeAt(ap.backStack.lastIndex)
                    ap.forwardStack.add(ap.path)
                    ap.path = prev
                    reload(ap)
                    true
                }
                ap.path != initialDir && ap.path != "/" -> {
                    val parent = File(ap.path).parent ?: "/"
                    if (parent != ap.path) {
                        navigateTo(ap, parent, recordHistory = false)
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
            item.extension in setOf("sh", "bash", "zsh") -> scriptItem = item to pane.mode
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
                    val srcMode = activePane.mode
                    val dstMode = otherPane.mode
                    scope.launch {
                        var ok = 0
                        var lastErr: String? = null
                        for (p in sel) {
                            val dst = "${otherPane.path.trimEnd('/')}/${p.substringAfterLast('/')}"
                            StorageBackend.copyBetween(p, dst, srcMode, dstMode)
                                .onSuccess { ok++ }
                                .onFailure { lastErr = it.message }
                        }
                        onToast(if (ok == sel.size) "Copied $ok/${sel.size} → other pane" else "Copied $ok/${sel.size}: ${lastErr.orEmpty()}")
                        reload(otherPane); activePane.selected.clear()
                    }
                }) { Icon(Icons.Outlined.ContentCopy, "Copy", modifier = Modifier.size(19.dp)) }
                IconButton(onClick = {
                    val sel = activePane.selected.toList()
                    val srcMode = activePane.mode
                    val dstMode = otherPane.mode
                    scope.launch {
                        var ok = 0
                        var lastErr: String? = null
                        for (p in sel) {
                            val dst = "${otherPane.path.trimEnd('/')}/${p.substringAfterLast('/')}"
                            StorageBackend.moveBetween(p, dst, srcMode, dstMode)
                                .onSuccess { ok++ }
                                .onFailure { lastErr = it.message }
                        }
                        onToast(if (ok == sel.size) "Moved $ok/${sel.size} → other pane" else "Moved $ok/${sel.size}: ${lastErr.orEmpty()}")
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
                onActivate = { activePaneIdxState.intValue = 0; emitStats(left) },
                onUp = {
                    val parent = File(left.path).parent ?: "/"
                    navigateTo(left, parent)
                },
                onRefresh = { reload(left) },
                onRetryWithMode = { m ->
                    activePaneIdxState.intValue = 0
                    if (m == AccessMode.SHIZUKU && PrivilegedManager.shizukuService == null) {
                        PrivilegedManager.requestShizukuPermission()
                        onToast("Grant Shizuku permission, then tap again")
                    } else {
                        left.mode = m
                        reload(left)
                    }
                },
                onItemClick = { activePaneIdxState.intValue = 0; emitStats(left); openItem(left, it) },
                onItemLongClick = { activePaneIdxState.intValue = 0; emitStats(left); dialogItem = it },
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
                onActivate = { activePaneIdxState.intValue = 1; emitStats(right) },
                onUp = {
                    val parent = File(right.path).parent ?: "/"
                    navigateTo(right, parent)
                },
                onRefresh = { reload(right) },
                onRetryWithMode = { m ->
                    activePaneIdxState.intValue = 1
                    if (m == AccessMode.SHIZUKU && PrivilegedManager.shizukuService == null) {
                        PrivilegedManager.requestShizukuPermission()
                        onToast("Grant Shizuku permission, then tap again")
                    } else {
                        right.mode = m
                        reload(right)
                    }
                },
                onItemClick = { activePaneIdxState.intValue = 1; emitStats(right); openItem(right, it) },
                onItemLongClick = { activePaneIdxState.intValue = 1; emitStats(right); dialogItem = it },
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
        val fileUri = remember(item.path) {
            runCatching {
                FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", File(item.path))
            }.getOrNull()
        }
        val mimeType = remember(item.extension) {
            MimeTypeMap.getSingleton().getMimeTypeFromExtension(item.extension) ?: "*/*"
        }

        Dialog(onDismissRequest = { dialogItem = null }) {
            Surface(
                color = if (isDarkTheme) DarkBar else LightBar,
                shape = RoundedCornerShape(18.dp),
                tonalElevation = 8.dp,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(Modifier.padding(vertical = 12.dp, horizontal = 8.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    ContextGridRow(
                        leftIcon = Icons.Outlined.ContentCopy, leftLabel = "Copy->",
                        onLeft = {
                            val dst = "${otherPane.path.trimEnd('/')}/${item.name}"
                            val srcMode = activePane.mode
                            val dstMode = otherPane.mode
                            dialogItem = null
                            scope.launch {
                                StorageBackend.copyBetween(item.path, dst, srcMode, dstMode)
                                    .onSuccess { onToast("Copied → ${otherPane.path}"); reload(otherPane) }
                                    .onFailure { onToast(it.message ?: "Copy failed") }
                            }
                        },
                        rightIcon = Icons.Outlined.ContentCut, rightLabel = "Move->",
                        onRight = {
                            val dst = "${otherPane.path.trimEnd('/')}/${item.name}"
                            val srcMode = activePane.mode
                            val dstMode = otherPane.mode
                            dialogItem = null
                            scope.launch {
                                StorageBackend.moveBetween(item.path, dst, srcMode, dstMode)
                                    .onSuccess { onToast("Moved → ${otherPane.path}"); reload(activePane); reload(otherPane) }
                                    .onFailure { onToast(it.message ?: "Move failed") }
                            }
                        }
                    )
                    ContextGridRow(
                        leftIcon = Icons.Outlined.Edit, leftLabel = "Rename",
                        onLeft = { showRename = item; dialogItem = null },
                        rightIcon = Icons.Outlined.Delete, rightLabel = "Delete", rightTint = AccentRose,
                        onRight = { showDeleteConfirm = listOf(item.path); dialogItem = null }
                    )
                    ContextGridRow(
                        leftIcon = Icons.Outlined.FolderZip, leftLabel = "Compress",
                        onLeft = { showZipDialog = listOf(item.path); dialogItem = null },
                        rightIcon = Icons.Outlined.Info, rightLabel = "Property",
                        onRight = { propertyItem = item; dialogItem = null }
                    )
                    ContextGridRow(
                        leftIcon = Icons.Outlined.SendToMobile, leftLabel = "Send to device",
                        onLeft = {
                            dialogItem = null
                            if (!item.isDirectory && fileUri != null) {
                                runCatching {
                                    val send = Intent(Intent.ACTION_SEND).apply {
                                        type = mimeType
                                        putExtra(Intent.EXTRA_STREAM, fileUri)
                                        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                                    }
                                    context.startActivity(Intent.createChooser(send, "Send to device"))
                                }.onFailure { onToast("Unable to send file") }
                            } else onToast("Select a local file to send")
                        },
                        rightIcon = Icons.Outlined.Share, rightLabel = "Share",
                        onRight = {
                            dialogItem = null
                            if (!item.isDirectory && fileUri != null) {
                                runCatching {
                                    val share = Intent(Intent.ACTION_SEND).apply {
                                        type = mimeType
                                        putExtra(Intent.EXTRA_STREAM, fileUri)
                                        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                                    }
                                    context.startActivity(Intent.createChooser(share, "Share ${item.name}"))
                                }.onFailure { onToast("Unable to share file") }
                            } else onToast("Select a local file to share")
                        }
                    )
                    ContextGridRow(
                        leftIcon = Icons.Outlined.OpenInNew, leftLabel = "Open with...",
                        onLeft = {
                            dialogItem = null
                            if (!item.isDirectory && fileUri != null) {
                                runCatching {
                                    val view = Intent(Intent.ACTION_VIEW).apply {
                                        setDataAndType(fileUri, mimeType)
                                        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                                    }
                                    context.startActivity(Intent.createChooser(view, "Open with"))
                                }.onFailure { onToast("No app can open this file") }
                            } else onToast("Pick a local file")
                        },
                        rightIcon = Icons.Outlined.DataObject, rightLabel = "Hex editor",
                        onRight = {
                            dialogItem = null
                            if (!item.isDirectory) onOpenHex(item.path)
                            else onToast("Hex editor requires a file")
                        }
                    )
                    ContextGridRow(
                        leftIcon = Icons.Outlined.Build, leftLabel = "tool",
                        onLeft = { toolItem = item; dialogItem = null },
                        rightIcon = Icons.Outlined.Description, rightLabel = "Edit the text",
                        onRight = {
                            dialogItem = null
                            if (!item.isDirectory) onOpenInEditor(item.path, activePane.mode)
                            else onToast("Select a file to edit")
                        }
                    )
                    ContextGridRow(
                        leftIcon = Icons.Outlined.BookmarkAdd, leftLabel = "Add to bookmarks",
                        onLeft = {
                            dialogItem = null
                            onAddBookmark(if (item.isDirectory) item.path else (File(item.path).parent ?: activePane.path))
                        },
                        rightIcon = Icons.Outlined.Unarchive, rightLabel = "Unzip to...",
                        onRight = {
                            dialogItem = null
                            if (!item.isDirectory && item.isArchive && activePane.mode == AccessMode.LOCAL) {
                                onOpenArchive(item.path)
                            } else {
                                onToast("Select a ZIP/TAR/7z/APK archive to unzip")
                            }
                        }
                    )
                }
            }
        }
    }

    scriptItem?.let { (item, paneMode) ->
        val prefs = remember { context.getSharedPreferences("fileforge_script_prefs", Context.MODE_PRIVATE) }
        var runAsRoot by remember { mutableStateOf(prefs.getBoolean("run_root", paneMode == AccessMode.ROOT)) }
        var checkBeforeRun by remember { mutableStateOf(prefs.getBoolean("check_syntax", false)) }
        var showSettingsMenu by remember { mutableStateOf(false) }

        val binDir = remember { File(context.filesDir, "usr/bin").absolutePath }
        val isElf by produceState(initialValue = false, key1 = item.path, key2 = paneMode) {
            value = StorageBackend.isElfBinary(item.path, paneMode)
        }

        Dialog(onDismissRequest = { scriptItem = null }) {
            Surface(
                color = if (isDarkTheme) DarkBar else LightBar,
                shape = RoundedCornerShape(18.dp),
                tonalElevation = 8.dp,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(Modifier.padding(horizontal = 22.dp, vertical = 20.dp)) {
                    Text(item.name, fontSize = 20.sp, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Spacer(Modifier.height(10.dp))
                    Text(
                        if (isElf) "ELF native executable detected — will run directly (chmod 755)"
                        else "Please select the action you want to take",
                        fontSize = 14.sp,
                        color = if (isElf) AccentEmerald else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(Modifier.height(12.dp))
                    Text(
                        "Note:\nAfter placing the executable file in this directory, you can directly type the file name in the terminal to execute it:\n$binDir",
                        fontSize = 13.sp,
                        lineHeight = 18.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(Modifier.height(20.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box {
                            TextButton(onClick = { showSettingsMenu = true }) {
                                Text("Setting", color = TopBarBlue, fontWeight = FontWeight.SemiBold)
                            }
                            DropdownMenu(
                                expanded = showSettingsMenu,
                                onDismissRequest = { showSettingsMenu = false },
                                containerColor = if (isDarkTheme) Color(0xFF232529) else LightBar,
                                modifier = Modifier.width(280.dp)
                            ) {
                                DropdownMenuItem(
                                    text = { Text("chmod 777 ...", fontSize = 14.5.sp) },
                                    onClick = {
                                        showSettingsMenu = false
                                        val chmodMode = if (runAsRoot) AccessMode.ROOT else paneMode
                                        scope.launch {
                                            StorageBackend.chmod(item.path, "777", chmodMode)
                                                .onSuccess { onToast("chmod 777 ${item.name} OK"); reload(activePane) }
                                                .onFailure { onToast(it.message ?: "chmod 777 failed") }
                                        }
                                    }
                                )
                                DropdownMenuItem(
                                    text = {
                                        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                                            Text("EXECUTE WITH ROOT PRIVILEGES", fontSize = 13.sp, modifier = Modifier.weight(1f))
                                            Checkbox(
                                                checked = runAsRoot,
                                                onCheckedChange = {
                                                    runAsRoot = it
                                                    prefs.edit().putBoolean("run_root", it).apply()
                                                }
                                            )
                                        }
                                    },
                                    onClick = {
                                        runAsRoot = !runAsRoot
                                        prefs.edit().putBoolean("run_root", runAsRoot).apply()
                                    }
                                )
                                DropdownMenuItem(
                                    text = {
                                        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                                            Text("Check syntax before running", fontSize = 13.5.sp, modifier = Modifier.weight(1f))
                                            Checkbox(
                                                checked = checkBeforeRun,
                                                onCheckedChange = {
                                                    checkBeforeRun = it
                                                    prefs.edit().putBoolean("check_syntax", it).apply()
                                                }
                                            )
                                        }
                                    },
                                    onClick = {
                                        checkBeforeRun = !checkBeforeRun
                                        prefs.edit().putBoolean("check_syntax", checkBeforeRun).apply()
                                    }
                                )
                                DropdownMenuItem(
                                    text = { Text("Check syntax now", fontSize = 14.5.sp) },
                                    onClick = {
                                        showSettingsMenu = false
                                        val checkMode = if (runAsRoot) AccessMode.ROOT else paneMode
                                        scope.launch {
                                            StorageBackend.checkScriptSyntax(item.path, checkMode)
                                                .onSuccess { syntaxResultDialog = item.name to it }
                                                .onFailure { syntaxResultDialog = item.name to (it.message ?: "Check failed") }
                                        }
                                    }
                                )
                            }
                        }
                        Spacer(Modifier.weight(1f))
                        TextButton(onClick = {
                            scriptItem = null
                            onOpenInEditor(item.path, paneMode)
                        }) {
                            Text("Edit", color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        TextButton(onClick = {
                            val execMode = if (runAsRoot) AccessMode.ROOT else paneMode
                            if (checkBeforeRun) {
                                scope.launch {
                                    StorageBackend.checkScriptSyntax(item.path, execMode)
                                        .onSuccess { msg ->
                                            if (msg == "Syntax OK") {
                                                scriptItem = null
                                                onRunScript(item.path, execMode)
                                            } else {
                                                syntaxResultDialog = item.name to msg
                                            }
                                        }
                                        .onFailure { syntaxResultDialog = item.name to (it.message ?: "Syntax check failed") }
                                }
                            } else {
                                scriptItem = null
                                onRunScript(item.path, execMode)
                            }
                        }) {
                            Text("Execute", color = TopBarBlue, fontWeight = FontWeight.SemiBold)
                        }
                    }
                }
            }
        }
    }

    syntaxResultDialog?.let { (fileName, resultMsg) ->
        AlertDialog(
            onDismissRequest = { syntaxResultDialog = null },
            title = { Text("Syntax Check — $fileName") },
            text = { Text(resultMsg, style = MaterialTheme.typography.bodySmall, fontFamily = FontFamily.Monospace) },
            confirmButton = { TextButton(onClick = { syntaxResultDialog = null }) { Text("OK") } }
        )
    }

    toolItem?.let { item ->
        AlertDialog(
            onDismissRequest = { toolItem = null },
            title = { Text("Tools — ${item.name}", maxLines = 1, overflow = TextOverflow.Ellipsis) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = {
                        if (activePane.selected.contains(item.path)) activePane.selected.remove(item.path)
                        else activePane.selected.add(item.path)
                        toolItem = null
                    }, modifier = Modifier.fillMaxWidth()) { Text("Toggle Multi-Select") }
                    OutlinedButton(onClick = { showChmod = item; toolItem = null }, modifier = Modifier.fillMaxWidth()) {
                        Icon(Icons.Outlined.Shield, null, Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp)); Text("Change Permissions (chmod)")
                    }
                    if (item.isApk && activePane.mode == AccessMode.LOCAL) {
                        OutlinedButton(onClick = { onOpenApk(item.path); toolItem = null }, modifier = Modifier.fillMaxWidth()) {
                            Icon(Icons.Outlined.Android, null, Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp)); Text("Inspect / Sign APK")
                        }
                    }
                    OutlinedButton(onClick = {
                        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                        cm.setPrimaryClip(ClipData.newPlainText("path", item.path))
                        onToast("Copied path")
                        toolItem = null
                    }, modifier = Modifier.fillMaxWidth()) { Text("Copy Full Path") }
                    OutlinedButton(onClick = { propertyItem = item; toolItem = null }, modifier = Modifier.fillMaxWidth()) {
                        Text("Checksums (MD5 / SHA-1 / SHA-256)")
                    }
                }
            },
            confirmButton = { TextButton(onClick = { toolItem = null }) { Text("Close") } }
        )
    }

    propertyItem?.let { item ->
        val hashes by produceState<Triple<String, String, String>?>(initialValue = null, key1 = item.path) {
            if (!item.isDirectory && activePane.mode == AccessMode.LOCAL) {
                value = withContext(Dispatchers.IO) {
                    runCatching {
                        val md5 = MessageDigest.getInstance("MD5")
                        val sha1 = MessageDigest.getInstance("SHA-1")
                        val sha256 = MessageDigest.getInstance("SHA-256")
                        FileInputStream(item.path).use { fis ->
                            val buf = ByteArray(16 * 1024)
                            while (true) {
                                val r = fis.read(buf)
                                if (r <= 0) break
                                md5.update(buf, 0, r); sha1.update(buf, 0, r); sha256.update(buf, 0, r)
                            }
                        }
                        fun hex(b: ByteArray) = b.joinToString("") { "%02x".format(it) }
                        Triple(hex(md5.digest()), hex(sha1.digest()), hex(sha256.digest()))
                    }.getOrNull()
                }
            }
        }
        AlertDialog(
            onDismissRequest = { propertyItem = null },
            title = { Text(item.name, maxLines = 1, overflow = TextOverflow.Ellipsis) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                    Text("Path: ${item.path}", style = MaterialTheme.typography.bodySmall, fontFamily = FontFamily.Monospace)
                    Text("Type: ${if (item.isDirectory) "Directory" else item.extension.uppercase(Locale.ROOT).ifEmpty { "File" }}", style = MaterialTheme.typography.bodySmall)
                    Text("Size: ${if (item.isDirectory) "-" else "${Formatters.size(item.size)} (${item.size} bytes)"}", style = MaterialTheme.typography.bodySmall)
                    Text("Permissions: ${item.permissions.ifEmpty { "-" }}", style = MaterialTheme.typography.bodySmall, fontFamily = FontFamily.Monospace)
                    Text("Modified: ${Formatters.date(item.lastModified)}", style = MaterialTheme.typography.bodySmall)
                    if (!item.isDirectory && activePane.mode == AccessMode.LOCAL) {
                        HorizontalDivider(Modifier.padding(vertical = 4.dp))
                        val h = hashes
                        if (h == null) Text("Computing MD5 / SHA-1 / SHA-256…", style = MaterialTheme.typography.bodySmall)
                        else {
                            Text("MD5: ${h.first}", style = MaterialTheme.typography.labelSmall, fontFamily = FontFamily.Monospace)
                            Text("SHA-1: ${h.second}", style = MaterialTheme.typography.labelSmall, fontFamily = FontFamily.Monospace)
                            Text("SHA-256: ${h.third}", style = MaterialTheme.typography.labelSmall, fontFamily = FontFamily.Monospace)
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    showChmod = item
                    propertyItem = null
                }) { Text("chmod") }
            },
            dismissButton = { TextButton(onClick = { propertyItem = null }) { Text("Close") } }
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SidePane(
    pane: DualPaneState,
    isActive: Boolean,
    filterQuery: String,
    onActivate: () -> Unit,
    onUp: () -> Unit,
    onRefresh: () -> Unit,
    onRetryWithMode: (AccessMode) -> Unit,
    onItemClick: (FileItem) -> Unit,
    onItemLongClick: (FileItem) -> Unit,
    modifier: Modifier = Modifier
) {
    val visibleItems = remember(pane.items, filterQuery) {
        if (filterQuery.isBlank()) pane.items
        else pane.items.filter { it.name.contains(filterQuery, ignoreCase = true) }
    }

    val latestIsActive by rememberUpdatedState(isActive)
    val latestOnActivate by rememberUpdatedState(onActivate)
    // Zero-overhead passive touch listener: marks the touched panel as active immediately
    // WITHOUT intercepting clicks or adding any scroll delay!
    Column(
        modifier = modifier.pointerInput(Unit) {
            awaitEachGesture {
                awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                if (!latestIsActive) latestOnActivate()
            }
        }
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(2.dp)
                .background(if (isActive) TopBarBlue else Color.Transparent)
        )
        PullToRefreshBox(
            isRefreshing = pane.loading,
            onRefresh = { onActivate(); onRefresh() },
            modifier = Modifier.weight(1f).fillMaxWidth()
        ) {
            pane.error?.let { err ->
                Column(
                    Modifier.fillMaxSize().clickable(onClick = onActivate)
                ) {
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
                    Column(
                        Modifier
                            .fillMaxWidth()
                            .weight(1f)
                            .padding(horizontal = 10.dp),
                        verticalArrangement = Arrangement.Center,
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text(err, color = AccentRose, style = MaterialTheme.typography.bodySmall)
                        Spacer(Modifier.height(10.dp))
                        OutlinedButton(
                            onClick = { onRetryWithMode(AccessMode.ROOT) },
                            modifier = Modifier.fillMaxWidth()
                        ) { Text("Open with Root", fontSize = 12.sp, maxLines = 1) }
                        Spacer(Modifier.height(6.dp))
                        OutlinedButton(
                            onClick = { onRetryWithMode(AccessMode.SHIZUKU) },
                            modifier = Modifier.fillMaxWidth()
                        ) { Text("Open with Shizuku", fontSize = 12.sp, maxLines = 1) }
                    }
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
private fun ContextGridRow(
    leftIcon: androidx.compose.ui.graphics.vector.ImageVector,
    leftLabel: String,
    onLeft: () -> Unit,
    rightIcon: androidx.compose.ui.graphics.vector.ImageVector,
    rightLabel: String,
    rightTint: Color? = null,
    onRight: () -> Unit
) {
    Row(Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .weight(1f)
                .clickable(onClick = onLeft)
                .padding(horizontal = 14.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(leftIcon, null, tint = MaterialTheme.colorScheme.onSurface, modifier = Modifier.size(21.dp))
            Spacer(Modifier.width(12.dp))
            Text(leftLabel, fontSize = 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        Row(
            modifier = Modifier
                .weight(1f)
                .clickable(onClick = onRight)
                .padding(horizontal = 14.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(rightIcon, null, tint = rightTint ?: MaterialTheme.colorScheme.onSurface, modifier = Modifier.size(21.dp))
            Spacer(Modifier.width(12.dp))
            Text(rightLabel, fontSize = 14.sp, color = rightTint ?: MaterialTheme.colorScheme.onSurface, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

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
