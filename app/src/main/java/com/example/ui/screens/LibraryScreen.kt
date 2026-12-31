package com.example.ui.screens

import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.DriveFileMove
import androidx.compose.material.icons.automirrored.outlined.Sort
import androidx.compose.material.icons.outlined.CreateNewFolder
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.DriveFileRenameOutline
import androidx.compose.material.icons.outlined.FileCopy
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material.icons.outlined.GridView
import androidx.compose.material.icons.outlined.IosShare
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.material.icons.outlined.ViewList
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.Merge
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material3.Checkbox
import androidx.compose.runtime.mutableStateListOf
import com.example.model.DocumentCategory
import com.example.model.LibraryTab
import com.example.model.ScanDocument
import com.example.model.ScanFolder
import com.example.model.SortOption
import com.example.ui.theme.GlassButton
import com.example.ui.theme.GlassButtonStyle
import com.example.ui.theme.GlassCard

@Composable
fun LibraryScreen(
    documents: List<ScanDocument>,
    folders: List<ScanFolder>,
    activeTab: LibraryTab,
    selectedFolderId: Long?,
    searchQuery: String,
    sortOption: SortOption,
    isGridView: Boolean,
    onTabSelected: (LibraryTab) -> Unit,
    onSelectFolder: (Long?) -> Unit,
    onSearchChange: (String) -> Unit,
    onSortChange: (SortOption) -> Unit,
    onToggleGridView: () -> Unit,
    onOpenDocument: (Long) -> Unit,
    onToggleFavorite: (ScanDocument) -> Unit,
    onRenameDocument: (Long, String) -> Unit,
    onDuplicateDocument: (ScanDocument) -> Unit,
    onDeleteDocument: (Long) -> Unit,
    onMoveDocumentToFolder: (Long, Long?) -> Unit,
    onCreateFolder: (String) -> Unit,
    onDeleteFolder: (Long) -> Unit,
    onRenameFolder: (Long, String) -> Unit = { _, _ -> },
    onBulkDelete: (List<Long>) -> Unit = {},
    onBulkMerge: (List<Long>) -> Unit = {},
    onExportDocument: (Long) -> Unit = {},
    modifier: Modifier = Modifier
) {
    var showSortMenu by remember { mutableStateOf(false) }
    var showNewFolderDialog by remember { mutableStateOf(false) }
    var newFolderName by remember { mutableStateOf("") }
    var docToRename by remember { mutableStateOf<ScanDocument?>(null) }
    var renameText by remember { mutableStateOf("") }
    var docToDelete by remember { mutableStateOf<ScanDocument?>(null) }
    var docToMove by remember { mutableStateOf<ScanDocument?>(null) }
    var folderToRename by remember { mutableStateOf<ScanFolder?>(null) }
    var folderRenameText by remember { mutableStateOf("") }
    var selectedCategory by remember { mutableStateOf<DocumentCategory?>(null) }
    var selectionMode by remember { mutableStateOf(false) }
    val selectedIds = remember { mutableStateListOf<Long>() }
    var showBulkDeleteConfirm by remember { mutableStateOf(false) }

    val displayedDocs = remember(documents, selectedCategory) {
        if (selectedCategory == null) documents else documents.filter { it.category == selectedCategory }
    }

    Column(modifier = modifier.fillMaxSize()) {
        // Clean classic header
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 16.dp, end = 6.dp, top = 8.dp, bottom = 6.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column {
                Text(
                    text = "Files",
                    style = MaterialTheme.typography.headlineMedium,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = "${documents.size} document${if (documents.size == 1) "" else "s"}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Row {
                IconButton(onClick = {
                    selectionMode = !selectionMode
                    if (!selectionMode) selectedIds.clear()
                }) {
                    Icon(
                        imageVector = if (selectionMode) Icons.Rounded.CheckCircle else Icons.Outlined.CheckCircle,
                        contentDescription = if (selectionMode) "Exit selection mode" else "Select multiple documents",
                        tint = if (selectionMode) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                IconButton(onClick = { showNewFolderDialog = true }, modifier = Modifier.testTag("new_folder_button")) {
                    Icon(Icons.Outlined.CreateNewFolder, contentDescription = "Create folder", tint = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                IconButton(onClick = { showSortMenu = true }, modifier = Modifier.testTag("sort_menu_button")) {
                    Icon(Icons.AutoMirrored.Outlined.Sort, contentDescription = "Sort documents", tint = MaterialTheme.colorScheme.onSurfaceVariant)
                    DropdownMenu(expanded = showSortMenu, onDismissRequest = { showSortMenu = false }) {
                        SortOption.entries.forEach { opt ->
                            DropdownMenuItem(
                                text = { Text(if (opt == sortOption) "✓ ${opt.label}" else opt.label) },
                                onClick = {
                                    onSortChange(opt)
                                    showSortMenu = false
                                }
                            )
                        }
                    }
                }
                IconButton(onClick = onToggleGridView, modifier = Modifier.testTag("library_toggle_view")) {
                    Icon(
                        imageVector = if (isGridView) Icons.Outlined.ViewList else Icons.Outlined.GridView,
                        contentDescription = "Toggle grid or list view",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }

        // Sleek borderless search bar
        ClassicSearchBar(
            query = searchQuery,
            placeholder = "Search filenames or OCR text",
            onQueryChange = onSearchChange,
            modifier = Modifier
                .padding(horizontal = 16.dp, vertical = 4.dp)
                .testTag("library_search_input")
        )

        // Primary library tabs
        LazyRow(
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            items(LibraryTab.entries) { tab ->
                FilterChip(
                    selected = activeTab == tab,
                    onClick = { onTabSelected(tab) },
                    label = { Text(tab.label) },
                    shape = RoundedCornerShape(8.dp),
                    modifier = Modifier.testTag("library_tab_${tab.name.lowercase()}")
                )
            }
        }

        // Category filter chips
        LazyRow(
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 2.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            item {
                FilterChip(
                    selected = selectedCategory == null,
                    onClick = { selectedCategory = null },
                    label = { Text("All Types") },
                    shape = RoundedCornerShape(8.dp)
                )
            }
            items(DocumentCategory.entries) { cat ->
                FilterChip(
                    selected = selectedCategory == cat,
                    onClick = { selectedCategory = if (selectedCategory == cat) null else cat },
                    label = { Text(cat.label) },
                    shape = RoundedCornerShape(8.dp)
                )
            }
        }

        if (selectionMode) {
            GlassCard(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp),
                strong = true
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text("${selectedIds.size} selected", style = MaterialTheme.typography.labelLarge, modifier = Modifier.weight(1f))
                    GlassButton(
                        text = "Merge",
                        icon = Icons.Outlined.Merge,
                        style = GlassButtonStyle.SECONDARY,
                        enabled = selectedIds.size >= 2,
                        onClick = {
                            onBulkMerge(selectedIds.toList())
                            selectedIds.clear()
                            selectionMode = false
                        }
                    )
                    GlassButton(
                        text = "Delete",
                        icon = Icons.Outlined.Delete,
                        style = GlassButtonStyle.DESTRUCTIVE,
                        enabled = selectedIds.isNotEmpty(),
                        onClick = { showBulkDeleteConfirm = true }
                    )
                }
            }
        }

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 104.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            if (activeTab == LibraryTab.FOLDERS) {
                item {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        if (folders.isEmpty()) {
                            GlassCard(
                                shape = RoundedCornerShape(18.dp),
                                elevation = 5.dp,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier.padding(14.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text(
                                        "No folders yet. Create one to group receipts, IDs, or notes.",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.weight(1f)
                                    )
                                    TextButton(onClick = { showNewFolderDialog = true }) { Text("Create") }
                                }
                            }
                        } else {
                            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                item {
                                    FilterChip(
                                        selected = selectedFolderId == null,
                                        onClick = { onSelectFolder(null) },
                                        label = { Text("All Folders") },
                                        shape = RoundedCornerShape(8.dp)
                                    )
                                }
                                items(folders, key = { it.id }) { folder ->
                                    Surface(
                                        onClick = { onSelectFolder(folder.id) },
                                        shape = RoundedCornerShape(8.dp),
                                        color = if (selectedFolderId == folder.id) MaterialTheme.colorScheme.primaryContainer
                                        else MaterialTheme.colorScheme.surface,
                                        border = BorderStroke(
                                            0.75.dp,
                                            if (selectedFolderId == folder.id) MaterialTheme.colorScheme.primary
                                            else MaterialTheme.colorScheme.outlineVariant
                                        )
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(start = 12.dp, end = 2.dp),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Icon(Icons.Outlined.Folder, contentDescription = null, modifier = Modifier.size(16.dp))
                                            Spacer(modifier = Modifier.width(6.dp))
                                            Text("${folder.name} (${folder.documentCount})", style = MaterialTheme.typography.labelLarge)
                                            IconButton(onClick = {
                                                folderToRename = folder
                                                folderRenameText = folder.name
                                            }) {
                                                Icon(
                                                    Icons.Outlined.DriveFileRenameOutline,
                                                    contentDescription = "Rename folder",
                                                    modifier = Modifier.size(16.dp)
                                                )
                                            }
                                            IconButton(onClick = { onDeleteFolder(folder.id) }) {
                                                Icon(Icons.Rounded.Close, contentDescription = "Remove folder", modifier = Modifier.size(16.dp))
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            if (displayedDocs.isEmpty()) {
                item {
                    Column(
                        modifier = Modifier.fillMaxWidth().padding(vertical = 48.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text("No documents found", style = MaterialTheme.typography.titleMedium)
                        Text(
                            "Scan a page or adjust your filter to see saved documents.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            } else if (isGridView && !selectionMode) {
                items(
                    items = displayedDocs.chunked(2),
                    key = { pair -> "lib_grid_${pair.joinToString("_") { it.id.toString() }}" }
                ) { pair ->
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                        pair.forEach { doc ->
                            DocumentGridCard(
                                doc = doc,
                                onClick = { onOpenDocument(doc.id) },
                                onToggleFavorite = { onToggleFavorite(doc) },
                                modifier = Modifier.weight(1f)
                            )
                        }
                        if (pair.size == 1) Spacer(modifier = Modifier.weight(1f))
                    }
                }
            } else {
                itemsIndexed(
                    items = displayedDocs,
                    key = { _, doc -> "lib_doc_${doc.id}" }
                ) { _, doc ->
                    var menuOpen by remember(doc.id) { mutableStateOf(false) }
                    val isSelected = doc.id in selectedIds
                    DocumentListRow(
                        doc = doc,
                        onClick = {
                            if (selectionMode) {
                                if (isSelected) selectedIds.remove(doc.id) else selectedIds.add(doc.id)
                            } else onOpenDocument(doc.id)
                        },
                        onToggleFavorite = { onToggleFavorite(doc) },
                        trailingContent = {
                            if (selectionMode) {
                                Checkbox(
                                    checked = isSelected,
                                    onCheckedChange = { if (it) selectedIds.add(doc.id) else selectedIds.remove(doc.id) }
                                )
                            } else IconButton(onClick = { menuOpen = true }) {
                                Icon(
                                    Icons.Outlined.MoreVert,
                                    contentDescription = "Document actions",
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(20.dp)
                                )
                                DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                                    DropdownMenuItem(
                                        text = { Text("Rename") },
                                        leadingIcon = { Icon(Icons.Outlined.DriveFileRenameOutline, null) },
                                        onClick = {
                                            menuOpen = false
                                            docToRename = doc
                                            renameText = doc.title
                                        }
                                    )
                                    DropdownMenuItem(
                                        text = { Text("Share / Export") },
                                        leadingIcon = { Icon(Icons.Outlined.IosShare, null) },
                                        onClick = {
                                            menuOpen = false
                                            onExportDocument(doc.id)
                                        }
                                    )
                                    DropdownMenuItem(
                                        text = { Text("Move to Folder") },
                                        leadingIcon = { Icon(Icons.AutoMirrored.Outlined.DriveFileMove, null) },
                                        onClick = {
                                            menuOpen = false
                                            docToMove = doc
                                        }
                                    )
                                    DropdownMenuItem(
                                        text = { Text("Duplicate") },
                                        leadingIcon = { Icon(Icons.Outlined.FileCopy, null) },
                                        onClick = {
                                            menuOpen = false
                                            onDuplicateDocument(doc)
                                        }
                                    )
                                    DropdownMenuItem(
                                        text = { Text("Delete", color = MaterialTheme.colorScheme.error) },
                                        leadingIcon = { Icon(Icons.Outlined.Delete, null, tint = MaterialTheme.colorScheme.error) },
                                        onClick = {
                                            menuOpen = false
                                            docToDelete = doc
                                        }
                                    )
                                }
                            }
                        }
                    )
                }
            }
        }
    }

    if (showNewFolderDialog) {
        AlertDialog(
            onDismissRequest = { showNewFolderDialog = false },
            title = { Text("New Folder") },
            text = {
                OutlinedTextField(
                    value = newFolderName,
                    onValueChange = { newFolderName = it },
                    label = { Text("Folder name") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    if (newFolderName.isNotBlank()) onCreateFolder(newFolderName.trim())
                    newFolderName = ""
                    showNewFolderDialog = false
                }) { Text("Create") }
            },
            dismissButton = { TextButton(onClick = { showNewFolderDialog = false }) { Text("Cancel") } }
        )
    }

    docToRename?.let { target ->
        AlertDialog(
            onDismissRequest = { docToRename = null },
            title = { Text("Rename Document") },
            text = {
                OutlinedTextField(
                    value = renameText,
                    onValueChange = { renameText = it },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    onRenameDocument(target.id, renameText)
                    docToRename = null
                }) { Text("Save") }
            },
            dismissButton = { TextButton(onClick = { docToRename = null }) { Text("Cancel") } }
        )
    }

    docToMove?.let { target ->
        AlertDialog(
            onDismissRequest = { docToMove = null },
            title = { Text("Move to Folder") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    TextButton(onClick = {
                        onMoveDocumentToFolder(target.id, null)
                        docToMove = null
                    }) { Text("None (Root Files)") }
                    folders.forEach { folder ->
                        TextButton(onClick = {
                            onMoveDocumentToFolder(target.id, folder.id)
                            docToMove = null
                        }) { Text(folder.name) }
                    }
                    if (folders.isEmpty()) {
                        Spacer(modifier = Modifier.height(4.dp))
                        Text("Create a folder first using the folder button.", style = MaterialTheme.typography.bodySmall)
                    }
                }
            },
            confirmButton = {},
            dismissButton = { TextButton(onClick = { docToMove = null }) { Text("Close") } }
        )
    }

    docToDelete?.let { target ->
        AlertDialog(
            onDismissRequest = { docToDelete = null },
            title = { Text("Delete Document") },
            text = { Text("Permanently remove \"${target.title}\" and all its pages from this device?") },
            confirmButton = {
                TextButton(onClick = {
                    onDeleteDocument(target.id)
                    docToDelete = null
                }) { Text("Delete", color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = { TextButton(onClick = { docToDelete = null }) { Text("Cancel") } }
        )
    }

    if (showBulkDeleteConfirm) {
        AlertDialog(
            onDismissRequest = { showBulkDeleteConfirm = false },
            title = { Text("Delete ${selectedIds.size} Document(s)?") },
            text = { Text("Permanently delete the selected documents and all their pages from this device?") },
            confirmButton = {
                TextButton(onClick = {
                    onBulkDelete(selectedIds.toList())
                    selectedIds.clear()
                    selectionMode = false
                    showBulkDeleteConfirm = false
                }) { Text("Delete All", color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = { TextButton(onClick = { showBulkDeleteConfirm = false }) { Text("Cancel") } }
        )
    }

    folderToRename?.let { target ->
        AlertDialog(
            onDismissRequest = { folderToRename = null },
            title = { Text("Rename Folder") },
            text = {
                OutlinedTextField(
                    value = folderRenameText,
                    onValueChange = { folderRenameText = it },
                    label = { Text("Folder name") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        val cleaned = folderRenameText.trim()
                        if (cleaned.isNotEmpty()) {
                            onRenameFolder(target.id, cleaned)
                        }
                        folderToRename = null
                    }
                ) { Text("Save") }
            },
            dismissButton = { TextButton(onClick = { folderToRename = null }) { Text("Cancel") } }
        )
    }
}
