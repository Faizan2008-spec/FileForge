package com.faizan.fileforge.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material.icons.outlined.InsertDriveFile
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.faizan.fileforge.model.Formatters
import com.faizan.fileforge.ui.theme.FolderBlue
import com.faizan.fileforge.ui.theme.TopBarBlue
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.util.Locale

private data class SizeEntry(
    val name: String,
    val path: String,
    val isDir: Boolean,
    val bytes: Long
)

@Composable
fun StorageAnalysisScreen(
    rootPath: String,
    onOpenDir: (String) -> Unit
) {
    var entries by remember { mutableStateOf<List<SizeEntry>>(emptyList()) }
    var total by remember { mutableStateOf(0L) }
    var scanning by remember { mutableStateOf(true) }

    fun dirSize(f: File, depth: Int): Long {
        if (depth > 6) return 0L
        if (!f.isDirectory) return f.length()
        var sum = 0L
        val children = f.listFiles() ?: return 0L
        for (c in children) {
            sum += if (c.isDirectory) dirSize(c, depth + 1) else c.length()
        }
        return sum
    }

    LaunchedEffect(rootPath) {
        scanning = true
        val computed = withContext(Dispatchers.IO) {
            val base = File(rootPath)
            val list = base.listFiles()?.map { c ->
                SizeEntry(c.name, c.absolutePath, c.isDirectory, dirSize(c, 0))
            }.orEmpty().sortedByDescending { it.bytes }
            list
        }
        entries = computed
        total = computed.sumOf { it.bytes }.coerceAtLeast(1L)
        scanning = false
    }

    Column(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxWidth().padding(12.dp)) {
            Text(rootPath, style = MaterialTheme.typography.bodySmall, fontFamily = FontFamily.Monospace)
            Text(
                if (scanning) "Scanning folder sizes…" else "Total scanned: ${Formatters.size(total)}",
                style = MaterialTheme.typography.titleMedium
            )
        }
        if (scanning) LinearProgressIndicator(Modifier.fillMaxWidth())

        LazyColumn(Modifier.fillMaxSize()) {
            items(entries, key = { it.path }) { e ->
                val frac = (e.bytes.toFloat() / total.toFloat()).coerceIn(0f, 1f)
                Column(
                    Modifier
                        .fillMaxWidth()
                        .clickable { if (e.isDir) onOpenDir(e.path) }
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            if (e.isDir) Icons.Outlined.Folder else Icons.Outlined.InsertDriveFile,
                            null,
                            tint = FolderBlue,
                            modifier = Modifier.size(22.dp)
                        )
                        Spacer(Modifier.width(10.dp))
                        Text(
                            e.name,
                            style = MaterialTheme.typography.bodyMedium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                        Text(
                            "${Formatters.size(e.bytes)}  (${String.format(Locale.US, "%.1f%%", frac * 100f)})",
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                    LinearProgressIndicator(
                        progress = { frac },
                        color = TopBarBlue,
                        modifier = Modifier.fillMaxWidth().height(4.dp)
                    )
                }
                HorizontalDivider(thickness = 0.5.dp, color = MaterialTheme.colorScheme.outline.copy(alpha = 0.5f))
            }
        }
    }
}
