package com.faizan.fileforge.ui

import android.content.Intent
import android.content.pm.ApplicationInfo
import android.net.Uri
import android.os.Environment
import android.provider.Settings
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Android
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.faizan.fileforge.core.IconCache
import com.faizan.fileforge.model.Formatters
import com.faizan.fileforge.ui.theme.FolderBlue
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

@Immutable
private data class InstalledApp(
    val label: String,
    val packageName: String,
    val sourceDir: String,
    val sizeText: String,
    val versionName: String,
    val isSystem: Boolean
)

private object AppListCache {
    @Volatile
    var cachedApps: List<InstalledApp>? = null
}

@Composable
fun AppManagerScreen(
    onInspectApk: (String) -> Unit,
    onToast: (String) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var apps by remember { mutableStateOf(AppListCache.cachedApps.orEmpty()) }
    var loading by remember { mutableStateOf(AppListCache.cachedApps == null) }
    var showSystem by remember { mutableStateOf(false) }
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
                    val label = pm.getApplicationLabel(ai).toString()
                    val pkgInfo = pm.getPackageInfo(ai.packageName, 0)
                    val apkFile = File(ai.sourceDir)
                    val sz = if (apkFile.exists()) apkFile.length() else 0L
                    val isSys = (ai.flags and ApplicationInfo.FLAG_SYSTEM) != 0
                    InstalledApp(
                        label = label,
                        packageName = ai.packageName,
                        sourceDir = ai.sourceDir,
                        sizeText = Formatters.size(sz),
                        versionName = pkgInfo.versionName.orEmpty(),
                        isSystem = isSys
                    )
                }.getOrNull()
            }.sortedBy { it.label.lowercase() }
        }
        AppListCache.cachedApps = list
        apps = list
        loading = false
    }

    LaunchedEffect(Unit) { loadApps(force = false) }

    val filtered by remember {
        derivedStateOf {
            val q = query.trim().lowercase()
            apps.filter { it.isSystem == showSystem }
                .filter { q.isEmpty() || it.label.lowercase().contains(q) || it.packageName.lowercase().contains(q) }
        }
    }

    Column(Modifier.fillMaxSize()) {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            FilterChip(selected = !showSystem, onClick = { showSystem = false }, label = { Text("User") })
            FilterChip(selected = showSystem, onClick = { showSystem = true }, label = { Text("System") })
            Text("${filtered.size} apps", style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(1f))
            IconButton(onClick = { scope.launch { loadApps(force = true) } }, modifier = Modifier.size(34.dp)) {
                Icon(Icons.Outlined.Refresh, "Refresh", modifier = Modifier.size(19.dp))
            }
        }
        OutlinedTextField(
            value = query,
            onValueChange = { query = it },
            placeholder = { Text("Search app name or package…") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 2.dp)
        )
        if (loading) LinearProgressIndicator(Modifier.fillMaxWidth().padding(top = 4.dp))

        LazyColumn(Modifier.fillMaxSize()) {
            items(
                items = filtered,
                key = { it.packageName },
                contentType = { "app_row" }
            ) { app ->
                AppRow(app = app, onClick = { selected = app })
                HorizontalDivider(thickness = 0.5.dp, color = MaterialTheme.colorScheme.outline.copy(alpha = 0.45f))
            }
        }
    }

    selected?.let { app ->
        AlertDialog(
            onDismissRequest = { selected = null },
            title = {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    AppIconView(pkg = app.packageName, sizeDp = 32)
                    Spacer(Modifier.width(10.dp))
                    Text(app.label, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(app.packageName, style = MaterialTheme.typography.bodySmall, fontFamily = FontFamily.Monospace)
                    Text("Version: ${app.versionName.ifEmpty { "-" }}  •  Size: ${app.sizeText}", style = MaterialTheme.typography.bodySmall)
                    Text(app.sourceDir, style = MaterialTheme.typography.labelSmall, fontFamily = FontFamily.Monospace)
                    Spacer(Modifier.size(8.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(onClick = {
                            selected = null
                            onInspectApk(app.sourceDir)
                        }) {
                            Icon(Icons.Outlined.Info, null, Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp)); Text("Inspect")
                        }
                        Button(onClick = {
                            selected = null
                            scope.launch {
                                val safeName = app.label.replace(Regex("[^A-Za-z0-9._-]"), "_")
                                val dst = File(
                                    Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS),
                                    "${safeName}_${app.versionName.ifEmpty { "base" }}.apk"
                                )
                                val ok = withContext(Dispatchers.IO) {
                                    runCatching {
                                        File(app.sourceDir).copyTo(dst, overwrite = true)
                                        true
                                    }.getOrDefault(false)
                                }
                                onToast(if (ok) "Extracted → ${dst.absolutePath}" else "Extract failed")
                            }
                        }) {
                            Icon(Icons.Outlined.Download, null, Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp)); Text("Extract APK")
                        }
                    }
                    TextButton(onClick = {
                        selected = null
                        runCatching {
                            context.startActivity(
                                Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                                    data = Uri.parse("package:${app.packageName}")
                                }
                            )
                        }
                    }) { Text("Open Android App Info") }
                }
            },
            confirmButton = { TextButton(onClick = { selected = null }) { Text("Close") } }
        )
    }
}

@Composable
private fun AppRow(app: InstalledApp, onClick: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        AppIconView(pkg = app.packageName, sizeDp = 38)
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(app.label, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(
                app.packageName,
                style = MaterialTheme.typography.bodySmall,
                fontFamily = FontFamily.Monospace,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        Spacer(Modifier.width(8.dp))
        Column(horizontalAlignment = Alignment.End) {
            Text(app.sizeText, style = MaterialTheme.typography.bodySmall)
            if (app.versionName.isNotEmpty()) {
                Text("v${app.versionName}", style = MaterialTheme.typography.labelSmall, maxLines = 1)
            }
        }
    }
}

@Composable
private fun AppIconView(pkg: String, sizeDp: Int) {
    val context = LocalContext.current
    val initial = remember(pkg) { IconCache.peekAppIcon(pkg) }
    val iconBmp by produceState<ImageBitmap?>(initialValue = initial, key1 = pkg) {
        if (value == null) {
            value = IconCache.loadAppIcon(context, pkg, sizePx = 96)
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
                .clip(RoundedCornerShape(8.dp))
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
