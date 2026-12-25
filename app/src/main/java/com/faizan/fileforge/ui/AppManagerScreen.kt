package com.faizan.fileforge.ui

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.Settings
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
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
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Android
import androidx.compose.material.icons.outlined.Block
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.FilterList
import androidx.compose.material.icons.outlined.FolderOpen
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.MoreHoriz
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.ScrollableTabRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRowDefaults
import androidx.compose.material3.TabRowDefaults.tabIndicatorOffset
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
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
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.FileProvider
import com.faizan.fileforge.core.ApkInspector
import com.faizan.fileforge.core.IconCache
import com.faizan.fileforge.core.PrivilegedManager
import com.faizan.fileforge.model.AccessMode
import com.faizan.fileforge.model.Formatters
import com.faizan.fileforge.ui.theme.AccentEmerald
import com.faizan.fileforge.ui.theme.AccentRose
import com.faizan.fileforge.ui.theme.DarkBar
import com.faizan.fileforge.ui.theme.DarkBg
import com.faizan.fileforge.ui.theme.DarkDivider
import com.faizan.fileforge.ui.theme.FolderBlue
import com.faizan.fileforge.ui.theme.TopBarBlue
import com.topjohnwu.superuser.Shell
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Immutable
private data class InstalledApp(
    val label: String,
    val packageName: String,
    val sourceDir: String,
    val splitDirs: List<String>,
    val baseSizeBytes: Long,
    val splitSizeBytes: Long,
    val versionName: String,
    val versionCode: Long,
    val targetSdk: Int,
    val minSdk: Int,
    val uid: Int,
    val dataDir: String,
    val firstInstallTime: Long,
    val lastUpdateTime: Long,
    val installerPkg: String,
    val isSystem: Boolean,
    val isEnabled: Boolean,
    val isSuspended: Boolean
) {
    val isSplit: Boolean get() = splitDirs.isNotEmpty()
    val sizeText: String = compactSize(baseSizeBytes)
    val splitSizeText: String = if (isSplit) "SPLIT+${compactSize(splitSizeBytes)}" else ""
}

private enum class AppFilter(val label: String) {
    ALL("ALL"),
    FROZEN("Frozen"),
    NOT_FROZEN("Not frozen"),
    DISABLED("Disabled"),
    SPLIT("Split")
}

private enum class AppSort(val label: String) {
    UPDATE_TIME("By update time"),
    NAME("By name"),
    SIZE("By size"),
    INSTALL_TIME("By install time")
}

private object AppListCache {
    @Volatile
    var cachedApps: List<InstalledApp>? = null
}

private val fullDateFmt = ThreadLocal.withInitial { SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US) }

private fun compactSize(bytes: Long): String {
    if (bytes < 1024L) return "${bytes}B"
    val kb = bytes / 1024.0
    if (kb < 1024.0) return String.format(Locale.US, "%.1fK", kb)
    val mb = kb / 1024.0
    if (mb < 1024.0) return String.format(Locale.US, "%.2fM", mb)
    return String.format(Locale.US, "%.2fG", mb / 1024.0)
}

private fun androidNameForApi(api: Int): String = when (api) {
    21 -> "Android 5"; 22 -> "Android 5.1"; 23 -> "Android 6"; 24 -> "Android 7"; 25 -> "Android 7.1"
    26 -> "Android 8"; 27 -> "Android 8.1"; 28 -> "Android 9"; 29 -> "Android 10"; 30 -> "Android 11"
    31 -> "Android 12"; 32 -> "Android 12L"; 33 -> "Android 13"; 34 -> "Android 14"; 35 -> "Android 15"
    36 -> "Android 16"; else -> "API $api"
}

@Composable
fun AppManagerScreen(
    searchToggleSeq: Int,
    refreshSeq: Int,
    onRegisterBackHandler: ((() -> Boolean) -> Unit) = {},
    onOverlayChanged: ((@Composable () -> Unit)?) -> Unit = {},
    onInspectApk: (String) -> Unit,
    onOpenDir: (String, AccessMode) -> Unit,
    onToast: (String) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var apps by remember { mutableStateOf(AppListCache.cachedApps.orEmpty()) }
    var loading by remember { mutableStateOf(AppListCache.cachedApps == null) }
    var showSystem by remember { mutableStateOf(false) }
    var filter by remember { mutableStateOf(AppFilter.ALL) }
    var sortBy by remember { mutableStateOf(AppSort.UPDATE_TIME) }
    var showSortMenu by remember { mutableStateOf(false) }
    var showSearch by remember { mutableStateOf(false) }
    var query by remember { mutableStateOf("") }
    var selected by remember { mutableStateOf<InstalledApp?>(null) }

    suspend fun loadApps(force: Boolean) {
        if (!force && AppListCache.cachedApps != null) {
            apps = AppListCache.cachedApps.orEmpty()
            loading = false
            return
        }
        loading = true
        val list = withContext(Dispatchers.IO) {
            val pm = context.packageManager
            pm.getInstalledApplications(0).mapNotNull { ai ->
                runCatching {
                    val pkgInfo = pm.getPackageInfo(ai.packageName, 0)
                    val label = pm.getApplicationLabel(ai).toString()
                    val baseFile = File(ai.sourceDir)
                    val splits = ai.splitSourceDirs?.toList().orEmpty()
                    val splitSz = splits.sumOf { runCatching { File(it).length() }.getOrDefault(0L) }
                    val isSys = (ai.flags and ApplicationInfo.FLAG_SYSTEM) != 0
                    val isSuspended = (ai.flags and ApplicationInfo.FLAG_SUSPENDED) != 0
                    val installer = runCatching {
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                            pm.getInstallSourceInfo(ai.packageName).installingPackageName.orEmpty()
                        } else {
                            @Suppress("DEPRECATION")
                            pm.getInstallerPackageName(ai.packageName).orEmpty()
                        }
                    }.getOrDefault("")
                    val vCode = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) pkgInfo.longVersionCode
                    else @Suppress("DEPRECATION") pkgInfo.versionCode.toLong()
                    InstalledApp(
                        label = label,
                        packageName = ai.packageName,
                        sourceDir = ai.sourceDir,
                        splitDirs = splits,
                        baseSizeBytes = if (baseFile.exists()) baseFile.length() else 0L,
                        splitSizeBytes = splitSz,
                        versionName = pkgInfo.versionName.orEmpty(),
                        versionCode = vCode,
                        targetSdk = ai.targetSdkVersion,
                        minSdk = ai.minSdkVersion,
                        uid = ai.uid,
                        dataDir = ai.dataDir.orEmpty(),
                        firstInstallTime = pkgInfo.firstInstallTime,
                        lastUpdateTime = pkgInfo.lastUpdateTime,
                        installerPkg = installer,
                        isSystem = isSys,
                        isEnabled = ai.enabled,
                        isSuspended = isSuspended
                    )
                }.getOrNull()
            }
        }
        AppListCache.cachedApps = list
        apps = list
        loading = false
    }

    LaunchedEffect(Unit) {
        loadApps(force = false)
        onRegisterBackHandler {
            when {
                selected != null -> { selected = null; true }
                showSearch -> { showSearch = false; query = ""; true }
                else -> false
            }
        }
    }

    LaunchedEffect(searchToggleSeq) {
        if (searchToggleSeq > 0) {
            showSearch = !showSearch
            if (!showSearch) query = ""
        }
    }

    LaunchedEffect(refreshSeq) {
        if (refreshSeq > 0) loadApps(force = true)
    }

    val userCount by remember { derivedStateOf { apps.count { !it.isSystem } } }
    val systemCount by remember { derivedStateOf { apps.count { it.isSystem } } }

    val filtered by remember {
        derivedStateOf {
            val q = query.trim().lowercase(Locale.ROOT)
            val base = apps.filter { it.isSystem == showSystem }
                .filter {
                    when (filter) {
                        AppFilter.ALL -> true
                        AppFilter.FROZEN -> it.isSuspended
                        AppFilter.NOT_FROZEN -> !it.isSuspended
                        AppFilter.DISABLED -> !it.isEnabled
                        AppFilter.SPLIT -> it.isSplit
                    }
                }
                .filter { q.isEmpty() || it.label.lowercase(Locale.ROOT).contains(q) || it.packageName.lowercase(Locale.ROOT).contains(q) }
            when (sortBy) {
                AppSort.UPDATE_TIME -> base.sortedByDescending { it.lastUpdateTime }
                AppSort.NAME -> base.sortedBy { it.label.lowercase(Locale.ROOT) }
                AppSort.SIZE -> base.sortedByDescending { it.baseSizeBytes + it.splitSizeBytes }
                AppSort.INSTALL_TIME -> base.sortedByDescending { it.firstInstallTime }
            }
        }
    }

    fun extractApp(app: InstalledApp) {
        scope.launch {
            val dl = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS)
            val safe = app.label.replace(Regex("[^A-Za-z0-9._-]"), "_")
            val msg = withContext(Dispatchers.IO) {
                runCatching {
                    if (app.isSplit) {
                        val folder = File(dl, "${safe}_${app.versionName.ifEmpty { "splits" }}").apply { mkdirs() }
                        File(app.sourceDir).copyTo(File(folder, "base.apk"), overwrite = true)
                        app.splitDirs.forEach { sp ->
                            val f = File(sp)
                            f.copyTo(File(folder, f.name), overwrite = true)
                        }
                        "Extracted ${1 + app.splitDirs.size} APKs → ${folder.absolutePath}"
                    } else {
                        val dst = File(dl, "${safe}_${app.versionName.ifEmpty { "base" }}.apk")
                        File(app.sourceDir).copyTo(dst, overwrite = true)
                        "Extracted → ${dst.absolutePath}"
                    }
                }.getOrElse { "Extract failed: ${it.message}" }
            }
            onToast(msg)
        }
    }

    Column(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
        // Equal 2-tab bar: USER APP (42) | SYSTEM APP (418)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(46.dp)
                .background(MaterialTheme.colorScheme.surface)
        ) {
            AppCategoryTab(
                label = "USER APP ($userCount)",
                selected = !showSystem,
                onClick = { showSystem = false },
                modifier = Modifier.weight(1f)
            )
            AppCategoryTab(
                label = "SYSTEM APP ($systemCount)",
                selected = showSystem,
                onClick = { showSystem = true },
                modifier = Modifier.weight(1f)
            )
        }

        if (showSearch) {
            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                placeholder = { Text("Search app name or package…") },
                singleLine = true,
                trailingIcon = {
                    IconButton(onClick = { query = ""; showSearch = false }) {
                        Icon(Icons.Outlined.Close, "Close")
                    }
                },
                modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp)
            )
        }

        // Sort header row: "User App · By update time ▾"  + filter icon
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box {
                Text(
                    "${if (showSystem) "System App" else "User App"} · ${sortBy.label} ▾",
                    fontSize = 13.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.clickable { showSortMenu = true }
                )
                DropdownMenu(expanded = showSortMenu, onDismissRequest = { showSortMenu = false }) {
                    AppSort.entries.forEach { s ->
                        DropdownMenuItem(
                            text = { Text("${s.label}${if (sortBy == s) " ✓" else ""}") },
                            onClick = { sortBy = s; showSortMenu = false }
                        )
                    }
                }
            }
            Spacer(Modifier.weight(1f))
            Icon(
                Icons.Outlined.FilterList,
                contentDescription = "Sort",
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(20.dp).clickable { showSortMenu = true }
            )
        }

        // Scrollable pill filters: ALL | Frozen | Not frozen | Disabled | Split
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 12.dp, vertical = 2.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            AppFilter.entries.forEach { f ->
                val isSel = filter == f
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(50))
                        .background(if (isSel) TopBarBlue else Color.Transparent)
                        .border(
                            width = 1.dp,
                            color = if (isSel) TopBarBlue else MaterialTheme.colorScheme.outline,
                            shape = RoundedCornerShape(50)
                        )
                        .clickable { filter = f }
                        .padding(horizontal = 16.dp, vertical = 7.dp)
                ) {
                    Text(
                        f.label,
                        fontSize = 13.sp,
                        fontWeight = if (isSel) FontWeight.SemiBold else FontWeight.Normal,
                        color = if (isSel) Color(0xFF0A1929) else MaterialTheme.colorScheme.onSurface
                    )
                }
            }
        }

        Spacer(Modifier.height(6.dp))
        if (loading) LinearProgressIndicator(Modifier.fillMaxWidth().height(2.dp), color = TopBarBlue)

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            items(items = filtered, key = { it.packageName }, contentType = { "app_card" }) { app ->
                AppCardRow(
                    app = app,
                    onClick = { selected = app },
                    onExtract = { extractApp(app) }
                )
            }
        }
    }

    // --- App Details Modal Sheet (rendered in-Activity via AppRoot overlay so insets never clip) ---
    val currentSelected = selected
    LaunchedEffect(currentSelected) {
        if (currentSelected != null) {
            onOverlayChanged {
                AppDetailsModal(
                    app = currentSelected,
                    onDismiss = { selected = null },
                    onExtract = { extractApp(currentSelected) },
                    onInspectApk = {
                        selected = null
                        onOverlayChanged(null)
                        onInspectApk(currentSelected.sourceDir)
                    },
                    onOpenDir = { path, mode ->
                        selected = null
                        onOverlayChanged(null)
                        onOpenDir(path, mode)
                    },
                    onStateChanged = {
                        scope.launch {
                            loadApps(force = true)
                            selected = apps.find { it.packageName == currentSelected.packageName }
                        }
                    },
                    onToast = onToast
                )
            }
        } else {
            onOverlayChanged(null)
        }
    }

    DisposableEffect(Unit) {
        onDispose { onOverlayChanged(null) }
    }
}

@Composable
private fun AppCategoryTab(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .fillMaxHeight()
            .background(if (selected) Color(0xFF1A2E44) else Color.Transparent)
            .clickable(onClick = onClick),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.SpaceBetween
    ) {
        Spacer(Modifier.height(2.dp))
        Text(
            label,
            fontSize = 13.5.sp,
            fontWeight = FontWeight.SemiBold,
            color = if (selected) FolderBlue else MaterialTheme.colorScheme.onSurfaceVariant
        )
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(2.dp)
                .background(if (selected) FolderBlue else Color.Transparent)
        )
    }
}

@Composable
private fun AppCardRow(
    app: InstalledApp,
    onClick: () -> Unit,
    onExtract: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(MaterialTheme.colorScheme.surfaceVariant)
            .border(0.75.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.6f), RoundedCornerShape(14.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 11.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        AppIconView(pkg = app.packageName, sizeDp = 48, cornerDp = 12)
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                app.label,
                fontSize = 15.5.sp,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                buildString {
                    append(app.versionName.ifEmpty { "-" })
                    append("   ")
                    append(app.sizeText)
                    if (app.splitSizeText.isNotEmpty()) {
                        append("  ")
                        append(app.splitSizeText)
                    }
                },
                fontSize = 12.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                app.packageName,
                fontSize = 11.5.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.85f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        Spacer(Modifier.width(8.dp))
        Box(
            modifier = Modifier
                .size(42.dp)
                .clip(RoundedCornerShape(12.dp))
                .background(Color(0xFF263B52))
                .clickable(onClick = onExtract),
            contentAlignment = Alignment.Center
        ) {
            Icon(Icons.Outlined.Download, "Extract APK", tint = FolderBlue, modifier = Modifier.size(21.dp))
        }
    }
}

@Composable
private fun AppDetailsModal(
    app: InstalledApp,
    onDismiss: () -> Unit,
    onExtract: () -> Unit,
    onInspectApk: () -> Unit,
    onOpenDir: (String, AccessMode) -> Unit,
    onStateChanged: () -> Unit,
    onToast: (String) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var activeTab by remember { mutableIntStateOf(0) }
    var showMoreMenu by remember { mutableStateOf(false) }

    // Async signature scheme status (e.g., "V2 + V3")
    val sigStatus by produceState(initialValue = "Checking…", key1 = app.sourceDir) {
        value = withContext(Dispatchers.IO) {
            val summary = ApkInspector.inspect(context, app.sourceDir)
            val tags = buildList {
                if (summary.signatures.any { it.scheme.startsWith("v1") }) add("V1")
                if (summary.signatures.any { it.scheme.contains("v2") }) add("V2")
                if (summary.signatures.any { it.scheme.contains("v3") }) add("V3")
            }
            if (tags.isEmpty()) "Unsigned / Unknown" else tags.joinToString(" + ")
        }
    }

    // Async permissions & components
    val pkgMeta by produceState<Triple<List<Pair<String, Boolean>>, List<String>, Map<String, List<String>>>?>(
        initialValue = null,
        key1 = app.packageName
    ) {
        value = withContext(Dispatchers.IO) {
            runCatching {
                val pm = context.packageManager
                val flags = PackageManager.GET_PERMISSIONS or
                    PackageManager.GET_ACTIVITIES or
                    PackageManager.GET_SERVICES or
                    PackageManager.GET_RECEIVERS or
                    PackageManager.GET_PROVIDERS
                val pi = pm.getPackageInfo(app.packageName, flags)
                val reqPerms = pi.requestedPermissions?.mapIndexed { idx, p ->
                    val gFlags = pi.requestedPermissionsFlags?.getOrNull(idx) ?: 0
                    val granted = (gFlags and android.content.pm.PackageInfo.REQUESTED_PERMISSION_GRANTED) != 0
                    p to granted
                }.orEmpty()
                val comps = linkedMapOf(
                    "Activities" to pi.activities?.map { it.name }.orEmpty(),
                    "Services" to pi.services?.map { it.name }.orEmpty(),
                    "Receivers" to pi.receivers?.map { it.name }.orEmpty(),
                    "Providers" to pi.providers?.map { it.name }.orEmpty()
                )
                Triple(reqPerms, emptyList<String>(), comps)
            }.getOrNull()
        }
    }

    fun copy(text: String, label: String) {
        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        cm.setPrimaryClip(ClipData.newPlainText(label, text))
        onToast("Copied $label")
    }

    fun runPrivCmd(cmd: String, okMsg: String) {
        scope.launch {
            val result = withContext(Dispatchers.IO) {
                when {
                    PrivilegedManager.checkRoot() -> {
                        val r = Shell.cmd(cmd).exec()
                        if (r.isSuccess) Result.success(okMsg)
                        else Result.failure(IllegalStateException(r.err.joinToString(" ").ifEmpty { "Exit ${r.code}" }))
                    }
                    PrivilegedManager.shizukuService != null -> {
                        val out = runCatching { PrivilegedManager.shizukuService!!.execCommand(cmd, "/") }.getOrElse { "ERR:${it.message}" }
                        if (!out.startsWith("ERR:") && !out.contains("[exit ")) Result.success(okMsg)
                        else Result.failure(IllegalStateException(out))
                    }
                    else -> Result.failure(IllegalStateException("Requires Root or Shizuku"))
                }
            }
            result.onSuccess {
                onToast(it)
                onStateChanged()
            }.onFailure {
                onToast(it.message ?: "Command failed")
            }
        }
    }

    val extDataDir = "/storage/emulated/0/Android/data/${app.packageName}"
    val extDataMode = when {
        PrivilegedManager.rootAvailable.value -> AccessMode.ROOT
        PrivilegedManager.shizukuService != null -> AccessMode.SHIZUKU
        else -> AccessMode.LOCAL
    }
    val installerLabel = remember(app.installerPkg) {
        if (app.installerPkg.isEmpty()) "Unknown"
        else {
            val friendly = runCatching {
                val ai = context.packageManager.getApplicationInfo(app.installerPkg, 0)
                context.packageManager.getApplicationLabel(ai).toString()
            }.getOrNull()
            if (!friendly.isNullOrBlank()) "$friendly (${app.installerPkg})" else app.installerPkg
        }
    }

    val backdropInteraction = remember { MutableInteractionSource() }
    val sheetInteraction = remember { MutableInteractionSource() }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.58f))
            .clickable(
                interactionSource = backdropInteraction,
                indication = null,
                onClick = onDismiss
            ),
        contentAlignment = Alignment.BottomCenter
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .padding(top = 28.dp),
            contentAlignment = Alignment.BottomCenter
        ) {
            Surface(
                color = DarkBg,
                shape = RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp),
                shadowElevation = 12.dp,
                modifier = Modifier
                    .fillMaxWidth()
                    .fillMaxHeight(0.86f)
                    .clickable(
                        interactionSource = sheetInteraction,
                        indication = null,
                        onClick = {}
                    )
            ) {
                Column(Modifier.fillMaxSize()) {
                    // Drag handle pill
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 8.dp, bottom = 2.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Box(
                            modifier = Modifier
                                .width(36.dp)
                                .height(4.dp)
                                .clip(RoundedCornerShape(2.dp))
                                .background(Color(0xFF565B63))
                        )
                    }

                    // Header: "App details" + circular X close
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = 16.dp, end = 14.dp, top = 4.dp, bottom = 6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("App details", fontSize = 17.5.sp, fontWeight = FontWeight.Bold, color = Color.White, modifier = Modifier.weight(1f))
                        Box(
                            modifier = Modifier
                                .size(32.dp)
                                .clip(CircleShape)
                                .background(Color(0xFF3A3D42))
                                .clickable(onClick = onDismiss),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(Icons.Outlined.Close, "Close", tint = Color.White, modifier = Modifier.size(17.dp))
                        }
                    }

                    // Identity header
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        AppIconView(pkg = app.packageName, sizeDp = 50, cornerDp = 12)
                        Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(app.label, fontSize = 17.sp, fontWeight = FontWeight.Bold, color = Color.White, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(
                                "${app.versionName.ifEmpty { "-" }} · ${app.packageName}",
                                fontSize = 12.sp,
                                color = Color(0xFF9AA0A6),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Spacer(Modifier.height(2.dp))
                            Row(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                                StatusPill(
                                    text = if (app.isSystem) "System App" else "User App",
                                    bg = Color(0xFF1E3A5F),
                                    fg = Color(0xFF60A5FA)
                                )
                                StatusPill(
                                    text = if (app.isSuspended) "Frozen" else "Not frozen",
                                    bg = if (app.isSuspended) Color(0xFF4B3719) else Color(0xFF363A40),
                                    fg = if (app.isSuspended) Color(0xFFFBBF24) else Color(0xFFCBD5E1)
                                )
                                StatusPill(
                                    text = if (app.isEnabled) "Enabled" else "Disabled",
                                    bg = if (app.isEnabled) Color(0xFF163B2D) else Color(0xFF4B2121),
                                    fg = if (app.isEnabled) Color(0xFF34D399) else Color(0xFFF87171)
                                )
                            }
                        }
                    }

                    // 4 action buttons: Launch | Freeze | Disable | Uninstall
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 8.dp),
                        horizontalArrangement = Arrangement.spacedBy(7.dp)
                    ) {
                        ActionTile(
                            icon = Icons.Outlined.PlayArrow,
                            label = "Launch",
                            bg = Color(0xFF233447),
                            fg = FolderBlue,
                            modifier = Modifier.weight(1f)
                        ) {
                            val intent = context.packageManager.getLaunchIntentForPackage(app.packageName)
                            if (intent != null) context.startActivity(intent)
                            else onToast("No launchable activity")
                        }
                        ActionTile(
                            icon = Icons.Outlined.Lock,
                            label = if (app.isSuspended) "Unfreeze" else "Freeze",
                            bg = Color(0xFF233447),
                            fg = FolderBlue,
                            modifier = Modifier.weight(1f)
                        ) {
                            val cmd = if (app.isSuspended) "pm unsuspend ${app.packageName}" else "pm suspend ${app.packageName}"
                            runPrivCmd(cmd, if (app.isSuspended) "Unfroze ${app.label}" else "Froze ${app.label}")
                        }
                        ActionTile(
                            icon = Icons.Outlined.Block,
                            label = if (app.isEnabled) "Disable" else "Enable",
                            bg = Color(0xFF233447),
                            fg = FolderBlue,
                            modifier = Modifier.weight(1f)
                        ) {
                            val cmd = if (app.isEnabled) "pm disable-user --user 0 ${app.packageName}" else "pm enable ${app.packageName}"
                            runPrivCmd(cmd, if (app.isEnabled) "Disabled ${app.label}" else "Enabled ${app.label}")
                        }
                        ActionTile(
                            icon = Icons.Outlined.DeleteOutline,
                            label = "Uninstall",
                            bg = Color(0xFF3E2A2B),
                            fg = Color(0xFFF87171),
                            modifier = Modifier.weight(1f)
                        ) {
                            runCatching {
                                context.startActivity(
                                    Intent(Intent.ACTION_DELETE, Uri.parse("package:${app.packageName}"))
                                )
                            }.onFailure { onToast("Unable to launch uninstaller") }
                        }
                    }

                    // Smooth horizontal scrollable tabs (never wrap mid-word!)
                    val tabTitles = listOf("Overview", "Permissions", "Components", "App Data")
                    ScrollableTabRow(
                        selectedTabIndex = activeTab,
                        containerColor = Color.Transparent,
                        contentColor = FolderBlue,
                        edgePadding = 10.dp,
                        indicator = { positions ->
                            if (activeTab < positions.size) {
                                TabRowDefaults.SecondaryIndicator(
                                    modifier = Modifier.tabIndicatorOffset(positions[activeTab]),
                                    color = FolderBlue
                                )
                            }
                        },
                        divider = { HorizontalDivider(thickness = 0.5.dp, color = DarkDivider) }
                    ) {
                        tabTitles.forEachIndexed { idx, title ->
                            Tab(
                                selected = activeTab == idx,
                                onClick = { activeTab = idx },
                                modifier = Modifier.height(42.dp),
                                text = {
                                    Text(
                                        title,
                                        fontSize = 13.sp,
                                        fontWeight = if (activeTab == idx) FontWeight.SemiBold else FontWeight.Normal,
                                        color = if (activeTab == idx) FolderBlue else Color(0xFFB0B7C0),
                                        maxLines = 1,
                                        softWrap = false
                                    )
                                }
                            )
                        }
                    }

                    // Tab Content
                    Box(Modifier.weight(1f).fillMaxWidth()) {
                        when (activeTab) {
                            0 -> Column(
                                Modifier
                                    .fillMaxSize()
                                    .verticalScroll(rememberScrollState())
                                    .padding(start = 14.dp, end = 14.dp, top = 10.dp, bottom = 14.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                DetailRow("Package name", app.packageName) { copy(app.packageName, "package name") }
                                DetailRow("Version code", app.versionCode.toString()) { copy(app.versionCode.toString(), "version code") }
                                DetailRow("Package size", app.sizeText + if (app.isSplit) " (+ ${compactSize(app.splitSizeBytes)} split)" else "")
                                DetailRow("Signature status", sigStatus, valueColor = FolderBlue) { onInspectApk() }
                                DetailRow("Target system", "${androidNameForApi(app.targetSdk)} (API ${app.targetSdk})")
                                DetailRow("Minimum system", "${androidNameForApi(app.minSdk)} (API ${app.minSdk})")
                                DetailRow("Data Catalog 1", app.dataDir.ifEmpty { "/data/user/0/${app.packageName}" }) {
                                    onOpenDir(app.dataDir.ifEmpty { "/data/user/0/${app.packageName}" }, AccessMode.ROOT)
                                }
                                DetailRow("Data Catalog 2", extDataDir) {
                                    onOpenDir(extDataDir, extDataMode)
                                }
                                DetailRow("APK Path", app.sourceDir) { copy(app.sourceDir, "APK path") }
                                DetailRow("Time of first installation", fullDateFmt.get()?.format(Date(app.firstInstallTime)).orEmpty())
                                DetailRow("Last updated", fullDateFmt.get()?.format(Date(app.lastUpdateTime)).orEmpty())
                                DetailRow("Install source", installerLabel)
                                DetailRow("UID", app.uid.toString()) { copy(app.uid.toString(), "UID") }
                            }

                            1 -> {
                                val perms = pkgMeta?.first.orEmpty()
                                LazyColumn(Modifier.fillMaxSize().padding(horizontal = 16.dp, vertical = 8.dp)) {
                                    items(perms, key = { it.first }) { (name, granted) ->
                                        Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                                            Text(name, fontSize = 12.sp, fontFamily = FontFamily.Monospace, modifier = Modifier.weight(1f))
                                            Spacer(Modifier.width(8.dp))
                                            StatusPill(
                                                text = if (granted) "Granted" else "Denied",
                                                bg = if (granted) Color(0xFF163B2D) else Color(0xFF363A40),
                                                fg = if (granted) AccentEmerald else Color(0xFF9AA0A6)
                                            )
                                        }
                                        HorizontalDivider(thickness = 0.5.dp, color = DarkDivider.copy(alpha = 0.5f))
                                    }
                                }
                            }

                            2 -> {
                                val comps = pkgMeta?.third.orEmpty()
                                LazyColumn(Modifier.fillMaxSize().padding(horizontal = 16.dp, vertical = 8.dp)) {
                                    comps.forEach { (group, list) ->
                                        item(key = "hdr_$group") {
                                            Text(
                                                "$group (${list.size})",
                                                color = FolderBlue,
                                                fontWeight = FontWeight.SemiBold,
                                                fontSize = 13.5.sp,
                                                modifier = Modifier.padding(top = 10.dp, bottom = 4.dp)
                                            )
                                        }
                                        items(list, key = { "${group}_$it" }) { itemName ->
                                            Text(
                                                itemName,
                                                fontSize = 11.5.sp,
                                                fontFamily = FontFamily.Monospace,
                                                color = Color(0xFFD5DAE0),
                                                modifier = Modifier.padding(vertical = 3.dp)
                                            )
                                        }
                                    }
                                }
                            }

                            3 -> Column(
                                Modifier
                                    .fillMaxSize()
                                    .padding(18.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                OutlinedButton(
                                    onClick = { onOpenDir(app.dataDir.ifEmpty { "/data/user/0/${app.packageName}" }, AccessMode.ROOT) },
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Icon(Icons.Outlined.FolderOpen, null, Modifier.size(18.dp))
                                    Spacer(Modifier.width(8.dp)); Text("Open internal data (/data/user/0/…)")
                                }
                                OutlinedButton(
                                    onClick = { onOpenDir(extDataDir, extDataMode) },
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Icon(Icons.Outlined.FolderOpen, null, Modifier.size(18.dp))
                                    Spacer(Modifier.width(8.dp)); Text("Open Android/data folder")
                                }
                                OutlinedButton(
                                    onClick = { runPrivCmd("pm clear ${app.packageName}", "Cleared data for ${app.label}") },
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Text("Clear App Data (Root / Shizuku)", color = AccentRose)
                                }
                            }
                        }
                    }

                    // Bottom bar: wide blue "Extract APK" button + "..." button
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(DarkBar)
                            .navigationBarsPadding()
                            .padding(horizontal = 14.dp, vertical = 10.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Button(
                            onClick = onExtract,
                            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF60B2F5), contentColor = Color(0xFF0A1929)),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.weight(1f).height(46.dp)
                        ) {
                            Icon(Icons.Outlined.Download, null, Modifier.size(19.dp))
                            Spacer(Modifier.width(8.dp))
                            Text(if (app.isSplit) "Extract Split APKs" else "Extract APK", fontSize = 14.5.sp, fontWeight = FontWeight.SemiBold)
                        }
                        Box {
                            Box(
                                modifier = Modifier
                                    .size(46.dp)
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(Color(0xFF33363B))
                                    .clickable { showMoreMenu = true },
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(Icons.Outlined.MoreHoriz, "More", tint = FolderBlue)
                            }
                            DropdownMenu(expanded = showMoreMenu, onDismissRequest = { showMoreMenu = false }) {
                                DropdownMenuItem(
                                    text = { Text("Inspect in APK Analyzer") },
                                    onClick = { showMoreMenu = false; onInspectApk() }
                                )
                                DropdownMenuItem(
                                    text = { Text("Copy package name") },
                                    onClick = { showMoreMenu = false; copy(app.packageName, "package name") }
                                )
                                DropdownMenuItem(
                                    text = { Text("Open Android App Info") },
                                    onClick = {
                                        showMoreMenu = false
                                        runCatching {
                                            context.startActivity(
                                                Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:${app.packageName}"))
                                            )
                                        }
                                    }
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun StatusPill(text: String, bg: Color, fg: Color) {
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(6.dp))
            .background(bg)
            .padding(horizontal = 8.dp, vertical = 2.dp)
    ) {
        Text(text, fontSize = 11.sp, fontWeight = FontWeight.Medium, color = fg, maxLines = 1)
    }
}

@Composable
private fun ActionTile(
    icon: ImageVector,
    label: String,
    bg: Color,
    fg: Color,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(12.dp))
            .background(bg)
            .clickable(onClick = onClick)
            .padding(vertical = 9.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(3.dp)
    ) {
        Icon(icon, label, tint = fg, modifier = Modifier.size(20.dp))
        Text(label, fontSize = 11.5.sp, color = fg, maxLines = 1)
    }
}

@Composable
private fun DetailRow(
    label: String,
    value: String,
    valueColor: Color = Color(0xFFA0A7B0),
    onClick: (() -> Unit)? = null
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier),
        verticalAlignment = Alignment.Top
    ) {
        Text(label, fontSize = 12.5.sp, color = Color.White, modifier = Modifier.width(114.dp))
        Spacer(Modifier.width(8.dp))
        Text(
            value,
            fontSize = 12.sp,
            color = valueColor,
            maxLines = 3,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f)
        )
    }
}

@Composable
private fun AppIconView(pkg: String, sizeDp: Int, cornerDp: Int = 10) {
    val context = LocalContext.current
    val initial = remember(pkg) { IconCache.peekAppIcon(pkg) }
    val iconBmp by produceState<ImageBitmap?>(initialValue = initial, key1 = pkg) {
        if (value == null) {
            value = IconCache.loadAppIcon(context, pkg, sizePx = 112)
        }
    }
    val bmp = iconBmp
    if (bmp != null) {
        Image(
            bitmap = bmp,
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = Modifier
                .size(sizeDp.dp)
                .clip(RoundedCornerShape(cornerDp.dp))
        )
    } else {
        Icon(
            Icons.Outlined.Android,
            contentDescription = null,
            tint = FolderBlue,
            modifier = Modifier.size(sizeDp.dp)
        )
    }
}
