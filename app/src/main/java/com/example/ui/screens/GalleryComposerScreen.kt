package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.RotateRight
import androidx.compose.material.icons.outlined.AddPhotoAlternate
import androidx.compose.material.icons.outlined.ArrowDownward
import androidx.compose.material.icons.outlined.ArrowUpward
import androidx.compose.material.icons.outlined.Collections
import androidx.compose.material.icons.outlined.Crop
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Image
import androidx.compose.material.icons.outlined.PictureAsPdf
import androidx.compose.material.icons.outlined.SwapHoriz
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material3.Button
import androidx.compose.material3.CenterAlignedTopAppBar
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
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
import com.example.model.GalleryComposeSession
import com.example.model.GalleryItemRole
import com.example.model.GalleryPickedItem
import com.example.model.PdfPageLayout
import com.example.model.PdfPageSize
import com.example.ui.components.rememberImageRequest
import java.io.File
import kotlin.math.ceil

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun GalleryComposerScreen(
    session: GalleryComposeSession,
    onTitleChange: (String) -> Unit,
    onLayoutChange: (PdfPageLayout) -> Unit,
    onPageSizeChange: (PdfPageSize) -> Unit,
    onBorderToggle: (Boolean) -> Unit,
    onMoveItem: (fromIndex: Int, toIndex: Int) -> Unit,
    onRemoveItem: (itemId: String) -> Unit,
    onRotateItem: (itemId: String) -> Unit,
    onCropItem: (itemId: String) -> Unit,
    onSetItemRole: (itemId: String, role: GalleryItemRole) -> Unit,
    onSwapFrontBack: () -> Unit,
    onAddMore: () -> Unit,
    onPreviewPdf: () -> Unit,
    onSaveDocument: () -> Unit,
    onSaveCombinedImage: (asPng: Boolean) -> Unit,
    onSaveSeparateOriginals: () -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    BackHandler(onBack = onBack)

    val pageCount = when (session.layout) {
        PdfPageLayout.ONE_PER_PAGE -> session.items.size
        PdfPageLayout.TWO_SIDE_BY_SIDE, PdfPageLayout.TWO_VERTICAL -> ceil(session.items.size / 2.0).toInt()
        PdfPageLayout.GRID_FOUR -> ceil(session.items.size / 4.0).toInt()
    }.coerceAtLeast(if (session.items.isEmpty()) 0 else 1)

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            CenterAlignedTopAppBar(
                colors = TopAppBarDefaults.centerAlignedTopAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background
                ),
                title = {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text("Compose Document", fontWeight = FontWeight.SemiBold)
                        Text(
                            text = "${session.items.size} selected · $pageCount PDF ${if (pageCount == 1) "page" else "pages"}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                },
                navigationIcon = {
                    IconButton(onClick = onBack, modifier = Modifier.testTag("gallery_composer_back")) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back")
                    }
                },
                actions = {
                    IconButton(onClick = onAddMore, modifier = Modifier.testTag("gallery_composer_add_more")) {
                        Icon(Icons.Outlined.AddPhotoAlternate, contentDescription = "Add more images")
                    }
                }
            )
        },
        modifier = modifier
    ) { padding ->
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(padding),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            item {
                OutlinedTextField(
                    value = session.title,
                    onValueChange = onTitleChange,
                    label = { Text("Document name") },
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth().testTag("gallery_composer_title")
                )
            }

            // Layout Mode Picker (Mode A / B / C / 4-Up Grid)
            item {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        "Page Layout",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold
                    )
                    val layouts = listOf(
                        Triple(PdfPageLayout.TWO_SIDE_BY_SIDE, "Side by Side (1 A4 Landscape Page)", "Front left, Back right — ideal for ID cards"),
                        Triple(PdfPageLayout.TWO_VERTICAL, "Vertical (1 A4 Portrait Page)", "Front top, Back bottom on one sheet"),
                        Triple(PdfPageLayout.ONE_PER_PAGE, "Separate PDF Pages", "Each image placed on its own page"),
                        Triple(PdfPageLayout.GRID_FOUR, "4-Up Grid", "Up to 4 images arranged neatly per page")
                    )
                    layouts.forEach { (layout, heading, desc) ->
                        val selected = session.layout == layout
                        Surface(
                            onClick = { onLayoutChange(layout) },
                            shape = RoundedCornerShape(14.dp),
                            color = if (selected) MaterialTheme.colorScheme.primaryContainer
                            else MaterialTheme.colorScheme.surface,
                            border = BorderStroke(
                                if (selected) 1.5.dp else 1.dp,
                                if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant
                            ),
                            modifier = Modifier.fillMaxWidth().testTag("gallery_layout_${layout.name.lowercase()}")
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                RadioButton(selected = selected, onClick = { onLayoutChange(layout) })
                                Spacer(Modifier.width(4.dp))
                                LayoutMiniDiagram(layout = layout, selected = selected)
                                Spacer(Modifier.width(12.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = heading,
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.SemiBold,
                                        color = if (selected) MaterialTheme.colorScheme.onPrimaryContainer
                                        else MaterialTheme.colorScheme.onSurface
                                    )
                                    Text(
                                        text = desc,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = if (selected) MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.85f)
                                        else MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Quick Page Size & Border options
            item {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text("Paper Size", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            listOf(PdfPageSize.A4, PdfPageSize.A5, PdfPageSize.LETTER).forEach { sz ->
                                FilterChip(
                                    selected = session.pageSize == sz,
                                    onClick = { onPageSizeChange(sz) },
                                    label = { Text(sz.label) }
                                )
                            }
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("Show clean border around items", style = MaterialTheme.typography.bodyMedium)
                            Switch(checked = session.showBorder, onCheckedChange = onBorderToggle)
                        }
                    }
                }
            }

            // Selected Images Header + Swap Helper
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        "Selected Images (${session.items.size})",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold
                    )
                    if (session.items.size == 2) {
                        OutlinedButton(
                            onClick = onSwapFrontBack,
                            shape = RoundedCornerShape(10.dp),
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                            modifier = Modifier.heightIn(min = 48.dp).testTag("gallery_swap_sides")
                        ) {
                            Icon(Icons.Outlined.SwapHoriz, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Swap Sides", style = MaterialTheme.typography.labelMedium)
                        }
                    }
                }
            }

            itemsIndexed(session.items, key = { _, item -> item.id }) { index, item ->
                GalleryPickedItemCard(
                    index = index,
                    total = session.items.size,
                    item = item,
                    onMoveUp = { onMoveItem(index, index - 1) },
                    onMoveDown = { onMoveItem(index, index + 1) },
                    onRotate = { onRotateItem(item.id) },
                    onCrop = { onCropItem(item.id) },
                    onRemove = { onRemoveItem(item.id) },
                    onRoleSelect = { role -> onSetItemRole(item.id, role) }
                )
            }

            // Actions Section (Preview PDF, Save Document, Mode D Combined JPG/PNG, Mode E Separate)
            item {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Button(
                        onClick = onPreviewPdf,
                        enabled = session.items.isNotEmpty(),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp).testTag("gallery_preview_pdf_button")
                    ) {
                        Icon(Icons.Outlined.Visibility, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text(
                            "Preview Final PDF ($pageCount ${if (pageCount == 1) "Page" else "Pages"})",
                            fontWeight = FontWeight.SemiBold
                        )
                    }

                    OutlinedButton(
                        onClick = onSaveDocument,
                        enabled = session.items.isNotEmpty(),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("gallery_save_doc_button")
                    ) {
                        Icon(Icons.Outlined.PictureAsPdf, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("Save to Docify Library")
                    }

                    if (session.items.size >= 2 && session.layout != PdfPageLayout.ONE_PER_PAGE) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            OutlinedButton(
                                onClick = { onSaveCombinedImage(false) },
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("gallery_save_combined_jpg")
                            ) {
                                Icon(Icons.Outlined.Image, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Combined JPG", maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                            OutlinedButton(
                                onClick = { onSaveCombinedImage(true) },
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("gallery_save_combined_png")
                            ) {
                                Icon(Icons.Outlined.Image, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Combined PNG", maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                        }
                    }

                    OutlinedButton(
                        onClick = onSaveSeparateOriginals,
                        enabled = session.items.isNotEmpty(),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("gallery_save_separate_button")
                    ) {
                        Icon(Icons.Outlined.Collections, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("Save Originals Separately (Pictures/Docify)")
                    }
                    Spacer(Modifier.height(16.dp))
                }
            }
        }
    }
}

@Composable
private fun GalleryPickedItemCard(
    index: Int,
    total: Int,
    item: GalleryPickedItem,
    onMoveUp: () -> Unit,
    onMoveDown: () -> Unit,
    onRotate: () -> Unit,
    onCrop: () -> Unit,
    onRemove: () -> Unit,
    onRoleSelect: (GalleryItemRole) -> Unit
) {
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(width = 78.dp, height = 62.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(MaterialTheme.colorScheme.surfaceVariant),
                    contentAlignment = Alignment.Center
                ) {
                    if (File(item.displayPath).exists()) {
                        val req = rememberImageRequest(item.displayPath, 78.dp, 62.dp)
                        AsyncImage(
                            model = req,
                            contentDescription = "Selected image ${index + 1}",
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize()
                        )
                    }
                    Surface(
                        color = Color.Black.copy(alpha = 0.68f),
                        shape = RoundedCornerShape(4.dp),
                        modifier = Modifier.align(Alignment.TopStart).padding(4.dp)
                    ) {
                        Text(
                            text = if (item.role != GalleryItemRole.NONE) item.role.label.uppercase() else "${index + 1}",
                            style = MaterialTheme.typography.labelSmall,
                            color = Color.White,
                            modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp)
                        )
                    }
                }

                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        text = when (item.role) {
                            GalleryItemRole.FRONT -> "Front Side (#${index + 1})"
                            GalleryItemRole.BACK -> "Back Side (#${index + 1})"
                            GalleryItemRole.NONE -> "Image #${index + 1}"
                        },
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        GalleryItemRole.entries.forEach { role ->
                            FilterChip(
                                selected = item.role == role,
                                onClick = { onRoleSelect(role) },
                                label = { Text(role.label, style = MaterialTheme.typography.labelSmall) }
                            )
                        }
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row {
                    IconButton(onClick = onMoveUp, enabled = index > 0) {
                        Icon(Icons.Outlined.ArrowUpward, contentDescription = "Move up")
                    }
                    IconButton(onClick = onMoveDown, enabled = index < total - 1) {
                        Icon(Icons.Outlined.ArrowDownward, contentDescription = "Move down")
                    }
                    IconButton(onClick = onRotate) {
                        Icon(Icons.AutoMirrored.Rounded.RotateRight, contentDescription = "Rotate 90 degrees")
                    }
                    IconButton(onClick = onCrop) {
                        Icon(Icons.Outlined.Crop, contentDescription = "Crop or edit")
                    }
                }
                IconButton(onClick = onRemove) {
                    Icon(
                        Icons.Outlined.DeleteOutline,
                        contentDescription = "Remove image",
                        tint = MaterialTheme.colorScheme.error
                    )
                }
            }
        }
    }
}

@Composable
private fun LayoutMiniDiagram(layout: PdfPageLayout, selected: Boolean) {
    val sheetBorder = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline
    val cellFill = if (selected) MaterialTheme.colorScheme.primary.copy(alpha = 0.25f) else MaterialTheme.colorScheme.surfaceVariant
    val isLandscape = layout == PdfPageLayout.TWO_SIDE_BY_SIDE
    Surface(
        shape = RoundedCornerShape(4.dp),
        color = Color.White,
        border = BorderStroke(1.2.dp, sheetBorder),
        modifier = Modifier
            .width(if (isLandscape) 42.dp else 30.dp)
            .aspectRatio(if (isLandscape) 1.41f else 0.71f)
    ) {
        when (layout) {
            PdfPageLayout.ONE_PER_PAGE -> Box(
                modifier = Modifier.fillMaxSize().padding(4.dp).background(cellFill, RoundedCornerShape(2.dp))
            )
            PdfPageLayout.TWO_SIDE_BY_SIDE -> Row(
                modifier = Modifier.fillMaxSize().padding(4.dp),
                horizontalArrangement = Arrangement.spacedBy(3.dp)
            ) {
                Box(modifier = Modifier.weight(1f).fillMaxSize().background(cellFill, RoundedCornerShape(2.dp)))
                Box(modifier = Modifier.weight(1f).fillMaxSize().background(cellFill, RoundedCornerShape(2.dp)))
            }
            PdfPageLayout.TWO_VERTICAL -> Column(
                modifier = Modifier.fillMaxSize().padding(4.dp),
                verticalArrangement = Arrangement.spacedBy(3.dp)
            ) {
                Box(modifier = Modifier.weight(1f).fillMaxWidth().background(cellFill, RoundedCornerShape(2.dp)))
                Box(modifier = Modifier.weight(1f).fillMaxWidth().background(cellFill, RoundedCornerShape(2.dp)))
            }
            PdfPageLayout.GRID_FOUR -> Column(
                modifier = Modifier.fillMaxSize().padding(4.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Row(modifier = Modifier.weight(1f).fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                    Box(modifier = Modifier.weight(1f).fillMaxSize().background(cellFill, RoundedCornerShape(1.dp)))
                    Box(modifier = Modifier.weight(1f).fillMaxSize().background(cellFill, RoundedCornerShape(1.dp)))
                }
                Row(modifier = Modifier.weight(1f).fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                    Box(modifier = Modifier.weight(1f).fillMaxSize().background(cellFill, RoundedCornerShape(1.dp)))
                    Box(modifier = Modifier.weight(1f).fillMaxSize().background(cellFill, RoundedCornerShape(1.dp)))
                }
            }
        }
    }
}
