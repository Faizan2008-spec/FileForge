package com.faizan.fileforge.ui

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import androidx.compose.foundation.background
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
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Android
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.Key
import androidx.compose.material.icons.outlined.VerifiedUser
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.faizan.fileforge.core.ApkInspector
import com.faizan.fileforge.core.ApkSignerEngine
import com.faizan.fileforge.core.SyntaxHighlighter
import com.faizan.fileforge.model.ApkSummary
import com.faizan.fileforge.model.Formatters
import com.faizan.fileforge.ui.theme.AccentCyan
import com.faizan.fileforge.ui.theme.AccentEmerald
import com.faizan.fileforge.ui.theme.AccentRose
import com.faizan.fileforge.ui.theme.SlateCard
import kotlinx.coroutines.launch
import java.io.File

@Composable
fun ApkScreen(
    apkPath: String?,
    onSelectPath: (String) -> Unit,
    onOpenInEditor: (String) -> Unit,
    onBrowseFiles: () -> Unit,
    onToast: (String) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var pathInput by remember(apkPath) { mutableStateOf(apkPath.orEmpty()) }
    var summary by remember { mutableStateOf<ApkSummary?>(null) }
    var loading by remember { mutableStateOf(false) }
    var section by remember { mutableIntStateOf(0) } // 0=Info, 1=Sigs, 2=Manifest, 3=Components, 4=Sign

    var keystores by remember { mutableStateOf(ApkSignerEngine.listKeystores(context)) }
    var selectedKs by remember { mutableStateOf<File?>(keystores.firstOrNull()) }
    var showGenKey by remember { mutableStateOf(false) }
    var storePass by remember { mutableStateOf("") }
    var keyAlias by remember { mutableStateOf("fileforge") }
    var keyPass by remember { mutableStateOf("") }
    var signStatus by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(apkPath) {
        if (apkPath.isNullOrBlank()) return@LaunchedEffect
        loading = true
        summary = ApkInspector.inspect(context, apkPath)
        loading = false
    }

    fun copy(text: String, label: String) {
        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        cm.setPrimaryClip(ClipData.newPlainText(label, text))
        onToast("Copied $label")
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
                label = { Text("APK path") },
                singleLine = true,
                modifier = Modifier.weight(1f)
            )
            Button(onClick = { onSelectPath(pathInput.trim()) }) { Text("Inspect") }
        }

        if (loading) LinearProgressIndicator(Modifier.fillMaxWidth())

        if (summary == null && apkPath.isNullOrBlank()) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Icon(Icons.Outlined.Android, null, tint = AccentEmerald, modifier = Modifier.size(48.dp))
                    Text("APK Inspector & Signer", style = MaterialTheme.typography.titleMedium)
                    Text("Decode AXML manifest, inspect v1/v2/v3 certs, DEX, ABIs, and sign APKs", style = MaterialTheme.typography.bodySmall)
                    OutlinedButton(onClick = onBrowseFiles, modifier = Modifier.padding(top = 10.dp)) {
                        Text("Pick APK from Files")
                    }
                }
            }
            return@Column
        }

        val s = summary
        if (s?.error != null) {
            Text("Error: ${s.error}", color = AccentRose)
            return@Column
        }
        if (s == null) return@Column

        Row(
            Modifier.horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            listOf("Overview", "Signatures (${s.signatures.size})", "Manifest", "Components", "Sign APK").forEachIndexed { i, title ->
                FilterChip(selected = section == i, onClick = { section = i }, label = { Text(title) })
            }
        }

        when (section) {
            0 -> LazyColumn(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                item {
                    InfoCard("Package Identity") {
                        KvRow("App Label", s.appLabel.ifEmpty { "-" })
                        KvRow("Package", s.packageName) { copy(s.packageName, "package") }
                        KvRow("Version", "${s.versionName} (${s.versionCode})")
                        KvRow("SDK", "min ${s.minSdk}  •  target ${s.targetSdk}  •  compile ${s.compileSdk}")
                        KvRow("Application", s.applicationClass.ifEmpty { "-" })
                        KvRow("Size / Entries", "${Formatters.size(s.fileSize)}  •  ${s.totalEntries} entries")
                    }
                }
                item {
                    InfoCard("Native ABIs (${s.abis.values.sum()} .so libs)") {
                        if (s.abis.isEmpty()) Text("Pure Java/Kotlin (no native libs)", style = MaterialTheme.typography.bodySmall)
                        else s.abis.forEach { (abi, cnt) -> KvRow(abi, "$cnt libs") }
                    }
                }
                item {
                    InfoCard("DEX Files (${s.dexFiles.size})") {
                        s.dexFiles.forEach { (name, sz) -> KvRow(name, Formatters.size(sz)) }
                    }
                }
                item {
                    InfoCard("Uses Permissions (${s.permissions.size})") {
                        s.permissions.forEach { p ->
                            Text(p, style = MaterialTheme.typography.bodySmall, fontFamily = FontFamily.Monospace)
                        }
                    }
                }
            }

            1 -> LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (s.signatures.isEmpty()) {
                    item { Text("No v1/v2/v3 signatures detected", color = AccentRose) }
                }
                items(s.signatures) { sig ->
                    InfoCard(sig.scheme, icon = Icons.Outlined.VerifiedUser) {
                        KvRow("SHA-256", sig.certSha256) { copy(sig.certSha256, "SHA-256") }
                        KvRow("MD5", sig.certMd5) { copy(sig.certMd5, "MD5") }
                        KvRow("DER Size", "${sig.certDerBytes} bytes")
                        if (sig.subject.isNotEmpty()) KvRow("Subject", sig.subject)
                        if (sig.issuer.isNotEmpty()) KvRow("Issuer", sig.issuer)
                    }
                }
            }

            2 -> Card(
                colors = CardDefaults.cardColors(containerColor = SlateCard),
                modifier = Modifier.fillMaxSize()
            ) {
                Column(Modifier.fillMaxSize()) {
                    Row(Modifier.fillMaxWidth().padding(6.dp), horizontalArrangement = Arrangement.End) {
                        OutlinedButton(onClick = { copy(s.manifestXml, "AndroidManifest.xml") }) {
                            Icon(Icons.Outlined.ContentCopy, null, Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp)); Text("Copy XML")
                        }
                    }
                    val highlighted = remember(s.manifestXml) {
                        SyntaxHighlighter.highlight(s.manifestXml, "xml")
                    }
                    Text(
                        text = highlighted,
                        fontFamily = FontFamily.Monospace,
                        fontSize = 11.sp,
                        lineHeight = 16.sp,
                        modifier = Modifier
                            .fillMaxSize()
                            .verticalScroll(rememberScrollState())
                            .horizontalScroll(rememberScrollState())
                            .padding(8.dp)
                    )
                }
            }

            3 -> LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                item { ComponentCard("Activities (${s.activities.size})", s.activities) }
                item { ComponentCard("Services (${s.services.size})", s.services) }
                item { ComponentCard("Receivers (${s.receivers.size})", s.receivers) }
                item { ComponentCard("Providers (${s.providers.size})", s.providers) }
                if (s.definedPermissions.isNotEmpty()) {
                    item { ComponentCard("Defined Permissions (${s.definedPermissions.size})", s.definedPermissions) }
                }
            }

            4 -> Column(
                Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                InfoCard("Keystores", icon = Icons.Outlined.Key) {
                    if (keystores.isEmpty()) {
                        Text("No keystores stored yet. Generate one below.", style = MaterialTheme.typography.bodySmall)
                    } else {
                        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            keystores.forEach { ks ->
                                FilterChip(
                                    selected = selectedKs == ks,
                                    onClick = { selectedKs = ks },
                                    label = { Text(ks.name) }
                                )
                            }
                        }
                    }
                    OutlinedButton(onClick = { showGenKey = true }, modifier = Modifier.padding(top = 6.dp)) {
                        Text("Generate RSA-2048 Keystore (.p12)")
                    }
                }
                OutlinedTextField(
                    value = storePass,
                    onValueChange = { storePass = it },
                    label = { Text("Store password") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = keyAlias,
                    onValueChange = { keyAlias = it },
                    label = { Text("Key alias") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = keyPass,
                    onValueChange = { keyPass = it },
                    label = { Text("Key password (blank = store password)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                val outApk = remember(s.filePath) {
                    val f = File(s.filePath)
                    File(f.parentFile, "${f.nameWithoutExtension}-signed.apk").absolutePath
                }
                Text("Output: $outApk", style = MaterialTheme.typography.bodySmall, fontFamily = FontFamily.Monospace)
                Button(
                    enabled = selectedKs != null && !loading,
                    onClick = {
                        val ks = selectedKs ?: return@Button
                        scope.launch {
                            loading = true
                            ApkSignerEngine.signApk(
                                inputApkPath = s.filePath,
                                outputApkPath = outApk,
                                keystoreFile = ks,
                                storePassword = storePass,
                                alias = keyAlias,
                                keyPassword = keyPass
                            ).onSuccess {
                                signStatus = it
                                onToast(it)
                            }.onFailure {
                                signStatus = "Error: ${it.message}"
                                onToast(it.message ?: "Signing failed")
                            }
                            loading = false
                        }
                    },
                    modifier = Modifier.fillMaxWidth()
                ) { Text("Sign APK (v1 + v2 + v3)") }
                signStatus?.let {
                    Text(it, color = if (it.startsWith("Error")) AccentRose else AccentEmerald, style = MaterialTheme.typography.bodySmall)
                }
            }
        }
    }

    if (showGenKey) {
        var name by remember { mutableStateOf("mykey") }
        var alias by remember { mutableStateOf("fileforge") }
        var pass by remember { mutableStateOf("") }
        var cn by remember { mutableStateOf("FileForge User") }
        var org by remember { mutableStateOf("Personal") }
        AlertDialog(
            onDismissRequest = { showGenKey = false },
            title = { Text("Generate RSA-2048 Keystore") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    OutlinedTextField(name, { name = it }, label = { Text("File name") }, singleLine = true)
                    OutlinedTextField(alias, { alias = it }, label = { Text("Alias") }, singleLine = true)
                    OutlinedTextField(pass, { pass = it }, label = { Text("Password (min 6 chars)") }, singleLine = true)
                    OutlinedTextField(cn, { cn = it }, label = { Text("Common Name (CN)") }, singleLine = true)
                    OutlinedTextField(org, { org = it }, label = { Text("Organization (O)") }, singleLine = true)
                }
            },
            confirmButton = {
                Button(onClick = {
                    if (pass.length < 6) {
                        onToast("Password must be at least 6 characters")
                        return@Button
                    }
                    showGenKey = false
                    scope.launch {
                        ApkSignerEngine.generateKeystore(context, name, alias, pass, cn, org)
                            .onSuccess { (file, sha) ->
                                keystores = ApkSignerEngine.listKeystores(context)
                                selectedKs = file
                                keyAlias = alias
                                storePass = pass
                                keyPass = pass
                                onToast("Created ${file.name} (${sha.take(12)}…)")
                            }
                            .onFailure { onToast("Keygen failed: ${it.message}") }
                    }
                }) { Text("Generate") }
            },
            dismissButton = { TextButton(onClick = { showGenKey = false }) { Text("Cancel") } }
        )
    }
}

@Composable
private fun InfoCard(
    title: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector? = null,
    content: @Composable () -> Unit
) {
    Card(
        colors = CardDefaults.cardColors(containerColor = SlateCard),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (icon != null) {
                    Icon(icon, null, tint = AccentCyan, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                }
                Text(title, style = MaterialTheme.typography.titleMedium, color = AccentCyan)
            }
            Spacer(Modifier.height(2.dp))
            content()
        }
    }
}

@Composable
private fun KvRow(k: String, v: String, onCopy: (() -> Unit)? = null) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(k, style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.SemiBold, modifier = Modifier.width(88.dp))
        Text(v, style = MaterialTheme.typography.bodySmall, fontFamily = FontFamily.Monospace, modifier = Modifier.weight(1f))
        if (onCopy != null) {
            IconButton(onClick = onCopy, modifier = Modifier.size(24.dp)) {
                Icon(Icons.Outlined.ContentCopy, "Copy", modifier = Modifier.size(14.dp))
            }
        }
    }
}

@Composable
private fun ComponentCard(title: String, items: List<String>) {
    InfoCard(title) {
        if (items.isEmpty()) Text("(none)", style = MaterialTheme.typography.bodySmall)
        else items.take(200).forEach {
            Text(it, style = MaterialTheme.typography.bodySmall, fontFamily = FontFamily.Monospace)
        }
        if (items.size > 200) {
            Text("… and ${items.size - 200} more", style = MaterialTheme.typography.bodySmall, color = AccentCyan)
        }
    }
}
