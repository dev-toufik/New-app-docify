package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.Redo
import androidx.compose.material.icons.automirrored.rounded.RotateRight
import androidx.compose.material.icons.automirrored.rounded.Undo
import androidx.compose.material.icons.outlined.AddAPhoto
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.Crop
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.DriveFileRenameOutline
import androidx.compose.material.icons.outlined.Favorite
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material.icons.outlined.FileCopy
import androidx.compose.material.icons.outlined.IosShare
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.material.icons.outlined.PhotoLibrary
import androidx.compose.material.icons.outlined.Print
import androidx.compose.material.icons.outlined.TextFields
import androidx.compose.material.icons.outlined.Draw
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.Label
import androidx.compose.material.icons.outlined.WaterDrop
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CenterAlignedTopAppBar
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.model.DocumentCategory
import com.example.model.ScanDocument
import com.example.model.ScanPage
import com.example.model.formatByteSize
import com.example.ui.theme.GlassCard
import com.example.ui.theme.liquidGlass
import java.io.File

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DocumentScreen(
    document: ScanDocument,
    canUndo: Boolean,
    canRedo: Boolean,
    ocrRunning: Boolean,
    onBack: () -> Unit,
    onUndo: () -> Unit,
    onRedo: () -> Unit,
    onRename: (String) -> Unit,
    onToggleFavorite: () -> Unit,
    onDuplicateDocument: () -> Unit,
    onDeleteDocument: () -> Unit,
    onAddPageCamera: () -> Unit,
    onAddPageGallery: () -> Unit,
    onOpenExportSheet: () -> Unit,
    onRunOcr: () -> Unit,
    onCopyOcr: (String) -> Unit,
    onPreviewPage: (Int) -> Unit,
    onEditPage: (ScanPage) -> Unit,
    onRotatePage: (ScanPage) -> Unit,
    onDuplicatePage: (ScanPage) -> Unit,
    onMovePage: (Int, Int) -> Unit,
    onDeletePage: (ScanPage) -> Unit,
    onOpenOcrEditor: () -> Unit = {},
    onOpenWatermark: () -> Unit = {},
    onPrintPdf: () -> Unit = {},
    onMarkupPage: (ScanPage) -> Unit = {},
    onSignPage: (ScanPage) -> Unit = {},
    onSetCategory: (DocumentCategory) -> Unit = {},
    onShareLongImage: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    BackHandler(onBack = onBack)
    var showMoreMenu by remember { mutableStateOf(false) }
    var showRenameDialog by remember { mutableStateOf(false) }
    var renameInput by remember(document.title) { mutableStateOf(document.title) }
    var showDeleteConfirm by remember { mutableStateOf(false) }
    var showCategoryDialog by remember { mutableStateOf(false) }
    var showOcrDialog by remember { mutableStateOf(false) }
    var pageToDelete by remember { mutableStateOf<ScanPage?>(null) }

    val orderedPages = remember(document.pages) { document.pages.sortedBy { it.orderIndex } }

    Scaffold(
        containerColor = Color.Transparent,
        topBar = {
            Column {
                CenterAlignedTopAppBar(
                    colors = TopAppBarDefaults.centerAlignedTopAppBarColors(
                        containerColor = Color.Transparent
                    ),
                    title = {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text(
                                text = document.title,
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = "${orderedPages.size} page${if (orderedPages.size == 1) "" else "s"} · ${formatByteSize(document.totalByteSize)}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    },
                    navigationIcon = {
                        IconButton(onClick = onBack, modifier = Modifier.testTag("doc_back_button")) {
                            Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back")
                        }
                    },
                    actions = {
                        if (canUndo) {
                            IconButton(onClick = onUndo, modifier = Modifier.testTag("doc_undo_button")) {
                                Icon(Icons.AutoMirrored.Rounded.Undo, contentDescription = "Undo")
                            }
                        }
                        if (canRedo) {
                            IconButton(onClick = onRedo, modifier = Modifier.testTag("doc_redo_button")) {
                                Icon(Icons.AutoMirrored.Rounded.Redo, contentDescription = "Redo")
                            }
                        }
                        IconButton(onClick = onToggleFavorite) {
                            Icon(
                                imageVector = if (document.isFavorite) Icons.Outlined.Favorite else Icons.Outlined.FavoriteBorder,
                                contentDescription = "Favorite",
                                tint = if (document.isFavorite) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface
                            )
                        }
                        IconButton(onClick = { showMoreMenu = true }) {
                            Icon(Icons.Outlined.MoreVert, contentDescription = "More options")
                            DropdownMenu(expanded = showMoreMenu, onDismissRequest = { showMoreMenu = false }) {
                                DropdownMenuItem(
                                    text = { Text("Rename") },
                                    leadingIcon = { Icon(Icons.Outlined.DriveFileRenameOutline, null) },
                                    onClick = { showMoreMenu = false; showRenameDialog = true }
                                )
                                DropdownMenuItem(
                                    text = { Text("Category: ${document.category.label}") },
                                    leadingIcon = { Icon(Icons.Outlined.Label, null) },
                                    onClick = { showMoreMenu = false; showCategoryDialog = true }
                                )
                                DropdownMenuItem(
                                    text = { Text("Add Watermark") },
                                    leadingIcon = { Icon(Icons.Outlined.WaterDrop, null) },
                                    onClick = { showMoreMenu = false; onOpenWatermark() }
                                )
                                DropdownMenuItem(
                                    text = { Text("Print PDF") },
                                    leadingIcon = { Icon(Icons.Outlined.Print, null) },
                                    onClick = { showMoreMenu = false; onPrintPdf() }
                                )
                                DropdownMenuItem(
                                    text = { Text("Add from Gallery") },
                                    leadingIcon = { Icon(Icons.Outlined.PhotoLibrary, null) },
                                    onClick = { showMoreMenu = false; onAddPageGallery() }
                                )
                                DropdownMenuItem(
                                    text = { Text("Share as Long Image") },
                                    leadingIcon = { Icon(Icons.Outlined.IosShare, null) },
                                    onClick = { showMoreMenu = false; onShareLongImage() }
                                )
                                DropdownMenuItem(
                                    text = { Text("Duplicate Document") },
                                    leadingIcon = { Icon(Icons.Outlined.FileCopy, null) },
                                    onClick = { showMoreMenu = false; onDuplicateDocument() }
                                )
                                DropdownMenuItem(
                                    text = { Text("Delete Document", color = MaterialTheme.colorScheme.error) },
                                    leadingIcon = { Icon(Icons.Outlined.Delete, null, tint = MaterialTheme.colorScheme.error) },
                                    onClick = { showMoreMenu = false; showDeleteConfirm = true }
                                )
                            }
                        }
                    }
                )
                androidx.compose.material3.HorizontalDivider(
                    thickness = 0.75.dp,
                    color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)
                )
            }
        },
        floatingActionButton = {
            ExtendedFloatingActionButton(
                onClick = onAddPageCamera,
                containerColor = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary,
                shape = RoundedCornerShape(18.dp),
                icon = { Icon(Icons.Outlined.AddAPhoto, contentDescription = null) },
                text = { Text("Add Page", fontWeight = FontWeight.SemiBold) },
                modifier = Modifier
                    .border(1.dp, Color.White.copy(alpha = 0.35f), RoundedCornerShape(18.dp))
                    .testTag("doc_add_page_fab")
            )
        },
        bottomBar = {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 10.dp)
                    .liquidGlass(shape = RoundedCornerShape(22.dp), strong = true, elevation = 10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                        OutlinedButton(
                            onClick = onOpenOcrEditor,
                            enabled = !ocrRunning,
                            shape = RoundedCornerShape(10.dp),
                            border = BorderStroke(0.75.dp, MaterialTheme.colorScheme.outline),
                            modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("doc_ocr_button")
                        ) {
                            Icon(Icons.Outlined.TextFields, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(if (ocrRunning) "Reading..." else if (document.ocrText.isNotBlank()) "Edit OCR" else "OCR Editor")
                        }
                        Button(
                            onClick = onOpenExportSheet,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("doc_export_button")
                        ) {
                            Icon(Icons.Outlined.IosShare, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Export")
                        }
                }
            }
        },
        modifier = modifier
    ) { padding ->
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(padding),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 92.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            if (document.isSensitive) {
                item {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.secondaryContainer,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(Icons.Outlined.Lock, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(16.dp))
                            Text("Sensitive ID document — excluded from automatic cloud backup", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSecondaryContainer)
                        }
                    }
                }
            }

            itemsIndexed(orderedPages, key = { _, p -> p.id }) { index, page ->
                GlassCard(
                    shape = RoundedCornerShape(20.dp),
                    elevation = 6.dp,
                    modifier = Modifier.fillMaxWidth().testTag("page_card_$index")
                ) {
                    Row(
                        modifier = Modifier.padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .width(84.dp)
                                .aspectRatio(0.75f)
                                .clip(RoundedCornerShape(10.dp))
                                .background(MaterialTheme.colorScheme.surfaceVariant)
                                .clickable { onPreviewPage(index) }
                        ) {
                            val pageThumbReq = com.example.ui.components.rememberImageRequest(page.processedImagePath, 84.dp, 112.dp)
                            AsyncImage(
                                model = pageThumbReq,
                                contentDescription = "Page ${index + 1}",
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize()
                            )
                            Surface(
                                shape = RoundedCornerShape(6.dp),
                                color = Color.Black.copy(alpha = 0.65f),
                                modifier = Modifier.align(Alignment.TopStart).padding(5.dp)
                            ) {
                                Text(
                                    text = "${index + 1}",
                                    color = Color.White,
                                    style = MaterialTheme.typography.labelSmall,
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                )
                            }
                        }

                        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text(
                                text = buildString {
                                    append("Page ${index + 1}")
                                    if (page.sideLabel != "NONE") append(" · ${page.sideLabel}")
                                },
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold
                            )
                            Text(
                                text = "${page.filter.displayLabel} · ${page.rotationDegrees}°",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Row(horizontalArrangement = Arrangement.spacedBy(0.dp)) {
                                IconButton(onClick = { onEditPage(page) }) {
                                    Icon(Icons.Outlined.Crop, contentDescription = "Crop or enhance", modifier = Modifier.size(19.dp))
                                }
                                IconButton(onClick = { onMarkupPage(page) }) {
                                    Icon(Icons.Outlined.Edit, contentDescription = "Markup page", modifier = Modifier.size(19.dp))
                                }
                                IconButton(onClick = { onSignPage(page) }) {
                                    Icon(Icons.Outlined.Draw, contentDescription = "Sign page", modifier = Modifier.size(19.dp))
                                }
                                IconButton(onClick = { onRotatePage(page) }) {
                                    Icon(Icons.AutoMirrored.Rounded.RotateRight, contentDescription = "Rotate", modifier = Modifier.size(19.dp))
                                }
                                IconButton(onClick = { pageToDelete = page }) {
                                    Icon(Icons.Outlined.Delete, contentDescription = "Delete page", tint = MaterialTheme.colorScheme.error, modifier = Modifier.size(19.dp))
                                }
                            }
                        }

                        Column {
                            IconButton(
                                onClick = { onMovePage(index, index - 1) },
                                enabled = index > 0
                            ) {
                                Icon(Icons.Rounded.ArrowUpward, contentDescription = "Move up")
                            }
                            IconButton(
                                onClick = { onMovePage(index, index + 1) },
                                enabled = index < orderedPages.lastIndex
                            ) {
                                Icon(Icons.Rounded.ArrowDownward, contentDescription = "Move down")
                            }
                        }
                    }
                }
            }
        }
    }

    if (showRenameDialog) {
        AlertDialog(
            onDismissRequest = { showRenameDialog = false },
            title = { Text("Rename Document") },
            text = { OutlinedTextField(value = renameInput, onValueChange = { renameInput = it }, singleLine = true) },
            confirmButton = {
                TextButton(onClick = { onRename(renameInput); showRenameDialog = false }) { Text("Save") }
            },
            dismissButton = { TextButton(onClick = { showRenameDialog = false }) { Text("Cancel") } }
        )
    }

    if (showOcrDialog) {
        AlertDialog(
            onDismissRequest = { showOcrDialog = false },
            title = { Text("Recognized Text (OCR)") },
            text = {
                Column(modifier = Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(document.ocrText.ifBlank { "No text extracted yet." }, style = MaterialTheme.typography.bodySmall)
                }
            },
            confirmButton = {
                Row {
                    TextButton(onClick = { onRunOcr(); showOcrDialog = false }) { Text("Re-scan") }
                    TextButton(onClick = { onCopyOcr(document.ocrText) }) {
                        Icon(Icons.Outlined.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Copy")
                    }
                }
            },
            dismissButton = { TextButton(onClick = { showOcrDialog = false }) { Text("Close") } }
        )
    }

    if (showDeleteConfirm) {
        AlertDialog(
            onDismissRequest = { showDeleteConfirm = false },
            title = { Text("Delete Document?") },
            text = { Text("Remove \"${document.title}\" and all its pages from this device?") },
            confirmButton = {
                TextButton(onClick = { onDeleteDocument(); showDeleteConfirm = false }) {
                    Text("Delete", color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = { TextButton(onClick = { showDeleteConfirm = false }) { Text("Cancel") } }
        )
    }

    pageToDelete?.let { target ->
        AlertDialog(
            onDismissRequest = { pageToDelete = null },
            title = { Text("Delete Page?") },
            text = { Text("Remove this page from the document?") },
            confirmButton = {
                TextButton(onClick = { onDeletePage(target); pageToDelete = null }) {
                    Text("Delete", color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = { TextButton(onClick = { pageToDelete = null }) { Text("Cancel") } }
        )
    }

    if (showCategoryDialog) {
        AlertDialog(
            onDismissRequest = { showCategoryDialog = false },
            title = { Text("Document Category") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    DocumentCategory.entries.forEach { cat ->
                        val selected = cat == document.category
                        Surface(
                            onClick = { onSetCategory(cat); showCategoryDialog = false },
                            shape = RoundedCornerShape(10.dp),
                            color = if (selected) MaterialTheme.colorScheme.primaryContainer else Color.Transparent,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = cat.label,
                                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                                color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 12.dp)
                            )
                        }
                    }
                }
            },
            confirmButton = {},
            dismissButton = { TextButton(onClick = { showCategoryDialog = false }) { Text("Close") } }
        )
    }
}
