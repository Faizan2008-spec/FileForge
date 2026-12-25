package com.faizan.fileforge.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.FindReplace
import androidx.compose.material.icons.outlined.FolderOpen
import androidx.compose.material.icons.outlined.Redo
import androidx.compose.material.icons.outlined.Save
import androidx.compose.material.icons.outlined.Undo
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.input.OffsetMapping
import androidx.compose.ui.text.input.TransformedText
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.faizan.fileforge.core.StorageBackend
import com.faizan.fileforge.core.SyntaxHighlighter
import com.faizan.fileforge.model.AccessMode
import com.faizan.fileforge.ui.theme.AccentCyan
import com.faizan.fileforge.ui.theme.SlateBg
import com.faizan.fileforge.ui.theme.SlateCard
import com.faizan.fileforge.ui.theme.TextSecondary
import kotlinx.coroutines.launch

@Composable
fun EditorScreen(
    target: Pair<String, AccessMode>?,
    onPickNew: () -> Unit,
    onToast: (String) -> Unit
) {
    val scope = rememberCoroutineScope()
    var text by remember { mutableStateOf("") }
    var loading by remember { mutableStateOf(false) }
    var dirty by remember { mutableStateOf(false) }
    var showFind by remember { mutableStateOf(false) }
    var findQuery by remember { mutableStateOf("") }
    var replaceQuery by remember { mutableStateOf("") }
    val undoStack = remember { mutableStateListOf<String>() }
    val redoStack = remember { mutableStateListOf<String>() }

    val filePath = target?.first
    val mode = target?.second ?: AccessMode.LOCAL
    val ext = filePath?.substringAfterLast('.', "").orEmpty()

    LaunchedEffect(target) {
        if (target == null) return@LaunchedEffect
        loading = true
        StorageBackend.readText(target.first, target.second)
            .onSuccess {
                text = it
                dirty = false
                undoStack.clear()
                redoStack.clear()
            }
            .onFailure {
                onToast("Open failed: ${it.message}")
            }
        loading = false
    }

    val highlightTransform = remember(ext) {
        VisualTransformation { annotated ->
            TransformedText(SyntaxHighlighter.highlight(annotated.text, ext), OffsetMapping.Identity)
        }
    }

    Column(Modifier.fillMaxSize().background(SlateBg)) {
        Surface(tonalElevation = 3.dp, modifier = Modifier.fillMaxWidth()) {
            Row(
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = onPickNew) {
                    Icon(Icons.Outlined.FolderOpen, "Open file")
                }
                Column(Modifier.weight(1f)) {
                    Text(
                        filePath?.substringAfterLast('/')?.let { if (dirty) "$it *" else it } ?: "Code Editor",
                        style = MaterialTheme.typography.titleMedium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        if (filePath != null) "${mode.label} • ${text.lines().size} lines • ${text.length} chars" else "Tap a text/code file in Files",
                        style = MaterialTheme.typography.bodySmall
                    )
                }
                IconButton(onClick = {
                    if (undoStack.isNotEmpty()) {
                        redoStack.add(text)
                        text = undoStack.removeAt(undoStack.lastIndex)
                        dirty = true
                    }
                }) { Icon(Icons.Outlined.Undo, "Undo") }
                IconButton(onClick = {
                    if (redoStack.isNotEmpty()) {
                        undoStack.add(text)
                        text = redoStack.removeAt(redoStack.lastIndex)
                        dirty = true
                    }
                }) { Icon(Icons.Outlined.Redo, "Redo") }
                IconButton(onClick = { showFind = !showFind }) {
                    Icon(Icons.Outlined.FindReplace, "Find & Replace")
                }
                IconButton(
                    enabled = filePath != null,
                    onClick = {
                        val p = filePath ?: return@IconButton
                        scope.launch {
                            StorageBackend.writeText(p, text, mode)
                                .onSuccess { dirty = false; onToast("Saved $p") }
                                .onFailure { onToast("Save failed: ${it.message}") }
                        }
                    }
                ) { Icon(Icons.Outlined.Save, "Save", tint = if (dirty) AccentCyan else MaterialTheme.colorScheme.onSurface) }
            }
        }

        if (loading) LinearProgressIndicator(Modifier.fillMaxWidth())

        if (showFind) {
            Row(
                Modifier
                    .fillMaxWidth()
                    .background(SlateCard)
                    .padding(horizontal = 8.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                OutlinedTextField(
                    value = findQuery,
                    onValueChange = { findQuery = it },
                    placeholder = { Text("Find") },
                    singleLine = true,
                    modifier = Modifier.weight(1f)
                )
                OutlinedTextField(
                    value = replaceQuery,
                    onValueChange = { replaceQuery = it },
                    placeholder = { Text("Replace") },
                    singleLine = true,
                    modifier = Modifier.weight(1f)
                )
                Button(onClick = {
                    if (findQuery.isNotEmpty()) {
                        val count = text.split(findQuery).size - 1
                        if (count > 0) {
                            undoStack.add(text)
                            redoStack.clear()
                            text = text.replace(findQuery, replaceQuery)
                            dirty = true
                        }
                        onToast("Replaced $count occurrence(s)")
                    }
                }) { Text("All") }
            }
        }

        if (filePath == null) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text("No file open", style = MaterialTheme.typography.titleMedium)
                    Text("Open any code, XML, JSON, Smali, or text file from Files", style = MaterialTheme.typography.bodySmall)
                    Button(onClick = onPickNew, modifier = Modifier.padding(top = 12.dp)) {
                        Text("Browse Files")
                    }
                }
            }
        } else {
            val vScroll = rememberScrollState()
            val hScroll = rememberScrollState()
            val lineCount = remember(text) { text.count { it == '\n' } + 1 }
            val gutter = remember(lineCount) { (1..lineCount).joinToString("\n") }

            Row(
                Modifier
                    .fillMaxSize()
                    .verticalScroll(vScroll)
                    .padding(vertical = 8.dp)
            ) {
                Text(
                    text = gutter,
                    style = TextStyle(
                        fontFamily = FontFamily.Monospace,
                        fontSize = 12.5.sp,
                        lineHeight = 19.sp,
                        color = TextSecondary
                    ),
                    modifier = Modifier
                        .background(SlateCard)
                        .padding(horizontal = 8.dp, vertical = 2.dp)
                )
                Spacer(Modifier.width(8.dp))
                BasicTextField(
                    value = text,
                    onValueChange = { updated ->
                        if (updated != text) {
                            if (undoStack.size > 40) undoStack.removeAt(0)
                            undoStack.add(text)
                            redoStack.clear()
                            text = updated
                            dirty = true
                        }
                    },
                    textStyle = TextStyle(
                        fontFamily = FontFamily.Monospace,
                        fontSize = 12.5.sp,
                        lineHeight = 19.sp,
                        color = MaterialTheme.colorScheme.onBackground
                    ),
                    cursorBrush = SolidColor(AccentCyan),
                    visualTransformation = highlightTransform,
                    modifier = Modifier
                        .weight(1f)
                        .horizontalScroll(hScroll)
                        .padding(end = 12.dp, top = 2.dp, bottom = 120.dp)
                )
            }
        }
    }
}
