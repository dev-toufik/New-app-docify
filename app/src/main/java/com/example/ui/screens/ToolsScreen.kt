package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.outlined.CallSplit
import androidx.compose.material.icons.outlined.Compress
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.DriveFileRenameOutline
import androidx.compose.material.icons.outlined.FilterNone
import androidx.compose.material.icons.outlined.GraphicEq
import androidx.compose.material.icons.outlined.Image
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.Merge
import androidx.compose.material.icons.outlined.PhotoLibrary
import androidx.compose.material.icons.outlined.PictureAsPdf
import androidx.compose.material.icons.outlined.SwapHoriz
import androidx.compose.material.icons.outlined.TextFields
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material.icons.outlined.Draw
import androidx.compose.material.icons.outlined.Print
import androidx.compose.material.icons.outlined.WaterDrop
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilterChip
import androidx.compose.material3.IconButton
import androidx.compose.material3.Checkbox
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.example.model.ScanDocument
import com.example.ui.ToolsResult
import com.example.ui.theme.GlassCard
import com.example.ui.theme.LocalLiquidGlass
import com.example.ui.theme.glassPressScale

private enum class ActiveToolDialog {
    MERGE, SPLIT, COMPRESS, EXTRACT, PDF_TO_IMAGES, RENAME, PROTECT, OCR, OCR_EDITOR, WATERMARK, PRINT
}

private data class ToolRowItem(
    val title: String,
    val subtitle: String,
    val icon: ImageVector,
    val testTag: String,
    val onClick: () -> Unit
)

@Composable
fun ToolsScreen(
    documents: List<ScanDocument>,
    toolsResult: ToolsResult?,
    onClearResult: () -> Unit,
    onCopyText: (String) -> Unit,
    onImagesToPdf: () -> Unit,
    onImportPdf: () -> Unit,
    onOpenPdfViewer: () -> Unit = {},
    onMerge: (List<Long>, String) -> Unit,
    onSplit: (Long, Int) -> Unit,
    onCompress: (Long, Int) -> Unit,
    onExtract: (Long, List<Int>, String) -> Unit,
    onPdfToImages: (Long) -> Unit,
    onRename: (Long, String) -> Unit,
    onProtect: (Long, String) -> Unit,
    onRunOcr: (Long) -> Unit,
    onOpenImageTools: () -> Unit = {},
    onOpenAudioEditor: () -> Unit = {},
    onOpenConverter: () -> Unit = {},
    onOpenCompressor: () -> Unit = {},
    onOpenSignatureStudio: () -> Unit = {},
    onOpenOcrEditor: (Long) -> Unit = {},
    onOpenWatermark: (Long) -> Unit = {},
    onPrintDocument: (Long) -> Unit = {},
    onSplitRanges: (Long, String) -> Unit = { _, _ -> },
    onSplitIndividual: (Long) -> Unit = {},
    onSplitInterval: (Long, Int) -> Unit = { _, _ -> },
    modifier: Modifier = Modifier
) {
    var activeDialog by remember { mutableStateOf<ActiveToolDialog?>(null) }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 120.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        item {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp), modifier = Modifier.padding(top = 4.dp)) {
                Text("Tools", style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
                Text(
                    "All processing happens offline on your device",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        item {
            ToolGroupSection(
                header = "Image, Audio & File Studio",
                items = listOf(
                    ToolRowItem("Image Tools", "Resize, crop, filter, convert, compress & collage", Icons.Outlined.Tune, "tool_image_studio", onOpenImageTools),
                    ToolRowItem("Audio Editor", "Trim, merge, volume, fade & export M4A/AAC/WAV", Icons.Outlined.GraphicEq, "tool_audio_editor", onOpenAudioEditor),
                    ToolRowItem("File Converter", "Convert images, PDF & audio to real formats", Icons.Outlined.SwapHoriz, "tool_file_converter", onOpenConverter),
                    ToolRowItem("File Compressor", "Shrink images, PDFs & audio with size readout", Icons.Outlined.Compress, "tool_file_compressor", onOpenCompressor)
                )
            )
        }

        item {
            ToolGroupSection(
                header = "Smart Text, Sign & Import",
                items = listOf(
                    ToolRowItem("OCR Text Editor", "Recognize, edit, search, replace & export TXT", Icons.Outlined.TextFields, "tool_ocr_editor") { activeDialog = ActiveToolDialog.OCR_EDITOR },
                    ToolRowItem("Signature Studio", "Draw, save & reuse transparent PNG signatures", Icons.Outlined.Draw, "tool_signature_studio", onOpenSignatureStudio),
                    ToolRowItem("Recognize Text (OCR)", "Quick offline scan text readout", Icons.Outlined.TextFields, "tool_ocr") { activeDialog = ActiveToolDialog.OCR },
                    ToolRowItem("Images to PDF", "Combine gallery photos into a PDF", Icons.Outlined.PhotoLibrary, "tool_images_to_pdf", onImagesToPdf),
                    ToolRowItem("Open PDF Viewer", "View any PDF with zoom & page navigation", Icons.Outlined.PictureAsPdf, "tool_open_pdf_viewer", onOpenPdfViewer),
                    ToolRowItem("Import Existing PDF", "Convert PDF pages into an editable scan", Icons.Outlined.PictureAsPdf, "tool_import_pdf", onImportPdf)
                )
            )
        }

        item {
            ToolGroupSection(
                header = "PDF Utilities",
                items = listOf(
                    ToolRowItem("Merge PDFs", "Join and reorder multiple documents into one", Icons.Outlined.Merge, "tool_merge") { activeDialog = ActiveToolDialog.MERGE },
                    ToolRowItem("Split PDF", "Split by page, range, interval, or single pages", Icons.Outlined.CallSplit, "tool_split") { activeDialog = ActiveToolDialog.SPLIT },
                    ToolRowItem("Watermark PDF", "Add custom text or logo watermark with preview", Icons.Outlined.WaterDrop, "tool_watermark") { activeDialog = ActiveToolDialog.WATERMARK },
                    ToolRowItem("Extract Pages", "Save selected pages as a new PDF", Icons.Outlined.FilterNone, "tool_extract") { activeDialog = ActiveToolDialog.EXTRACT },
                    ToolRowItem("Compress PDF", "Reduce size for quick sharing", Icons.Outlined.Compress, "tool_compress") { activeDialog = ActiveToolDialog.COMPRESS },
                    ToolRowItem("PDF to Images", "Export every page as JPG in a ZIP", Icons.Outlined.Image, "tool_pdf_to_images") { activeDialog = ActiveToolDialog.PDF_TO_IMAGES },
                    ToolRowItem("Print PDF", "Send any document to Android Print Service", Icons.Outlined.Print, "tool_print_pdf") { activeDialog = ActiveToolDialog.PRINT }
                )
            )
        }

        item {
            ToolGroupSection(
                header = "Security & Manage",
                items = listOf(
                    ToolRowItem("Password Protect", "Encrypt PDF with RC4-128 password", Icons.Outlined.Lock, "tool_protect") { activeDialog = ActiveToolDialog.PROTECT },
                    ToolRowItem("Rename Document", "Quickly rename any saved file", Icons.Outlined.DriveFileRenameOutline, "tool_rename") { activeDialog = ActiveToolDialog.RENAME }
                )
            )
        }
    }

    toolsResult?.let { result ->
        AlertDialog(
            onDismissRequest = onClearResult,
            title = { Text(result.title) },
            text = {
                Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                    Text(result.text, style = MaterialTheme.typography.bodySmall)
                }
            },
            confirmButton = {
                TextButton(onClick = { onCopyText(result.text) }) {
                    Icon(Icons.Outlined.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Copy")
                }
            },
            dismissButton = { TextButton(onClick = onClearResult) { Text("Close") } }
        )
    }

    when (activeDialog) {
        ActiveToolDialog.MERGE -> MergeDialog(documents, onDismiss = { activeDialog = null }, onConfirm = { ids, title ->
            onMerge(ids, title); activeDialog = null
        })
        ActiveToolDialog.SPLIT -> SplitDialog(
            documents = documents,
            onDismiss = { activeDialog = null },
            onSplitAfter = { id, page -> onSplit(id, page); activeDialog = null },
            onSplitRanges = { id, expr -> onSplitRanges(id, expr); activeDialog = null },
            onSplitIndividual = { id -> onSplitIndividual(id); activeDialog = null },
            onSplitInterval = { id, step -> onSplitInterval(id, step); activeDialog = null }
        )
        ActiveToolDialog.COMPRESS -> CompressDialog(documents, onDismiss = { activeDialog = null }, onConfirm = { id, q ->
            onCompress(id, q); activeDialog = null
        })
        ActiveToolDialog.EXTRACT -> ExtractDialog(documents, onDismiss = { activeDialog = null }, onConfirm = { id, pages, title ->
            onExtract(id, pages, title); activeDialog = null
        })
        ActiveToolDialog.PDF_TO_IMAGES -> SingleDocPickerDialog("Export Pages as Images (ZIP)", documents, { activeDialog = null }) { doc ->
            onPdfToImages(doc.id); activeDialog = null
        }
        ActiveToolDialog.RENAME -> RenameToolDialog(documents, { activeDialog = null }) { id, title ->
            onRename(id, title); activeDialog = null
        }
        ActiveToolDialog.PROTECT -> ProtectPdfDialog(documents, { activeDialog = null }) { id, pwd ->
            onProtect(id, pwd); activeDialog = null
        }
        ActiveToolDialog.OCR -> SingleDocPickerDialog("Recognize Text (OCR)", documents, { activeDialog = null }) { doc ->
            onRunOcr(doc.id); activeDialog = null
        }
        ActiveToolDialog.OCR_EDITOR -> SingleDocPickerDialog("Open OCR Text Editor", documents, { activeDialog = null }) { doc ->
            onOpenOcrEditor(doc.id); activeDialog = null
        }
        ActiveToolDialog.WATERMARK -> SingleDocPickerDialog("Watermark Document", documents, { activeDialog = null }) { doc ->
            onOpenWatermark(doc.id); activeDialog = null
        }
        ActiveToolDialog.PRINT -> SingleDocPickerDialog("Print PDF", documents, { activeDialog = null }) { doc ->
            onPrintDocument(doc.id); activeDialog = null
        }
        null -> Unit
    }
}

@Composable
private fun ToolGroupSection(
    header: String,
    items: List<ToolRowItem>
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
            text = header.uppercase(),
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 4.dp)
        )
        val glass = LocalLiquidGlass.current
        GlassCard(
            shape = RoundedCornerShape(20.dp),
            elevation = 6.dp,
            modifier = Modifier.fillMaxWidth()
        ) {
            Column {
                items.forEachIndexed { idx, item ->
                    val interactionSource = remember { MutableInteractionSource() }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .glassPressScale(interactionSource, pressedScale = 0.985f)
                            .clickable(
                                interactionSource = interactionSource,
                                indication = ripple(color = MaterialTheme.colorScheme.primary.copy(alpha = 0.18f)),
                                onClick = item.onClick
                            )
                            .padding(horizontal = 14.dp, vertical = 12.dp)
                            .testTag(item.testTag),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(40.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(
                                    Brush.verticalGradient(
                                        listOf(
                                            MaterialTheme.colorScheme.primaryContainer.copy(alpha = if (glass.isDark) 0.72f else 0.95f),
                                            MaterialTheme.colorScheme.primaryContainer.copy(alpha = if (glass.isDark) 0.36f else 0.62f)
                                        )
                                    )
                                )
                                .border(
                                    width = 0.8.dp,
                                    brush = Brush.verticalGradient(
                                        listOf(glass.rimHighlight, glass.rimShadow.copy(alpha = 0.2f))
                                    ),
                                    shape = RoundedCornerShape(12.dp)
                                ),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = item.icon,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(1.dp)) {
                            Text(item.title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Medium)
                            Text(item.subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f),
                            modifier = Modifier.size(20.dp)
                        )
                    }
                    if (idx < items.lastIndex) {
                        HorizontalDivider(
                            modifier = Modifier.padding(start = 64.dp),
                            thickness = 0.75.dp,
                            color = MaterialTheme.colorScheme.outlineVariant
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ScrollableDocPickerList(
    documents: List<ScanDocument>,
    selectedId: Long?,
    showPages: Boolean = true,
    onSelect: (ScanDocument) -> Unit
) {
    LazyColumn(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(max = 180.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        items(documents, key = { it.id }) { doc ->
            val isSelected = doc.id == selectedId
            Surface(
                onClick = { onSelect(doc) },
                shape = RoundedCornerShape(10.dp),
                color = if (isSelected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surface,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = if (showPages) "${doc.title} (${doc.pageCount}p)" else doc.title,
                    style = MaterialTheme.typography.bodySmall,
                    fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Normal,
                    color = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)
                )
            }
        }
    }
}

@Composable
private fun SingleDocPickerDialog(
    title: String,
    documents: List<ScanDocument>,
    onDismiss: () -> Unit,
    onPick: (ScanDocument) -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            if (documents.isEmpty()) Text("No documents saved yet. Scan a document first.")
            else LazyColumn(
                modifier = Modifier.fillMaxWidth().heightIn(max = 280.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                items(documents, key = { it.id }) { doc ->
                    TextButton(onClick = { onPick(doc) }, modifier = Modifier.fillMaxWidth()) {
                        Text("${doc.title} (${doc.pageCount}p)", modifier = Modifier.fillMaxWidth())
                    }
                }
            }
        },
        confirmButton = {},
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}

@Composable
private fun MergeDialog(documents: List<ScanDocument>, onDismiss: () -> Unit, onConfirm: (List<Long>, String) -> Unit) {
    val selected = remember { mutableStateListOf<Long>() }
    var title by remember { mutableStateOf("Merged Document") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Merge Documents") },
        text = {
            if (documents.size < 2) {
                Text("Save at least 2 documents to merge them into one PDF.")
            } else {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = title, onValueChange = { title = it }, label = { Text("Output name") }, singleLine = true)
                    if (selected.size >= 2) {
                        Text("Order (use arrows to reorder):", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                        selected.forEachIndexed { idx, id ->
                            val doc = documents.firstOrNull { it.id == id } ?: return@forEachIndexed
                            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                                Text("${idx + 1}. ${doc.title}", style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(1f))
                                IconButton(enabled = idx > 0, onClick = {
                                    val tmp = selected[idx - 1]; selected[idx - 1] = selected[idx]; selected[idx] = tmp
                                }) { Icon(Icons.Rounded.ArrowUpward, contentDescription = "Move up", modifier = Modifier.size(16.dp)) }
                                IconButton(enabled = idx < selected.lastIndex, onClick = {
                                    val tmp = selected[idx + 1]; selected[idx + 1] = selected[idx]; selected[idx] = tmp
                                }) { Icon(Icons.Rounded.ArrowDownward, contentDescription = "Move down", modifier = Modifier.size(16.dp)) }
                            }
                        }
                    }
                    LazyColumn(modifier = Modifier.fillMaxWidth().heightIn(max = 200.dp)) {
                        items(documents, key = { it.id }) { doc ->
                            val checked = doc.id in selected
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { if (checked) selected.remove(doc.id) else selected.add(doc.id) }
                                    .padding(vertical = 2.dp)
                            ) {
                                Checkbox(checked = checked, onCheckedChange = { if (it) selected.add(doc.id) else selected.remove(doc.id) })
                                Text("${doc.title} (${doc.pageCount}p)", style = MaterialTheme.typography.bodySmall)
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = { onConfirm(selected.toList(), title) }, enabled = selected.size >= 2) { Text("Merge") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}

@Composable
private fun SplitDialog(
    documents: List<ScanDocument>,
    onDismiss: () -> Unit,
    onSplitAfter: (Long, Int) -> Unit,
    onSplitRanges: (Long, String) -> Unit,
    onSplitIndividual: (Long) -> Unit,
    onSplitInterval: (Long, Int) -> Unit
) {
    val eligible = documents.filter { it.pageCount >= 2 }
    var chosen by remember { mutableStateOf(eligible.firstOrNull()) }
    var mode by remember { mutableStateOf(0) } // 0=After, 1=Ranges, 2=Interval, 3=Individual
    var splitAfter by remember { mutableStateOf("1") }
    var rangesInput by remember { mutableStateOf("1-2, 3-4") }
    var intervalInput by remember { mutableStateOf("2") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Split Document") },
        text = {
            if (eligible.isEmpty()) Text("You need a document with at least 2 pages to split.")
            else Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Select a document:", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                ScrollableDocPickerList(
                    documents = eligible,
                    selectedId = chosen?.id,
                    onSelect = { chosen = it }
                )
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf("After #", "Ranges", "Every N", "1 each").forEachIndexed { idx, label ->
                        FilterChip(selected = mode == idx, onClick = { mode = idx }, label = { Text(label) })
                    }
                }
                when (mode) {
                    0 -> OutlinedTextField(
                        value = splitAfter,
                        onValueChange = { splitAfter = it.filter { ch -> ch.isDigit() } },
                        label = { Text("Split after page # (1–${((chosen?.pageCount ?: 2) - 1).coerceAtLeast(1)})") },
                        singleLine = true
                    )
                    1 -> OutlinedTextField(
                        value = rangesInput,
                        onValueChange = { rangesInput = it },
                        label = { Text("Ranges (e.g. 1-2, 3-5)") },
                        singleLine = true
                    )
                    2 -> OutlinedTextField(
                        value = intervalInput,
                        onValueChange = { intervalInput = it.filter { ch -> ch.isDigit() } },
                        label = { Text("Pages per split PDF") },
                        singleLine = true
                    )
                    3 -> Text(
                        "Creates ${chosen?.pageCount ?: 0} separate single-page documents in your Library.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        },
        confirmButton = {
            val target = chosen
            val valid = when (mode) {
                0 -> target != null && (splitAfter.toIntOrNull() ?: 0) in 1 until target.pageCount
                1 -> target != null && rangesInput.isNotBlank()
                2 -> target != null && (intervalInput.toIntOrNull() ?: 0) in 1 until target.pageCount
                else -> target != null
            }
            TextButton(
                enabled = valid,
                onClick = {
                    val doc = chosen ?: return@TextButton
                    when (mode) {
                        0 -> onSplitAfter(doc.id, splitAfter.toInt())
                        1 -> onSplitRanges(doc.id, rangesInput)
                        2 -> onSplitInterval(doc.id, intervalInput.toInt())
                        3 -> onSplitIndividual(doc.id)
                    }
                }
            ) { Text("Split") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}

@Composable
private fun ExtractDialog(documents: List<ScanDocument>, onDismiss: () -> Unit, onConfirm: (Long, List<Int>, String) -> Unit) {
    var chosen by remember { mutableStateOf(documents.firstOrNull()) }
    var pageInput by remember { mutableStateOf("1") }
    var title by remember { mutableStateOf("Extracted Pages") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Extract Pages") },
        text = {
            if (documents.isEmpty()) Text("No documents saved yet.")
            else Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Select a document:", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                ScrollableDocPickerList(
                    documents = documents,
                    selectedId = chosen?.id,
                    onSelect = { chosen = it }
                )
                OutlinedTextField(value = pageInput, onValueChange = { pageInput = it }, label = { Text("Pages (e.g. 1,3,4)") }, singleLine = true)
                OutlinedTextField(value = title, onValueChange = { title = it }, label = { Text("New document name") }, singleLine = true)
            }
        },
        confirmButton = {
            TextButton(onClick = {
                val pages = pageInput.split(",").mapNotNull { it.trim().toIntOrNull() }
                chosen?.let { onConfirm(it.id, pages, title) }
            }, enabled = chosen != null) { Text("Extract") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}

@Composable
private fun CompressDialog(documents: List<ScanDocument>, onDismiss: () -> Unit, onConfirm: (Long, Int) -> Unit) {
    var chosen by remember { mutableStateOf(documents.firstOrNull()) }
    var quality by remember { mutableFloatStateOf(55f) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Compress PDF") },
        text = {
            if (documents.isEmpty()) Text("No documents saved yet.")
            else Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Select a document:", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                ScrollableDocPickerList(
                    documents = documents,
                    selectedId = chosen?.id,
                    onSelect = { chosen = it }
                )
                Text("JPEG Quality: ${quality.toInt()}% (lower = smaller file)", style = MaterialTheme.typography.bodySmall)
                Slider(value = quality, onValueChange = { quality = it }, valueRange = 35f..90f)
            }
        },
        confirmButton = {
            TextButton(onClick = { chosen?.let { onConfirm(it.id, quality.toInt()) } }, enabled = chosen != null) { Text("Compress & Share") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}

@Composable
private fun ProtectPdfDialog(documents: List<ScanDocument>, onDismiss: () -> Unit, onConfirm: (Long, String) -> Unit) {
    var chosen by remember { mutableStateOf(documents.firstOrNull()) }
    var password by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Password Protect PDF") },
        text = {
            if (documents.isEmpty()) Text("No documents saved yet.")
            else Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Select a document:", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                ScrollableDocPickerList(
                    documents = documents,
                    selectedId = chosen?.id,
                    onSelect = { chosen = it }
                )
                OutlinedTextField(
                    value = password,
                    onValueChange = { password = it },
                    label = { Text("PDF Password") },
                    visualTransformation = PasswordVisualTransformation(),
                    singleLine = true
                )
            }
        },
        confirmButton = {
            TextButton(onClick = { chosen?.let { onConfirm(it.id, password) } }, enabled = chosen != null && password.isNotBlank()) { Text("Export Encrypted") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}

@Composable
private fun RenameToolDialog(documents: List<ScanDocument>, onDismiss: () -> Unit, onConfirm: (Long, String) -> Unit) {
    var chosen by remember { mutableStateOf(documents.firstOrNull()) }
    var text by remember(chosen?.id) { mutableStateOf(chosen?.title.orEmpty()) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Rename Document") },
        text = {
            if (documents.isEmpty()) Text("No documents saved yet.")
            else Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                ScrollableDocPickerList(
                    documents = documents,
                    selectedId = chosen?.id,
                    showPages = false,
                    onSelect = { chosen = it }
                )
                OutlinedTextField(value = text, onValueChange = { text = it }, label = { Text("New name") }, singleLine = true)
            }
        },
        confirmButton = {
            TextButton(onClick = { chosen?.let { onConfirm(it.id, text) } }, enabled = chosen != null && text.isNotBlank()) { Text("Save") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}
