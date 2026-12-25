package com.faizan.fileforge.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material.icons.outlined.FolderZip
import androidx.compose.material.icons.outlined.InsertDriveFile
import androidx.compose.material.icons.outlined.Unarchive
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.faizan.fileforge.core.ArchiveEngine
import com.faizan.fileforge.model.ArchiveEntryInfo
import com.faizan.fileforge.model.Formatters
import com.faizan.fileforge.ui.theme.AccentAmber
import com.faizan.fileforge.ui.theme.AccentCyan
import com.faizan.fileforge.ui.theme.SlateCard
import kotlinx.coroutines.launch

@Composable
fun ArchiveScreen(
    archivePath: String?,
    defaultExtractDir: String,
    onSelectArchive: (String) -> Unit,
    onBrowseFiles: () -> Unit,
    onToast: (String) -> Unit
) {
    val scope = rememberCoroutineScope()
    var pathInput by remember(archivePath) { mutableStateOf(archivePath.orEmpty()) }
    var extractDir by remember(archivePath, defaultExtractDir) {
        val name = archivePath?.substringAfterLast('/')?.substringBeforeLast('.') ?: "extracted"
        mutableStateOf("${defaultExtractDir.trimEnd('/')}/$name")
    }
    var entries by remember { mutableStateOf<List<ArchiveEntryInfo>>(emptyList()) }
    var loading by remember { mutableStateOf(false) }
    var filter by remember { mutableStateOf("") }

    LaunchedEffect(archivePath) {
        if (archivePath.isNullOrBlank()) return@LaunchedEffect
        loading = true
        ArchiveEngine.listEntries(archivePath)
            .onSuccess { entries = it }
            .onFailure { onToast("Archive error: ${it.message}") }
        loading = false
    }

    Column(
        Modifier
            .fillMaxSize()
            .padding(10.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            OutlinedTextField(
                value = pathInput,
                onValueChange = { pathInput = it },
                label = { Text("Archive path (.zip / .tar.gz / .bz2 / .xz / .7z)") },
                singleLine = true,
                modifier = Modifier.weight(1f)
            )
            Button(onClick = { onSelectArchive(pathInput.trim()) }) { Text("Open") }
        }

        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            OutlinedTextField(
                value = extractDir,
                onValueChange = { extractDir = it },
                label = { Text("Extract to") },
                singleLine = true,
                modifier = Modifier.weight(1f)
            )
            Button(
                enabled = !archivePath.isNullOrBlank() && !loading,
                onClick = {
                    val src = archivePath ?: return@Button
                    scope.launch {
                        loading = true
                        ArchiveEngine.extractAll(src, extractDir)
                            .onSuccess { onToast("Extracted $it files → $extractDir") }
                            .onFailure { onToast("Extract failed: ${it.message}") }
                        loading = false
                    }
                }
            ) {
                Icon(Icons.Outlined.Unarchive, null, Modifier.size(16.dp))
                Spacer(Modifier.width(4.dp)); Text("Extract")
            }
        }

        if (loading) LinearProgressIndicator(Modifier.fillMaxWidth())

        if (archivePath.isNullOrBlank()) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Icon(Icons.Outlined.FolderZip, null, tint = AccentCyan, modifier = Modifier.size(48.dp))
                    Text("No archive selected", style = MaterialTheme.typography.titleMedium)
                    Text("Supports ZIP, JAR, APK, TAR, GZ, BZ2, XZ, and 7z", style = MaterialTheme.typography.bodySmall)
                    OutlinedButton(onClick = onBrowseFiles, modifier = Modifier.padding(top = 10.dp)) {
                        Text("Pick from Files")
                    }
                }
            }
        } else {
            val filtered = remember(entries, filter) {
                if (filter.isBlank()) entries else entries.filter { it.name.contains(filter, ignoreCase = true) }
            }
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = filter,
                    onValueChange = { filter = it },
                    placeholder = { Text("Filter entries (${entries.size} total)") },
                    singleLine = true,
                    modifier = Modifier.weight(1f)
                )
            }
            Card(
                colors = CardDefaults.cardColors(containerColor = SlateCard),
                modifier = Modifier.fillMaxSize()
            ) {
                LazyColumn(Modifier.fillMaxSize().padding(6.dp)) {
                    items(filtered.take(2000)) { e ->
                        Row(
                            Modifier.fillMaxWidth().padding(vertical = 4.dp, horizontal = 6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                if (e.isDirectory) Icons.Outlined.Folder else Icons.Outlined.InsertDriveFile,
                                null,
                                tint = if (e.isDirectory) AccentAmber else AccentCyan,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(Modifier.width(8.dp))
                            Text(
                                e.name,
                                style = MaterialTheme.typography.bodySmall,
                                fontFamily = FontFamily.Monospace,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f)
                            )
                            Text(
                                if (e.isDirectory) "" else Formatters.size(e.size),
                                style = MaterialTheme.typography.bodySmall
                            )
                        }
                    }
                }
            }
        }
    }
}
