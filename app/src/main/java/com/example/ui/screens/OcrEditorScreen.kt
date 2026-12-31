package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Redo
import androidx.compose.material.icons.automirrored.rounded.Undo
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.DocumentScanner
import androidx.compose.material.icons.outlined.FindReplace
import androidx.compose.material.icons.outlined.Save
import androidx.compose.material.icons.outlined.SelectAll
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.dp
import com.example.model.ScanDocument
import com.example.ui.theme.GlassButton
import com.example.ui.theme.GlassButtonStyle
import com.example.ui.theme.GlassCard
import com.example.ui.theme.GlassToolbar
import com.example.ui.theme.GlassTopBar

/**
 * Full-featured on-device OCR Text Editor supporting per-page or combined editing,
 * search, find & replace, undo/redo, select all, copy, share, save to Room, and TXT export.
 */
@Composable
fun OcrEditorScreen(
    document: ScanDocument,
    ocrRunning: Boolean,
    onRunOcr: () -> Unit,
    onSavePerPageOcr: (Map<Long, String>) -> Unit,
    onCopyText: (String) -> Unit,
    onShareText: (String, String) -> Unit,
    onExportTxt: (String, String) -> Unit,
    onBack: () -> Unit
) {
    BackHandler(onBack = onBack)

    val sortedPages = remember(document.pages) { document.pages.sortedBy { it.orderIndex } }
    // -1 means Combined full document text
    var selectedTab by remember { mutableIntStateOf(-1) }
    val pageTexts = remember(document.id) {
        mutableStateListOf<String>().apply {
            sortedPages.forEach { add(it.ocrText) }
        }
    }
    var combinedField by remember(document.id) {
        val initial = if (sortedPages.any { it.ocrText.isNotBlank() }) {
            sortedPages.joinToString("\n\n") { it.ocrText }.trim()
        } else {
            document.ocrText
        }
        mutableStateOf(TextFieldValue(initial))
    }

    LaunchedEffect(document.ocrText, sortedPages.map { it.ocrText }) {
        val newCombined = if (sortedPages.any { it.ocrText.isNotBlank() }) {
            sortedPages.joinToString("\n\n") { it.ocrText }.trim()
        } else {
            document.ocrText
        }
        if (combinedField.text.isBlank() && newCombined.isNotBlank()) {
            combinedField = TextFieldValue(newCombined)
        }
        sortedPages.forEachIndexed { idx, p ->
            if (idx < pageTexts.size && pageTexts[idx].isBlank() && p.ocrText.isNotBlank()) {
                pageTexts[idx] = p.ocrText
            }
        }
    }

    val undoStack = remember { mutableStateListOf<String>() }
    val redoStack = remember { mutableStateListOf<String>() }

    var showFindBar by remember { mutableStateOf(false) }
    var findQuery by remember { mutableStateOf("") }
    var replaceQuery by remember { mutableStateOf("") }
    var statusNotice by remember { mutableStateOf<String?>(null) }

    fun currentText(): String =
        if (selectedTab < 0) combinedField.text else pageTexts.getOrElse(selectedTab) { "" }

    fun applyTextUpdate(newText: String, pushUndo: Boolean = true) {
        val prev = currentText()
        if (prev == newText) return
        if (pushUndo) {
            undoStack.add(prev)
            if (undoStack.size > 30) undoStack.removeAt(0)
            redoStack.clear()
        }
        if (selectedTab < 0) {
            combinedField = TextFieldValue(newText, TextRange(newText.length))
        } else if (selectedTab < pageTexts.size) {
            pageTexts[selectedTab] = newText
        }
    }

    val activeText = currentText()
    val matchCount = remember(activeText, findQuery) {
        if (findQuery.isBlank()) 0
        else Regex(Regex.escape(findQuery), RegexOption.IGNORE_CASE).findAll(activeText).count()
    }
    val wordCount = remember(activeText) {
        activeText.trim().split(Regex("\\s+")).count { it.isNotBlank() }
    }

    Column(modifier = Modifier.fillMaxSize()) {
        GlassTopBar(
            title = "OCR Text Editor",
            subtitle = "${document.title} • $wordCount words",
            onBack = onBack,
            actions = {
                IconButton(
                    enabled = undoStack.isNotEmpty(),
                    onClick = {
                        val prev = undoStack.removeLastOrNull() ?: return@IconButton
                        redoStack.add(currentText())
                        applyTextUpdate(prev, pushUndo = false)
                    }
                ) {
                    Icon(Icons.AutoMirrored.Rounded.Undo, contentDescription = "Undo")
                }
                IconButton(
                    enabled = redoStack.isNotEmpty(),
                    onClick = {
                        val next = redoStack.removeLastOrNull() ?: return@IconButton
                        undoStack.add(currentText())
                        applyTextUpdate(next, pushUndo = false)
                    }
                ) {
                    Icon(Icons.AutoMirrored.Rounded.Redo, contentDescription = "Redo")
                }
                IconButton(onClick = { showFindBar = !showFindBar }) {
                    Icon(Icons.Outlined.FindReplace, contentDescription = "Find and replace")
                }
            }
        )

        // Page selector chips
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 14.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            FilterChip(
                selected = selectedTab == -1,
                onClick = {
                    undoStack.clear()
                    redoStack.clear()
                    selectedTab = -1
                },
                label = { Text("All Pages") },
                leadingIcon = if (selectedTab == -1) {
                    { Icon(Icons.Rounded.Check, null, modifier = Modifier.size(16.dp)) }
                } else null
            )
            sortedPages.forEachIndexed { idx, _ ->
                FilterChip(
                    selected = selectedTab == idx,
                    onClick = {
                        undoStack.clear()
                        redoStack.clear()
                        selectedTab = idx
                    },
                    label = { Text("Page ${idx + 1}") }
                )
            }
        }

        Text(
            text = "On-device ML Kit OCR · Supports English & Latin; Bengali recognition depends on device model and scan sharpness.",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 2.dp)
        )

        AnimatedVisibility(visible = showFindBar) {
            GlassCard(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 6.dp),
                strong = true
            ) {
                Column(
                    modifier = Modifier.padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        OutlinedTextField(
                            value = findQuery,
                            onValueChange = { findQuery = it },
                            label = { Text("Find") },
                            singleLine = true,
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(12.dp)
                        )
                        OutlinedTextField(
                            value = replaceQuery,
                            onValueChange = { replaceQuery = it },
                            label = { Text("Replace") },
                            singleLine = true,
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(12.dp)
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = if (findQuery.isBlank()) "Type to search" else "$matchCount match(es)",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        GlassButton(
                            text = "Replace All",
                            style = GlassButtonStyle.SECONDARY,
                            enabled = findQuery.isNotBlank() && matchCount > 0,
                            onClick = {
                                val updated = activeText.replace(
                                    Regex(Regex.escape(findQuery), RegexOption.IGNORE_CASE),
                                    Regex.escapeReplacement(replaceQuery)
                                )
                                applyTextUpdate(updated)
                                statusNotice = "Replaced $matchCount occurrence(s)"
                            }
                        )
                    }
                }
            }
        }

        // Main editable text area
        GlassCard(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 6.dp)
        ) {
            Column(modifier = Modifier.fillMaxSize().padding(10.dp)) {
                if (activeText.isBlank() && !ocrRunning) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = "No OCR text yet. Run on-device ML Kit recognition:",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.weight(1f)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        GlassButton(
                            text = "Scan Text",
                            icon = Icons.Outlined.DocumentScanner,
                            onClick = onRunOcr
                        )
                    }
                }
                OutlinedTextField(
                    value = if (selectedTab < 0) combinedField else TextFieldValue(activeText, TextRange(activeText.length)),
                    onValueChange = { field ->
                        if (selectedTab < 0) {
                            if (field.text != combinedField.text) {
                                undoStack.add(combinedField.text)
                                if (undoStack.size > 30) undoStack.removeAt(0)
                                redoStack.clear()
                            }
                            combinedField = field
                        } else if (selectedTab < pageTexts.size) {
                            applyTextUpdate(field.text)
                        }
                    },
                    placeholder = { Text("Recognized text will appear here. You can edit freely.") },
                    modifier = Modifier.weight(1f).fillMaxWidth(),
                    shape = RoundedCornerShape(14.dp)
                )
                statusNotice?.let {
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = it,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary,
                        fontWeight = FontWeight.Medium
                    )
                }
            }
        }

        // Bottom action strip
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 14.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            GlassToolbar {
                IconButton(onClick = {
                    val text = currentText()
                    if (selectedTab < 0) {
                        combinedField = TextFieldValue(text, TextRange(0, text.length))
                    }
                    onCopyText(text)
                    statusNotice = "All text selected & copied"
                }) {
                    Icon(Icons.Outlined.SelectAll, contentDescription = "Select all and copy")
                }
                IconButton(onClick = { onCopyText(currentText()) }) {
                    Icon(Icons.Outlined.ContentCopy, contentDescription = "Copy text")
                }
                IconButton(onClick = { onShareText(document.title, currentText()) }) {
                    Icon(Icons.Outlined.Share, contentDescription = "Share text")
                }
                IconButton(onClick = { onExportTxt(document.title, currentText()) }) {
                    Icon(Icons.Rounded.Description, contentDescription = "Export TXT")
                }
                IconButton(enabled = !ocrRunning, onClick = onRunOcr) {
                    Icon(Icons.Outlined.DocumentScanner, contentDescription = "Re-run OCR")
                }
            }

            GlassButton(
                text = "Save Text",
                icon = Icons.Outlined.Save,
                onClick = {
                    val map = mutableMapOf<Long, String>()
                    if (selectedTab < 0) {
                        // Store full combined text on page 1 if single-page, or split cleanly across pages if unchanged
                        if (sortedPages.size == 1) {
                            map[sortedPages.first().id] = combinedField.text
                        } else {
                            sortedPages.forEachIndexed { idx, p ->
                                map[p.id] = pageTexts.getOrElse(idx) { p.ocrText }
                            }
                            if (map.isEmpty()) return@GlassButton
                            // Also preserve combined override via first page if user edited All Pages
                            val combinedJoined = sortedPages.joinToString("\n\n") { pageTexts.getOrElse(sortedPages.indexOf(it)) { "" } }.trim()
                            if (combinedField.text.trim() != combinedJoined) {
                                map[sortedPages.first().id] = combinedField.text
                                for (i in 1 until sortedPages.size) map[sortedPages[i].id] = ""
                            }
                        }
                    } else {
                        sortedPages.forEachIndexed { idx, p ->
                            map[p.id] = pageTexts.getOrElse(idx) { p.ocrText }
                        }
                    }
                    onSavePerPageOcr(map)
                    statusNotice = "Saved OCR text to document"
                }
            )
        }
        Spacer(modifier = Modifier.height(6.dp))
    }
}
