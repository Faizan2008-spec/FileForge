package com.faizan.fileforge.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.ArrowBack
import androidx.compose.material.icons.outlined.ArrowUpward
import androidx.compose.material.icons.outlined.Cloud
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material.icons.outlined.InsertDriveFile
import androidx.compose.material.icons.outlined.Upload
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.faizan.fileforge.core.NetworkClients
import com.faizan.fileforge.core.NetworkStore
import com.faizan.fileforge.model.Formatters
import com.faizan.fileforge.model.NetProtocol
import com.faizan.fileforge.model.NetworkConnection
import com.faizan.fileforge.model.RemoteEntry
import com.faizan.fileforge.ui.theme.AccentAmber
import com.faizan.fileforge.ui.theme.AccentCyan
import com.faizan.fileforge.ui.theme.AccentRose
import com.faizan.fileforge.ui.theme.SlateCard
import kotlinx.coroutines.launch
import java.io.File
import java.util.UUID

@Composable
fun NetworkScreen(
    localDownloadDir: String,
    onRegisterBackHandler: ((() -> Boolean) -> Unit) = {},
    onToast: (String) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val store = remember { NetworkStore(context) }

    var connections by remember { mutableStateOf(store.load()) }
    var activeConn by remember { mutableStateOf<NetworkConnection?>(null) }
    var remotePath by remember { mutableStateOf("/") }
    var entries by remember { mutableStateOf<List<RemoteEntry>>(emptyList()) }
    var loading by remember { mutableStateOf(false) }
    var showAddDialog by remember { mutableStateOf(false) }
    var showUploadDialog by remember { mutableStateOf(false) }

    fun loadRemote(conn: NetworkConnection, path: String) {
        scope.launch {
            loading = true
            NetworkClients.list(conn, path)
                .onSuccess {
                    remotePath = path
                    entries = it
                }
                .onFailure { onToast("${conn.protocol.label} error: ${it.message}") }
            loading = false
        }
    }

    LaunchedEffect(Unit) {
        onRegisterBackHandler {
            val c = activeConn ?: return@onRegisterBackHandler false
            val base = c.basePath.ifBlank { "/" }.trimEnd('/').ifEmpty { "/" }
            val cur = remotePath.trimEnd('/').ifEmpty { "/" }
            if (cur != base && cur != "/") {
                val parent = cur.substringBeforeLast('/').ifEmpty { "/" }
                loadRemote(c, parent)
            } else {
                activeConn = null
                entries = emptyList()
            }
            true
        }
    }

    val conn = activeConn
    if (conn == null) {
        Column(
            Modifier
                .fillMaxSize()
                .padding(10.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text("Network Connections", style = MaterialTheme.typography.titleLarge, modifier = Modifier.weight(1f))
                Button(onClick = { showAddDialog = true }) {
                    Icon(Icons.Outlined.Add, null, Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp)); Text("Add")
                }
            }
            if (connections.isEmpty()) {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Icon(Icons.Outlined.Cloud, null, tint = AccentCyan, modifier = Modifier.size(48.dp))
                        Text("No saved servers", style = MaterialTheme.typography.titleMedium)
                        Text("Add FTP, FTPS, SFTP, WebDAV, or SMB2/3 servers", style = MaterialTheme.typography.bodySmall)
                        Text("Credentials are encrypted with Android Keystore", style = MaterialTheme.typography.bodySmall)
                    }
                }
            } else {
                LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(connections, key = { it.id }) { c ->
                        Card(
                            colors = CardDefaults.cardColors(containerColor = SlateCard),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    activeConn = c
                                    loadRemote(c, c.basePath.ifBlank { "/" })
                                }
                        ) {
                            Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Outlined.Cloud, null, tint = AccentCyan, modifier = Modifier.size(28.dp))
                                Spacer(Modifier.width(10.dp))
                                Column(Modifier.weight(1f)) {
                                    Text("${c.name}  [${c.protocol.label}]", fontWeight = FontWeight.SemiBold)
                                    Text(
                                        "${c.username}@${c.host}:${c.port}${if (c.shareName.isNotEmpty()) "/${c.shareName}" else ""}${c.basePath}",
                                        style = MaterialTheme.typography.bodySmall,
                                        fontFamily = FontFamily.Monospace
                                    )
                                }
                                IconButton(onClick = {
                                    connections = connections.filterNot { it.id == c.id }
                                    store.save(connections)
                                }) { Icon(Icons.Outlined.Delete, "Remove", tint = AccentRose) }
                            }
                        }
                    }
                }
            }
        }
    } else {
        Column(Modifier.fillMaxSize().padding(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = { activeConn = null; entries = emptyList() }) {
                    Icon(Icons.Outlined.ArrowBack, "Back")
                }
                Column(Modifier.weight(1f)) {
                    Text("${conn.name} [${conn.protocol.label}]", style = MaterialTheme.typography.titleMedium)
                    Text(remotePath, style = MaterialTheme.typography.bodySmall, fontFamily = FontFamily.Monospace, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                IconButton(onClick = {
                    val parent = remotePath.trimEnd('/').substringBeforeLast('/').ifEmpty { "/" }
                    loadRemote(conn, parent)
                }) { Icon(Icons.Outlined.ArrowUpward, "Up") }
                IconButton(onClick = { showUploadDialog = true }) {
                    Icon(Icons.Outlined.Upload, "Upload file")
                }
            }
            if (loading) LinearProgressIndicator(Modifier.fillMaxWidth())

            Card(colors = CardDefaults.cardColors(containerColor = SlateCard), modifier = Modifier.fillMaxSize()) {
                LazyColumn(Modifier.fillMaxSize().padding(6.dp)) {
                    items(entries, key = { it.path }) { e ->
                        Row(
                            Modifier
                                .fillMaxWidth()
                                .clickable {
                                    if (e.isDirectory) loadRemote(conn, e.path)
                                }
                                .padding(horizontal = 8.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                if (e.isDirectory) Icons.Outlined.Folder else Icons.Outlined.InsertDriveFile,
                                null,
                                tint = if (e.isDirectory) AccentAmber else AccentCyan,
                                modifier = Modifier.size(20.dp)
                            )
                            Spacer(Modifier.width(10.dp))
                            Column(Modifier.weight(1f)) {
                                Text(e.name, style = MaterialTheme.typography.bodyMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                if (!e.isDirectory) Text(Formatters.size(e.size), style = MaterialTheme.typography.bodySmall)
                            }
                            if (!e.isDirectory) {
                                IconButton(onClick = {
                                    val dest = File(localDownloadDir, e.name)
                                    scope.launch {
                                        loading = true
                                        NetworkClients.download(conn, e.path, dest)
                                            .onSuccess { onToast("Saved → ${it.absolutePath}") }
                                            .onFailure { onToast("Download failed: ${it.message}") }
                                        loading = false
                                    }
                                }) { Icon(Icons.Outlined.Download, "Download", modifier = Modifier.size(18.dp)) }
                            }
                            IconButton(onClick = {
                                scope.launch {
                                    loading = true
                                    NetworkClients.delete(conn, e.path, e.isDirectory)
                                        .onSuccess { onToast("Deleted ${e.name}"); loadRemote(conn, remotePath) }
                                        .onFailure { onToast("Delete failed: ${it.message}") }
                                    loading = false
                                }
                            }) { Icon(Icons.Outlined.Delete, "Delete", tint = AccentRose, modifier = Modifier.size(18.dp)) }
                        }
                    }
                }
            }
        }
    }

    if (showAddDialog) {
        var name by remember { mutableStateOf("") }
        var protocol by remember { mutableStateOf(NetProtocol.SFTP) }
        var host by remember { mutableStateOf("") }
        var port by remember { mutableStateOf("22") }
        var user by remember { mutableStateOf("") }
        var pass by remember { mutableStateOf("") }
        var basePath by remember { mutableStateOf("/") }
        var shareName by remember { mutableStateOf("") }
        var useHttps by remember { mutableStateOf(true) }

        AlertDialog(
            onDismissRequest = { showAddDialog = false },
            title = { Text("Add Network Server") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        NetProtocol.entries.forEach { p ->
                            FilterChip(
                                selected = protocol == p,
                                onClick = { protocol = p; port = p.defaultPort.toString() },
                                label = { Text(p.label) }
                            )
                        }
                    }
                    OutlinedTextField(name, { name = it }, label = { Text("Display name") }, singleLine = true)
                    OutlinedTextField(host, { host = it }, label = { Text("Host / IP") }, singleLine = true)
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        OutlinedTextField(port, { port = it }, label = { Text("Port") }, singleLine = true, modifier = Modifier.weight(1f))
                        OutlinedTextField(basePath, { basePath = it }, label = { Text("Path") }, singleLine = true, modifier = Modifier.weight(1.5f))
                    }
                    if (protocol == NetProtocol.SMB) {
                        OutlinedTextField(shareName, { shareName = it }, label = { Text("SMB Share name") }, singleLine = true)
                    }
                    if (protocol == NetProtocol.WEBDAV) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text("HTTPS", modifier = Modifier.weight(1f))
                            Switch(checked = useHttps, onCheckedChange = { useHttps = it })
                        }
                    }
                    OutlinedTextField(user, { user = it }, label = { Text("Username") }, singleLine = true)
                    OutlinedTextField(
                        pass, { pass = it }, label = { Text("Password") }, singleLine = true,
                        visualTransformation = PasswordVisualTransformation()
                    )
                }
            },
            confirmButton = {
                Button(onClick = {
                    if (host.isBlank()) {
                        onToast("Host is required")
                        return@Button
                    }
                    val item = NetworkConnection(
                        id = UUID.randomUUID().toString(),
                        name = name.ifBlank { host },
                        protocol = protocol,
                        host = host.trim(),
                        port = port.toIntOrNull() ?: protocol.defaultPort,
                        username = user.trim(),
                        password = pass,
                        basePath = basePath.ifBlank { "/" },
                        shareName = shareName.trim(),
                        useHttps = useHttps
                    )
                    connections = connections + item
                    store.save(connections)
                    showAddDialog = false
                }) { Text("Save") }
            },
            dismissButton = { TextButton(onClick = { showAddDialog = false }) { Text("Cancel") } }
        )
    }

    if (showUploadDialog && conn != null) {
        var localPath by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showUploadDialog = false },
            title = { Text("Upload local file to $remotePath") },
            text = {
                OutlinedTextField(localPath, { localPath = it }, label = { Text("Full local file path") }, singleLine = true)
            },
            confirmButton = {
                Button(onClick = {
                    val f = File(localPath.trim())
                    if (!f.isFile) {
                        onToast("Local file not found")
                        return@Button
                    }
                    showUploadDialog = false
                    val target = "${remotePath.trimEnd('/')}/${f.name}"
                    scope.launch {
                        loading = true
                        NetworkClients.upload(conn, f, target)
                            .onSuccess { onToast("Uploaded ${f.name}"); loadRemote(conn, remotePath) }
                            .onFailure { onToast("Upload failed: ${it.message}") }
                        loading = false
                    }
                }) { Text("Upload") }
            },
            dismissButton = { TextButton(onClick = { showUploadDialog = false }) { Text("Cancel") } }
        )
    }
}
