package com.faizan.fileforge.ui

import android.os.Environment
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Build
import androidx.compose.material.icons.outlined.Code
import androidx.compose.material.icons.outlined.FolderCopy
import androidx.compose.material.icons.outlined.Memory
import androidx.compose.material.icons.outlined.Terminal
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SecondaryTabRow
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.faizan.fileforge.model.AccessMode
import kotlinx.coroutines.launch

enum class RootTab(val label: String) {
    FILES("Files"),
    EDITOR("Editor"),
    TOOLS("Tools"),
    TERMINAL("Shell"),
    DEVICE("Device")
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AppRoot(
    onRequestStoragePermission: () -> Unit,
    hasStoragePermission: () -> Boolean
) {
    val snackbar = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    val defaultDir = remember { Environment.getExternalStorageDirectory().absolutePath }

    var activeTab by remember { mutableStateOf(RootTab.FILES) }
    var toolsSubTab by remember { mutableIntStateOf(0) } // 0=APK, 1=Archive, 2=Network

    // Shared cross-screen state
    var editorTarget by remember { mutableStateOf<Pair<String, AccessMode>?>(null) }
    var archiveTarget by remember { mutableStateOf<String?>(null) }
    var apkTarget by remember { mutableStateOf<String?>(null) }
    var terminalCwd by remember { mutableStateOf(defaultDir) }
    var activeLocalDir by remember { mutableStateOf(defaultDir) }

    fun toast(msg: String) {
        scope.launch { snackbar.showSnackbar(msg) }
    }

    Scaffold(
        snackbarHost = { SnackbarHost(snackbar) },
        bottomBar = {
            NavigationBar(tonalElevation = 2.dp) {
                val items = listOf(
                    RootTab.FILES to Icons.Outlined.FolderCopy,
                    RootTab.EDITOR to Icons.Outlined.Code,
                    RootTab.TOOLS to Icons.Outlined.Build,
                    RootTab.TERMINAL to Icons.Outlined.Terminal,
                    RootTab.DEVICE to Icons.Outlined.Memory
                )
                items.forEach { (tab, icon) ->
                    NavigationBarItem(
                        selected = activeTab == tab,
                        onClick = { activeTab = tab },
                        icon = { Icon(icon, contentDescription = tab.label) },
                        label = { Text(tab.label) }
                    )
                }
            }
        }
    ) { padding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
        ) {
            when (activeTab) {
                RootTab.FILES -> FilesScreen(
                    initialDir = defaultDir,
                    hasStoragePermission = hasStoragePermission,
                    onRequestStoragePermission = onRequestStoragePermission,
                    onOpenInEditor = { path, mode ->
                        editorTarget = path to mode
                        activeTab = RootTab.EDITOR
                    },
                    onOpenArchive = { path ->
                        archiveTarget = path
                        toolsSubTab = 1
                        activeTab = RootTab.TOOLS
                    },
                    onOpenApk = { path ->
                        apkTarget = path
                        toolsSubTab = 0
                        activeTab = RootTab.TOOLS
                    },
                    onOpenTerminal = { dir ->
                        terminalCwd = dir
                        activeTab = RootTab.TERMINAL
                    },
                    onActiveDirChanged = { activeLocalDir = it },
                    onToast = ::toast
                )

                RootTab.EDITOR -> EditorScreen(
                    target = editorTarget,
                    onPickNew = { activeTab = RootTab.FILES },
                    onToast = ::toast
                )

                RootTab.TOOLS -> Column(Modifier.fillMaxSize()) {
                    SecondaryTabRow(selectedTabIndex = toolsSubTab) {
                        listOf("APK", "Archive", "Network").forEachIndexed { idx, title ->
                            Tab(
                                selected = toolsSubTab == idx,
                                onClick = { toolsSubTab = idx },
                                text = { Text(title) }
                            )
                        }
                    }
                    when (toolsSubTab) {
                        0 -> ApkScreen(
                            apkPath = apkTarget,
                            onSelectPath = { apkTarget = it },
                            onOpenInEditor = { /* manifest viewed inline */ },
                            onBrowseFiles = { activeTab = RootTab.FILES },
                            onToast = ::toast
                        )
                        1 -> ArchiveScreen(
                            archivePath = archiveTarget,
                            defaultExtractDir = activeLocalDir,
                            onSelectArchive = { archiveTarget = it },
                            onBrowseFiles = { activeTab = RootTab.FILES },
                            onToast = ::toast
                        )
                        2 -> NetworkScreen(
                            localDownloadDir = activeLocalDir,
                            onToast = ::toast
                        )
                    }
                }

                RootTab.TERMINAL -> TerminalScreen(
                    initialCwd = terminalCwd,
                    onToast = ::toast
                )

                RootTab.DEVICE -> DeviceScreen(onToast = ::toast)
            }
        }
    }
}
