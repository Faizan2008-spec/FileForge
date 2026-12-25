package com.faizan.fileforge.ui

import android.os.Environment
import android.os.StatFs
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.ExitToApp
import androidx.compose.material.icons.automirrored.outlined.Sort
import androidx.compose.material.icons.filled.Android
import androidx.compose.material.icons.filled.Apps
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.Cloud
import androidx.compose.material.icons.filled.Code
import androidx.compose.material.icons.filled.DarkMode
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.FolderZip
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.LightMode
import androidx.compose.material.icons.filled.Memory
import androidx.compose.material.icons.filled.PhoneAndroid
import androidx.compose.material.icons.filled.PieChart
import androidx.compose.material.icons.filled.SdStorage
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Terminal
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.BookmarkAdd
import androidx.compose.material.icons.outlined.CheckBox
import androidx.compose.material.icons.outlined.CheckBoxOutlineBlank
import androidx.compose.material.icons.outlined.FilterList
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Menu
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.material.icons.outlined.PieChart
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.SelectAll
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Terminal
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material3.DrawerValue
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalDrawerSheet
import androidx.compose.material3.ModalNavigationDrawer
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.rememberDrawerState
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.faizan.fileforge.R
import com.faizan.fileforge.core.BookmarkStore
import com.faizan.fileforge.core.PrivilegedManager
import com.faizan.fileforge.model.AccessMode
import com.faizan.fileforge.model.Bookmark
import com.faizan.fileforge.model.Formatters
import com.faizan.fileforge.ui.theme.DarkBar
import com.faizan.fileforge.ui.theme.DarkDrawer
import com.faizan.fileforge.ui.theme.DrawerHeaderNavy
import com.faizan.fileforge.ui.theme.DrawerIconTile
import com.faizan.fileforge.ui.theme.FolderBlue
import com.faizan.fileforge.ui.theme.LightBar
import com.faizan.fileforge.ui.theme.LightDrawer
import com.faizan.fileforge.ui.theme.TopBarBlue
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.util.Locale

enum class AppPage(val title: String) {
    FILES("Files"),
    EDITOR("Text Editor"),
    HEX("Hex Editor"),
    APK("APK Inspector & Signer"),
    ARCHIVE("Archive Manager"),
    NETWORK("Network Storage"),
    TERMINAL("Terminal Emulator"),
    DEVICE("Device & Battery"),
    APPS("App Management"),
    STORAGE("Storage Analysis"),
    HISTORY("History Tasks"),
    SETTINGS("Settings")
}

data class TopBarStats(
    val path: String = "",
    val folderCount: Int = 0,
    val fileCount: Int = 0,
    val diskUsedBytes: Long = 0L,
    val diskTotalBytes: Long = 0L,
    val writable: Boolean = true,
    val mode: AccessMode = AccessMode.LOCAL
)

@Composable
fun AppRoot(
    isDarkTheme: Boolean,
    onToggleTheme: () -> Unit,
    onRequestStoragePermission: () -> Unit,
    hasStoragePermission: () -> Boolean,
    onExitApp: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val snackbar = remember { SnackbarHostState() }
    val drawerState = rememberDrawerState(DrawerValue.Closed)
    val bookmarkStore = remember { BookmarkStore(context) }

    val defaultHome = remember { bookmarkStore.launchHome() }
    val extStorage = remember { Environment.getExternalStorageDirectory().absolutePath }

    // Hoisted dual-pane state so both panels and last-touched side ALWAYS survive page navigation!
    val leftPane = remember { DualPaneState(defaultHome) }
    val rightPane = remember { DualPaneState(defaultHome) }
    val activePaneIdxState = remember { mutableIntStateOf(0) }
    val panesInitialized = remember { mutableStateOf(false) }

    var currentPage by remember { mutableStateOf(AppPage.FILES) }
    val pageHistory = remember { mutableStateListOf<AppPage>() }
    var lastBackPressMs by remember { mutableStateOf(0L) }
    var filesBackHandle by remember { mutableStateOf<(() -> Boolean)?>(null) }
    var networkBackHandle by remember { mutableStateOf<(() -> Boolean)?>(null) }
    var appsBackHandle by remember { mutableStateOf<(() -> Boolean)?>(null) }
    var appDetailsOverlay by remember { mutableStateOf<(@Composable () -> Unit)?>(null) }
    var appsSearchSeq by remember { mutableIntStateOf(0) }
    var appsRefreshSeq by remember { mutableIntStateOf(0) }

    fun openPage(page: AppPage) {
        if (currentPage != page) {
            pageHistory.add(currentPage)
            if (pageHistory.size > 30) pageHistory.removeAt(0)
            currentPage = page
        }
    }

    fun navigateBackPage(): Boolean {
        return if (pageHistory.isNotEmpty()) {
            currentPage = pageHistory.removeAt(pageHistory.lastIndex)
            true
        } else if (currentPage != AppPage.FILES) {
            currentPage = AppPage.FILES
            true
        } else {
            false
        }
    }
    var topStats by remember { mutableStateOf(TopBarStats(path = defaultHome)) }
    var showMenu by remember { mutableStateOf(false) }

    var bookmarks by remember { mutableStateOf(bookmarkStore.load()) }
    var showHidden by remember { mutableStateOf(bookmarkStore.showHidden()) }
    var storageExpanded by remember { mutableStateOf(true) }
    var bookmarksExpanded by remember { mutableStateOf(false) }
    var toolsExpanded by remember { mutableStateOf(true) }
    var globalExpanded by remember { mutableStateOf(true) }

    // Cross-screen targets
    var editorTarget by remember { mutableStateOf<Pair<String, AccessMode>?>(null) }
    var hexTarget by remember { mutableStateOf<String?>(null) }
    var archiveTarget by remember { mutableStateOf<String?>(null) }
    var apkTarget by remember { mutableStateOf<String?>(null) }
    var terminalCwd by remember { mutableStateOf(defaultHome) }
    var terminalAutoRun by remember { mutableStateOf<Triple<String, AccessMode, Int>?>(null) }
    var termRunSeq by remember { mutableIntStateOf(0) }
    var activeLocalDir by remember { mutableStateOf(defaultHome) }
    var navigateRequest by remember { mutableStateOf<Triple<String, AccessMode?, Int>?>(null) }
    var navSeq by remember { mutableIntStateOf(0) }

    // File screen commands triggered from overflow menu
    var searchToggleSeq by remember { mutableIntStateOf(0) }
    var filterToggleSeq by remember { mutableIntStateOf(0) }
    var selectAllSeq by remember { mutableIntStateOf(0) }
    var sortDialogSeq by remember { mutableIntStateOf(0) }
    var historyLog = remember { mutableStateListOf<String>() }

    val shizukuReady by PrivilegedManager.shizukuReady.collectAsState()

    fun toast(msg: String) {
        historyLog.add(0, msg)
        if (historyLog.size > 100) historyLog.removeAt(historyLog.lastIndex)
        scope.launch { snackbar.showSnackbar(msg) }
    }

    fun jumpPane(path: String, mode: AccessMode? = null) {
        val target = if (activePaneIdxState.intValue == 0) leftPane else rightPane
        if (mode != null) target.mode = mode
        if (target.path != path) {
            target.backStack.add(target.path)
            if (target.backStack.size > 40) target.backStack.removeAt(0)
            target.forwardStack.clear()
        }
        target.path = path
        navSeq++
        navigateRequest = Triple(path, mode, navSeq)
        pageHistory.clear()
        currentPage = AppPage.FILES
        scope.launch { drawerState.close() }
    }

    BackHandler(enabled = true) {
        if (drawerState.isOpen) {
            scope.launch { drawerState.close() }
            return@BackHandler
        }
        if (showMenu) {
            showMenu = false
            return@BackHandler
        }
        if (currentPage == AppPage.NETWORK && (networkBackHandle?.invoke() == true)) {
            return@BackHandler
        }
        if (currentPage == AppPage.APPS && (appsBackHandle?.invoke() == true)) {
            return@BackHandler
        }
        if (currentPage != AppPage.FILES) {
            navigateBackPage()
            return@BackHandler
        }
        // On FILES screen: let FilesScreen handle selection / search / filter / folder history
        if (filesBackHandle?.invoke() == true) {
            return@BackHandler
        }
        val now = System.currentTimeMillis()
        if (now - lastBackPressMs < 2000L) {
            onExitApp()
        } else {
            lastBackPressMs = now
            toast("Press back again to exit")
        }
    }

    var rootStat by remember { mutableStateOf(0L to 1L) }
    var internalStat by remember { mutableStateOf(0L to 1L) }
    LaunchedEffect(Unit) {
        val (rs, ins) = withContext(Dispatchers.IO) {
            val r = runCatching {
                val s = StatFs("/")
                (s.totalBytes - s.availableBytes) to s.totalBytes
            }.getOrDefault(0L to 1L)
            val i = runCatching {
                val s = StatFs(Environment.getDataDirectory().path)
                (s.totalBytes - s.availableBytes) to s.totalBytes
            }.getOrDefault(0L to 1L)
            r to i
        }
        rootStat = rs
        internalStat = ins
    }

    val drawerBg = if (isDarkTheme) DarkDrawer else LightDrawer
    val barBg = if (isDarkTheme) DarkBar else LightBar

    Box(Modifier.fillMaxSize()) {
    ModalNavigationDrawer(
        drawerState = drawerState,
        gesturesEnabled = currentPage == AppPage.FILES,
        drawerContent = {
            ModalDrawerSheet(
                drawerContainerColor = drawerBg,
                drawerContentColor = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.width(305.dp)
            ) {
                Column(
                    Modifier
                        .fillMaxHeight()
                        .verticalScroll(rememberScrollState())
                ) {
                    // Drawer header (deep navy-blue, matching screenshot)
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(DrawerHeaderNavy)
                            .statusBarsPadding()
                            .padding(horizontal = 16.dp, vertical = 18.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Image(
                                painter = painterResource(R.drawable.app_logo),
                                contentDescription = "Candy Crush Saga logo",
                                contentScale = ContentScale.Crop,
                                modifier = Modifier
                                    .size(44.dp)
                                    .clip(RoundedCornerShape(10.dp))
                            )
                            Spacer(Modifier.width(12.dp))
                            Column(Modifier.weight(1f)) {
                                Text(
                                    "Candy Crush Saga",
                                    color = Color.White,
                                    fontSize = 15.sp,
                                    fontWeight = FontWeight.Medium,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    "•Created by Strange",
                                    color = Color(0xFFB3D1F2),
                                    fontSize = 11.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            Box(
                                modifier = Modifier
                                    .size(34.dp)
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(Color.White.copy(alpha = 0.14f))
                                    .clickable {
                                        openPage(AppPage.NETWORK)
                                        scope.launch { drawerState.close() }
                                    },
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(Icons.Outlined.Add, "Add Server", tint = Color.White, modifier = Modifier.size(20.dp))
                            }
                            Spacer(Modifier.width(8.dp))
                            Box(
                                modifier = Modifier
                                    .size(34.dp)
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(Color.White.copy(alpha = 0.14f))
                                    .clickable { onToggleTheme() },
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    if (isDarkTheme) Icons.Filled.LightMode else Icons.Filled.DarkMode,
                                    "Toggle Theme",
                                    tint = Color.White,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    }

                    // Storage section
                    DrawerSectionHeader(
                        title = "",
                        expanded = storageExpanded,
                        onToggle = { storageExpanded = !storageExpanded }
                    )
                    AnimatedVisibility(storageExpanded) {
                        Column {
                            DrawerStorageRow(
                                icon = Icons.Filled.PhoneAndroid,
                                title = "Root directory",
                                used = rootStat.first,
                                total = rootStat.second,
                                isDark = isDarkTheme,
                                onClick = { jumpPane("/", AccessMode.ROOT) }
                            )
                            DrawerStorageRow(
                                icon = Icons.Filled.SdStorage,
                                title = "Internal storage",
                                used = internalStat.first,
                                total = internalStat.second,
                                isDark = isDarkTheme,
                                onClick = { jumpPane(extStorage, AccessMode.LOCAL) }
                            )
                        }
                    }

                    // Bookmarks section
                    DrawerSectionHeader(
                        title = "Bookmarks",
                        expanded = bookmarksExpanded,
                        onToggle = { bookmarksExpanded = !bookmarksExpanded }
                    )
                    AnimatedVisibility(bookmarksExpanded) {
                        Column {
                            bookmarks.forEach { bm ->
                                DrawerItemRow(
                                    icon = Icons.Filled.Bookmark,
                                    label = bm.label,
                                    subtitle = bm.path,
                                    isDark = isDarkTheme,
                                    onClick = {
                                        val mode = if (bm.path == "/" || bm.path.startsWith("/data")) AccessMode.ROOT else AccessMode.LOCAL
                                        jumpPane(bm.path, mode)
                                    }
                                )
                            }
                        }
                    }

                    // Tools section
                    DrawerSectionHeader(
                        title = "tool",
                        expanded = toolsExpanded,
                        onToggle = { toolsExpanded = !toolsExpanded }
                    )
                    AnimatedVisibility(toolsExpanded) {
                        Column {
                            DrawerItemRow(Icons.Filled.Apps, "App Management", isDark = isDarkTheme) {
                                openPage(AppPage.APPS); scope.launch { drawerState.close() }
                            }
                            DrawerItemRow(Icons.Filled.PieChart, "Storage analysis", isDark = isDarkTheme) {
                                openPage(AppPage.STORAGE); scope.launch { drawerState.close() }
                            }
                            DrawerItemRow(Icons.Filled.Security, "APK Inspector & Signer", isDark = isDarkTheme) {
                                openPage(AppPage.APK); scope.launch { drawerState.close() }
                            }
                            DrawerItemRow(Icons.Filled.FolderZip, "Archive Manager", isDark = isDarkTheme) {
                                openPage(AppPage.ARCHIVE); scope.launch { drawerState.close() }
                            }
                            DrawerItemRow(Icons.Filled.Cloud, "Network / FTP / SFTP / SMB", isDark = isDarkTheme) {
                                openPage(AppPage.NETWORK); scope.launch { drawerState.close() }
                            }
                            DrawerItemRow(Icons.Filled.Terminal, "Terminal emulator", isDark = isDarkTheme) {
                                terminalCwd = topStats.path.ifEmpty { extStorage }
                                openPage(AppPage.TERMINAL); scope.launch { drawerState.close() }
                            }
                            DrawerItemRow(Icons.Filled.Description, "Text editor", isDark = isDarkTheme) {
                                openPage(AppPage.EDITOR); scope.launch { drawerState.close() }
                            }
                            DrawerItemRow(Icons.Filled.Memory, "Device & Battery", isDark = isDarkTheme) {
                                openPage(AppPage.DEVICE); scope.launch { drawerState.close() }
                            }
                            DrawerItemRow(Icons.Filled.DeleteOutline, "Recycle Bin", isDark = isDarkTheme) {
                                val trash = File(extStorage, ".fileforge_trash").apply { mkdirs() }
                                jumpPane(trash.absolutePath, AccessMode.LOCAL)
                            }
                        }
                    }

                    // Global section
                    DrawerSectionHeader(
                        title = "Global",
                        expanded = globalExpanded,
                        onToggle = { globalExpanded = !globalExpanded }
                    )
                    AnimatedVisibility(globalExpanded) {
                        Column(Modifier.navigationBarsPadding()) {
                            DrawerItemRow(Icons.Filled.History, "History Tasks", isDark = isDarkTheme) {
                                openPage(AppPage.HISTORY); scope.launch { drawerState.close() }
                            }
                            DrawerItemRow(Icons.Filled.Settings, "Setting", isDark = isDarkTheme) {
                                openPage(AppPage.SETTINGS); scope.launch { drawerState.close() }
                            }
                        }
                    }
                    Spacer(Modifier.height(16.dp))
                }
            }
        }
    ) {
        Scaffold(
            containerColor = if (currentPage == AppPage.TERMINAL) Color.Black else MaterialTheme.colorScheme.background,
            topBar = {
                if (currentPage != AppPage.TERMINAL) {
                // Bright #3A95F2 signature blue top bar
                Surface(
                    color = TopBarBlue,
                    shadowElevation = 3.dp,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .statusBarsPadding()
                            .height(58.dp)
                            .padding(horizontal = 4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        if (currentPage == AppPage.FILES) {
                            IconButton(onClick = { scope.launch { drawerState.open() } }) {
                                Icon(Icons.Outlined.Menu, "Menu", tint = Color.White)
                            }
                        } else {
                            IconButton(onClick = { navigateBackPage() }) {
                                Icon(Icons.AutoMirrored.Outlined.ArrowBack, "Back", tint = Color.White)
                            }
                        }

                        Column(Modifier.weight(1f).padding(horizontal = 4.dp)) {
                            if (currentPage == AppPage.FILES) {
                                Text(
                                    text = topStats.path.ifEmpty { extStorage },
                                    color = Color.White,
                                    fontSize = 16.5.sp,
                                    fontWeight = FontWeight.Medium,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                val diskStr = if (topStats.diskTotalBytes > 0) {
                                    "Disk: ${compactGb(topStats.diskUsedBytes)}/${compactGb(topStats.diskTotalBytes)}"
                                } else ""
                                val rwStr = if (topStats.writable) "ReadableW." else "ReadOnly"
                                Text(
                                    text = "Folder: ${topStats.folderCount}  File: ${topStats.fileCount}  $diskStr  $rwStr",
                                    color = Color.White.copy(alpha = 0.88f),
                                    fontSize = 10.5.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            } else {
                                Text(
                                    text = currentPage.title,
                                    color = Color.White,
                                    fontSize = 17.sp,
                                    fontWeight = FontWeight.Medium
                                )
                            }
                        }

                        if (currentPage == AppPage.APPS) {
                            IconButton(onClick = { appsSearchSeq++ }) {
                                Icon(Icons.Outlined.Search, "Search Apps", tint = Color.White)
                            }
                            IconButton(onClick = { appsRefreshSeq++ }) {
                                Icon(Icons.Outlined.MoreVert, "Refresh Apps", tint = Color.White)
                            }
                        } else if (currentPage == AppPage.FILES) {
                            Box {
                                IconButton(onClick = { showMenu = true }) {
                                    Icon(Icons.Outlined.MoreVert, "More", tint = Color.White)
                                }
                                DropdownMenu(
                                    expanded = showMenu,
                                    onDismissRequest = { showMenu = false },
                                    containerColor = barBg,
                                    modifier = Modifier.width(235.dp)
                                ) {
                                    MenuRow(Icons.Outlined.Search, "Search") {
                                        showMenu = false; searchToggleSeq++
                                    }
                                    MenuRow(Icons.Outlined.SelectAll, "Select all") {
                                        showMenu = false; selectAllSeq++
                                    }
                                    MenuRow(Icons.AutoMirrored.Outlined.Sort, "Sort") {
                                        showMenu = false; sortDialogSeq++
                                    }
                                    MenuRow(Icons.Outlined.Terminal, "Open Terminal") {
                                        showMenu = false
                                        terminalCwd = topStats.path.ifEmpty { extStorage }
                                        openPage(AppPage.TERMINAL)
                                    }
                                    MenuRow(Icons.Outlined.PieChart, "Storage analysis") {
                                        showMenu = false
                                        openPage(AppPage.STORAGE)
                                    }
                                    DropdownMenuItem(
                                        text = {
                                            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                                                Text("Hide files", modifier = Modifier.weight(1f), fontSize = 14.5.sp)
                                                Icon(
                                                    if (!showHidden) Icons.Outlined.CheckBox else Icons.Outlined.CheckBoxOutlineBlank,
                                                    null,
                                                    tint = if (!showHidden) TopBarBlue else MaterialTheme.colorScheme.onSurfaceVariant,
                                                    modifier = Modifier.size(20.dp)
                                                )
                                            }
                                        },
                                        leadingIcon = { Icon(Icons.Outlined.Visibility, null, tint = MaterialTheme.colorScheme.onSurfaceVariant) },
                                        onClick = {
                                            showHidden = !showHidden
                                            bookmarkStore.setShowHidden(showHidden)
                                            showMenu = false
                                        }
                                    )
                                    MenuRow(Icons.Outlined.FilterList, "Filter") {
                                        showMenu = false; filterToggleSeq++
                                    }
                                    MenuRow(Icons.Outlined.BookmarkAdd, "Add to bookmarks") {
                                        showMenu = false
                                        val p = topStats.path
                                        val lbl = p.substringAfterLast('/').ifEmpty { "/" }
                                        bookmarkStore.add(Bookmark(lbl, p))
                                        bookmarks = bookmarkStore.load()
                                        toast("Bookmarked $lbl")
                                    }
                                    MenuRow(Icons.Outlined.Home, "Set as Launch Home") {
                                        showMenu = false
                                        bookmarkStore.setLaunchHome(topStats.path)
                                        toast("Launch home set → ${topStats.path}")
                                    }
                                    MenuRow(Icons.Outlined.Settings, "Setting") {
                                        showMenu = false
                                        openPage(AppPage.SETTINGS)
                                    }
                                    MenuRow(Icons.AutoMirrored.Outlined.ExitToApp, "Exit") {
                                        showMenu = false
                                        onExitApp()
                                    }
                                }
                            }
                        }
                    }
                }
                }
            }
        ) { padding ->
            Box(
                modifier = if (currentPage == AppPage.TERMINAL) {
                    Modifier.fillMaxSize()
                } else {
                    Modifier
                        .fillMaxSize()
                        .padding(padding)
                }
            ) {
                when (currentPage) {
                    AppPage.FILES -> FilesScreen(
                        left = leftPane,
                        right = rightPane,
                        activePaneIdxState = activePaneIdxState,
                        panesInitialized = panesInitialized,
                        initialDir = defaultHome,
                        showHidden = showHidden,
                        isDarkTheme = isDarkTheme,
                        navigateRequest = navigateRequest,
                        searchToggleSeq = searchToggleSeq,
                        filterToggleSeq = filterToggleSeq,
                        selectAllSeq = selectAllSeq,
                        sortDialogSeq = sortDialogSeq,
                        hasStoragePermission = hasStoragePermission,
                        onRequestStoragePermission = onRequestStoragePermission,
                        onStatsChanged = { topStats = it },
                        onRegisterBackHandler = { filesBackHandle = it },
                        onOpenInEditor = { path, mode ->
                            editorTarget = path to mode
                            openPage(AppPage.EDITOR)
                        },
                        onOpenHex = { path ->
                            hexTarget = path
                            openPage(AppPage.HEX)
                        },
                        onAddBookmark = { path ->
                            val lbl = path.substringAfterLast('/').ifEmpty { "/" }
                            bookmarkStore.add(Bookmark(lbl, path))
                            bookmarks = bookmarkStore.load()
                            toast("Bookmarked $lbl")
                        },
                        onOpenArchive = { path ->
                            archiveTarget = path
                            openPage(AppPage.ARCHIVE)
                        },
                        onOpenApk = { path ->
                            apkTarget = path
                            openPage(AppPage.APK)
                        },
                        onOpenTerminal = { dir ->
                            terminalCwd = dir
                            openPage(AppPage.TERMINAL)
                        },
                        onRunScript = { scriptPath, runMode ->
                            val parent = File(scriptPath).parent ?: "/"
                            val qPath = "'" + scriptPath.replace("'", "'\\''") + "'"
                            scope.launch {
                                val isElf = com.faizan.fileforge.core.StorageBackend.isElfBinary(scriptPath, runMode)
                                val cmd = if (isElf) "chmod 755 $qPath && $qPath" else "sh $qPath"
                                terminalCwd = parent
                                termRunSeq++
                                terminalAutoRun = Triple(cmd, runMode, termRunSeq)
                                openPage(AppPage.TERMINAL)
                            }
                        },
                        onActiveDirChanged = { activeLocalDir = it },
                        onToast = ::toast
                    )

                    AppPage.EDITOR -> EditorScreen(
                        target = editorTarget,
                        onPickNew = { currentPage = AppPage.FILES },
                        onRunScript = { scriptPath, runMode ->
                            val parent = File(scriptPath).parent ?: "/"
                            val qPath = "'" + scriptPath.replace("'", "'\\''") + "'"
                            scope.launch {
                                val isElf = com.faizan.fileforge.core.StorageBackend.isElfBinary(scriptPath, runMode)
                                val cmd = if (isElf) "chmod 755 $qPath && $qPath" else "sh $qPath"
                                terminalCwd = parent
                                termRunSeq++
                                terminalAutoRun = Triple(cmd, runMode, termRunSeq)
                                openPage(AppPage.TERMINAL)
                            }
                        },
                        onToast = ::toast
                    )

                    AppPage.HEX -> HexEditorScreen(
                        filePath = hexTarget,
                        onToast = ::toast
                    )

                    AppPage.APK -> ApkScreen(
                        apkPath = apkTarget,
                        onSelectPath = { apkTarget = it },
                        onOpenInEditor = { },
                        onBrowseFiles = { currentPage = AppPage.FILES },
                        onToast = ::toast
                    )

                    AppPage.ARCHIVE -> ArchiveScreen(
                        archivePath = archiveTarget,
                        defaultExtractDir = activeLocalDir,
                        onSelectArchive = { archiveTarget = it },
                        onBrowseFiles = { currentPage = AppPage.FILES },
                        onToast = ::toast
                    )

                    AppPage.NETWORK -> NetworkScreen(
                        localDownloadDir = activeLocalDir,
                        onRegisterBackHandler = { networkBackHandle = it },
                        onToast = ::toast
                    )

                    AppPage.TERMINAL -> TerminalScreen(
                        initialCwd = terminalCwd,
                        autoRunCommand = terminalAutoRun,
                        onExitTerminal = { navigateBackPage() },
                        onToast = ::toast
                    )

                    AppPage.DEVICE -> DeviceScreen(onToast = ::toast)

                    AppPage.APPS -> AppManagerScreen(
                        searchToggleSeq = appsSearchSeq,
                        refreshSeq = appsRefreshSeq,
                        onRegisterBackHandler = { appsBackHandle = it },
                        onOverlayChanged = { appDetailsOverlay = it },
                        onInspectApk = { path ->
                            apkTarget = path
                            openPage(AppPage.APK)
                        },
                        onOpenDir = { path, mode ->
                            jumpPane(path, mode)
                        },
                        onToast = ::toast
                    )

                    AppPage.STORAGE -> StorageAnalysisScreen(
                        rootPath = activeLocalDir,
                        onOpenDir = { dir -> jumpPane(dir, AccessMode.LOCAL) }
                    )

                    AppPage.HISTORY -> {
                        if (historyLog.isEmpty()) {
                            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                Text("No tasks recorded in this session yet.", style = MaterialTheme.typography.bodySmall)
                            }
                        } else {
                            LazyColumn(Modifier.fillMaxSize().padding(12.dp)) {
                                items(historyLog) { entry ->
                                    Text(entry, style = MaterialTheme.typography.bodySmall, fontFamily = FontFamily.Monospace, modifier = Modifier.padding(vertical = 6.dp))
                                    HorizontalDivider(thickness = 0.5.dp, color = MaterialTheme.colorScheme.outline.copy(alpha = 0.4f))
                                }
                            }
                        }
                    }

                    AppPage.SETTINGS -> SettingsView(
                        isDark = isDarkTheme,
                        showHidden = showHidden,
                        launchHome = bookmarkStore.launchHome(),
                        shizukuReady = shizukuReady,
                        onToggleDark = onToggleTheme,
                        onToggleHidden = {
                            showHidden = !showHidden
                            bookmarkStore.setShowHidden(showHidden)
                        },
                        onSelectMode = { mode ->
                            if (mode == AccessMode.SHIZUKU) PrivilegedManager.requestShizukuPermission()
                            jumpPane(topStats.path.ifEmpty { extStorage }, mode)
                        }
                    )
                }
            }
        }
    }

    appDetailsOverlay?.invoke()

    SnackbarHost(
        hostState = snackbar,
        modifier = Modifier
            .align(Alignment.BottomCenter)
            .navigationBarsPadding()
            .padding(horizontal = 12.dp)
            .padding(bottom = if (appDetailsOverlay != null) 78.dp else 8.dp)
    )
    }
}

@Composable
private fun DrawerSectionHeader(
    title: String,
    expanded: Boolean,
    onToggle: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onToggle() }
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .width(3.dp)
                .height(15.dp)
                .clip(RoundedCornerShape(2.dp))
                .background(TopBarBlue)
        )
        Spacer(Modifier.width(10.dp))
        Text(
            title,
            fontSize = 13.5.sp,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier.weight(1f)
        )
        Icon(
            if (expanded) Icons.Filled.KeyboardArrowUp else Icons.Filled.KeyboardArrowDown,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(20.dp)
        )
    }
}

@Composable
private fun DrawerStorageRow(
    icon: ImageVector,
    title: String,
    used: Long,
    total: Long,
    isDark: Boolean,
    onClick: () -> Unit
) {
    val pct = if (total > 0) (used.toFloat() / total.toFloat()).coerceIn(0f, 1f) else 0f
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onClick() }
            .padding(horizontal = 16.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(36.dp)
                .clip(RoundedCornerShape(9.dp))
                .background(if (isDark) DrawerIconTile else Color(0xFFDCEEFF)),
            contentAlignment = Alignment.Center
        ) {
            Icon(icon, null, tint = FolderBlue, modifier = Modifier.size(20.dp))
        }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Text(title, fontSize = 14.sp, fontWeight = FontWeight.Normal)
            Row(verticalAlignment = Alignment.CenterVertically) {
                LinearProgressIndicator(
                    progress = { pct },
                    color = TopBarBlue,
                    trackColor = MaterialTheme.colorScheme.outline,
                    modifier = Modifier.weight(1f).height(4.dp).clip(RoundedCornerShape(2.dp))
                )
                Spacer(Modifier.width(8.dp))
                Text("${(pct * 100).toInt()}%", color = TopBarBlue, fontSize = 11.sp)
            }
            Text(
                "${compactGb(used)}B used, ${compactGb((total - used).coerceAtLeast(0))}B available",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun DrawerItemRow(
    icon: ImageVector,
    label: String,
    subtitle: String? = null,
    isDark: Boolean,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onClick() }
            .padding(horizontal = 16.dp, vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(34.dp)
                .clip(RoundedCornerShape(9.dp))
                .background(if (isDark) DrawerIconTile else Color(0xFFDCEEFF)),
            contentAlignment = Alignment.Center
        ) {
            Icon(icon, null, tint = FolderBlue, modifier = Modifier.size(19.dp))
        }
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Text(label, fontSize = 14.5.sp, fontWeight = FontWeight.Normal, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (subtitle != null) {
                Text(subtitle, style = MaterialTheme.typography.bodySmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}

@Composable
private fun MenuRow(icon: ImageVector, label: String, onClick: () -> Unit) {
    DropdownMenuItem(
        text = { Text(label, fontSize = 14.5.sp) },
        leadingIcon = { Icon(icon, null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(20.dp)) },
        onClick = onClick
    )
}

@Composable
private fun SettingsView(
    isDark: Boolean,
    showHidden: Boolean,
    launchHome: String,
    shizukuReady: Boolean,
    onToggleDark: () -> Unit,
    onToggleHidden: () -> Unit,
    onSelectMode: (AccessMode) -> Unit
) {
    Column(
        Modifier
            .fillMaxSize()
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("Dark theme", style = MaterialTheme.typography.titleMedium)
                Text("Charcoal dark UI vs crisp light UI", style = MaterialTheme.typography.bodySmall)
            }
            Switch(checked = isDark, onCheckedChange = { onToggleDark() })
        }
        HorizontalDivider(thickness = 0.5.dp, color = MaterialTheme.colorScheme.outline)
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("Show hidden files (dotfiles)", style = MaterialTheme.typography.titleMedium)
                Text("Toggle entries starting with '.'", style = MaterialTheme.typography.bodySmall)
            }
            Switch(checked = showHidden, onCheckedChange = { onToggleHidden() })
        }
        HorizontalDivider(thickness = 0.5.dp, color = MaterialTheme.colorScheme.outline)
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text("Switch active pane access mode", style = MaterialTheme.typography.titleMedium)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                AccessMode.entries.forEach { mode ->
                    FilterChip(
                        selected = false,
                        onClick = { onSelectMode(mode) },
                        label = {
                            Text(if (mode == AccessMode.SHIZUKU && shizukuReady) "Shizuku ●" else mode.label)
                        }
                    )
                }
            }
        }
        HorizontalDivider(thickness = 0.5.dp, color = MaterialTheme.colorScheme.outline)
        Column {
            Text("Launch Home", style = MaterialTheme.typography.titleMedium)
            Text(launchHome, style = MaterialTheme.typography.bodySmall, fontFamily = FontFamily.Monospace)
        }
    }
}

private fun compactGb(bytes: Long): String {
    val gb = bytes / (1024.0 * 1024.0 * 1024.0)
    return if (gb >= 1.0) String.format(Locale.US, "%.2fG", gb)
    else {
        val mb = bytes / (1024.0 * 1024.0)
        String.format(Locale.US, "%.1fM", mb)
    }
}
