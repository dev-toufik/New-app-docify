package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AutoStories
import androidx.compose.material.icons.outlined.Badge
import androidx.compose.material.icons.outlined.CloudDone
import androidx.compose.material.icons.outlined.CloudOff
import androidx.compose.material.icons.outlined.Compress
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.DocumentScanner
import androidx.compose.material.icons.outlined.Favorite
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material.icons.outlined.FlashOn
import androidx.compose.material.icons.outlined.GraphicEq
import androidx.compose.material.icons.outlined.GridView
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.PhotoLibrary
import androidx.compose.material.icons.outlined.PictureAsPdf
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.SwapHoriz
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material.icons.outlined.ViewList
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.R
import com.example.model.DraftState
import com.example.model.ScanDocument
import com.example.model.formatByteSize
import com.example.ui.components.formatDateTime
import com.example.ui.components.formatFullDate
import com.example.ui.components.formatShortDate
import com.example.ui.components.rememberImageRequest
import com.example.ui.theme.AnimatedScanButton
import com.example.ui.theme.BrandButtonMid
import com.example.ui.theme.GlassCard
import com.example.ui.theme.liquidGlass

@Composable
fun HomeScreen(
    recentDocuments: List<ScanDocument>,
    searchQuery: String,
    isGridView: Boolean,
    draft: DraftState?,
    isSignedIn: Boolean,
    lastBackupAt: Long?,
    onSearchChange: (String) -> Unit,
    onToggleGridView: () -> Unit,
    onScanDocument: () -> Unit,
    onQuickScan: () -> Unit,
    onIdCardScan: () -> Unit,
    onBookScan: () -> Unit,
    onImportGallery: () -> Unit,
    onImportPdf: () -> Unit,
    onOpenImageTools: () -> Unit = {},
    onOpenAudioEditor: () -> Unit = {},
    onOpenConverter: () -> Unit = {},
    onOpenCompressor: () -> Unit = {},
    onOpenSignatureStudio: () -> Unit = {},
    userDisplayName: String? = null,
    totalStorageBytes: Long = 0L,
    onOpenDocument: (Long) -> Unit,
    onToggleFavorite: (ScanDocument) -> Unit,
    onOpenSettings: () -> Unit,
    onOpenBackup: () -> Unit,
    onSeeAllLibrary: () -> Unit,
    onResumeDraft: () -> Unit,
    onDiscardDraft: () -> Unit,
    modifier: Modifier = Modifier
) {
    val displayed = remember(recentDocuments, searchQuery) {
        val q = searchQuery.trim().lowercase()
        if (q.isEmpty()) recentDocuments.take(12)
        else recentDocuments.filter {
            it.title.lowercase().contains(q) || it.ocrText.lowercase().contains(q)
        }.take(20)
    }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 104.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // Header: Brand on left, Cloud status & Settings in top-right
        item(key = "header") {
            Row(
                modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Image(
                        painter = painterResource(id = R.drawable.ic_docify_logo),
                        contentDescription = "Docify logo",
                        contentScale = ContentScale.Fit,
                        modifier = Modifier.size(38.dp)
                    )
                    Column {
                        Text(
                            text = "Docify",
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onBackground
                        )
                        Text(
                            text = buildString {
                                if (!userDisplayName.isNullOrBlank()) append("$userDisplayName · ")
                                append("${recentDocuments.size} docs · ${formatByteSize(totalStorageBytes)}")
                            },
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(
                        onClick = onOpenBackup,
                        modifier = Modifier.testTag("home_backup_chip")
                    ) {
                        Icon(
                            imageVector = if (isSignedIn) Icons.Outlined.CloudDone else Icons.Outlined.CloudOff,
                            contentDescription = if (isSignedIn) "Cloud backup active" else "Local storage only",
                            tint = if (isSignedIn) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(22.dp)
                        )
                    }
                    IconButton(
                        onClick = onOpenSettings,
                        modifier = Modifier.testTag("home_settings_button")
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Settings,
                            contentDescription = "Settings",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(22.dp)
                        )
                    }
                }
            }
        }

        // Draft Recovery Strip
        if (draft != null) {
            item(key = "draft") {
                AnimatedVisibility(
                    visible = true,
                    enter = fadeIn(),
                    exit = fadeOut()
                ) {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.primaryContainer,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.25f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(start = 14.dp, end = 6.dp, top = 8.dp, bottom = 8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Unsaved scan",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer
                                )
                                Text(
                                    text = "Continue your last capture",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.8f)
                                )
                            }
                            TextButton(onClick = onDiscardDraft, modifier = Modifier.testTag("discard_draft_button")) {
                                Text("Discard")
                            }
                            TextButton(onClick = onResumeDraft, modifier = Modifier.testTag("resume_draft_button")) {
                                Text("Resume", fontWeight = FontWeight.SemiBold)
                            }
                        }
                    }
                }
            }
        }

        // Prominent Central Primary Action: Scan Document
        item(key = "primary_scan_cta") {
            AnimatedScanButton(
                title = "Scan Document",
                subtitle = "Auto-detect edges, crop & save as PDF",
                onClick = onScanDocument,
                modifier = Modifier.testTag("hero_scan_button")
            )
        }

        // Secondary Primary Actions right below: ID Card Front & Back + Import Image
        item(key = "secondary_actions") {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                SecondaryActionCard(
                    title = "ID Card",
                    subtitle = "Front & Back",
                    icon = Icons.Outlined.Badge,
                    onClick = onIdCardScan,
                    testTag = "id_card_tile",
                    modifier = Modifier.weight(1f)
                )
                SecondaryActionCard(
                    title = "Import Image",
                    subtitle = "From Gallery",
                    icon = Icons.Outlined.PhotoLibrary,
                    onClick = onImportGallery,
                    testTag = "import_gallery_tile",
                    modifier = Modifier.weight(1f)
                )
            }
        }

        // Compact Scanning & Utility Shortcuts (preserves all features cleanly)
        item(key = "quick_tools") {
            GlassCard(
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 4.dp, vertical = 10.dp),
                        horizontalArrangement = Arrangement.SpaceEvenly
                    ) {
                        CompactToolItem(
                            label = "Quick Scan",
                            icon = Icons.Outlined.FlashOn,
                            testTag = "quick_scan_tile",
                            onClick = onQuickScan,
                            modifier = Modifier.weight(1f)
                        )
                        CompactToolItem(
                            label = "Book Scan",
                            icon = Icons.Outlined.AutoStories,
                            testTag = "book_scan_tile",
                            onClick = onBookScan,
                            modifier = Modifier.weight(1f)
                        )
                        CompactToolItem(
                            label = "Import PDF",
                            icon = Icons.Outlined.PictureAsPdf,
                            testTag = "import_pdf_tile",
                            onClick = onImportPdf,
                            modifier = Modifier.weight(1f)
                        )
                        CompactToolItem(
                            label = "Image",
                            icon = Icons.Outlined.Tune,
                            testTag = "home_image_tools",
                            onClick = onOpenImageTools,
                            modifier = Modifier.weight(1f)
                        )
                    }
                    HorizontalDivider(thickness = 0.75.dp, color = MaterialTheme.colorScheme.outline)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 4.dp, vertical = 10.dp),
                        horizontalArrangement = Arrangement.SpaceEvenly
                    ) {
                        CompactToolItem(
                            label = "Convert",
                            icon = Icons.Outlined.SwapHoriz,
                            testTag = "home_converter_tools",
                            onClick = onOpenConverter,
                            modifier = Modifier.weight(1f)
                        )
                        CompactToolItem(
                            label = "Compress",
                            icon = Icons.Outlined.Compress,
                            testTag = "home_compressor_tools",
                            onClick = onOpenCompressor,
                            modifier = Modifier.weight(1f)
                        )
                        CompactToolItem(
                            label = "Audio",
                            icon = Icons.Outlined.GraphicEq,
                            testTag = "home_audio_tools",
                            onClick = onOpenAudioEditor,
                            modifier = Modifier.weight(1f)
                        )
                        CompactToolItem(
                            label = "All Files",
                            icon = Icons.Outlined.Description,
                            testTag = "home_all_files_tile",
                            onClick = onSeeAllLibrary,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }
        }

        // Search bar right above Recent Documents
        item(key = "search") {
            ClassicSearchBar(
                query = searchQuery,
                placeholder = "Search documents or OCR text",
                onQueryChange = onSearchChange,
                modifier = Modifier.testTag("home_search_input")
            )
        }

        // Recent Documents section header
        item(key = "recent_header") {
            Row(
                modifier = Modifier.fillMaxWidth().padding(top = 2.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = if (searchQuery.isBlank()) "Recent Documents" else "Search Results",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onBackground
                    )
                    if (recentDocuments.isNotEmpty()) {
                        Text(
                            text = "(${displayed.size})",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(
                        onClick = onToggleGridView,
                        modifier = Modifier.testTag("home_toggle_view")
                    ) {
                        Icon(
                            imageVector = if (isGridView) Icons.Outlined.ViewList else Icons.Outlined.GridView,
                            contentDescription = "Toggle grid or list view",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                    TextButton(onClick = onSeeAllLibrary) {
                        Text("See All", style = MaterialTheme.typography.labelLarge)
                    }
                }
            }
        }

        // Properly virtualized Recent Documents
        if (displayed.isEmpty()) {
            item(key = "empty") {
                GlassCard(
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 24.dp, vertical = 32.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Image(
                            painter = painterResource(id = R.drawable.img_empty_scans),
                            contentDescription = "No scans yet",
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .size(80.dp)
                                .clip(RoundedCornerShape(12.dp))
                        )
                        Text(
                            text = if (searchQuery.isBlank()) "No scans yet" else "No matching documents",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = "Tap Scan Document above to capture a page, receipt, or ID card offline.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center
                        )
                        if (searchQuery.isBlank()) {
                            Spacer(modifier = Modifier.height(4.dp))
                            Button(
                                onClick = onScanDocument,
                                shape = RoundedCornerShape(12.dp),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = if (com.example.ui.theme.LocalLiquidGlass.current.isDark) {
                                        MaterialTheme.colorScheme.primary
                                    } else {
                                        BrandButtonMid
                                    },
                                    contentColor = MaterialTheme.colorScheme.onPrimary
                                ),
                                modifier = Modifier.heightIn(min = 48.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.DocumentScanner,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text("Scan First Document")
                            }
                        }
                    }
                }
            }
        } else if (isGridView) {
            val rows = displayed.chunked(2)
            items(
                items = rows,
                key = { pair -> "grid_${pair.joinToString("_") { it.id.toString() }}" }
            ) { pair ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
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
                items = displayed,
                key = { _, doc -> "doc_${doc.id}" }
            ) { _, doc ->
                DocumentListRow(
                    doc = doc,
                    onClick = { onOpenDocument(doc.id) },
                    onToggleFavorite = { onToggleFavorite(doc) }
                )
            }
        }

        // Minimal privacy status footer
        item(key = "footer") {
            Row(
                modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = Icons.Outlined.Lock,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(13.dp)
                )
                Spacer(modifier = Modifier.width(6.dp))
                val note = remember(lastBackupAt) {
                    lastBackupAt?.let { "Last backup ${formatDateTime(it)}" }
                        ?: "100% Free · On-device storage · No ads"
                }
                Text(
                    text = note,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
private fun SecondaryActionCard(
    title: String,
    subtitle: String,
    icon: ImageVector,
    onClick: () -> Unit,
    testTag: String,
    modifier: Modifier = Modifier
) {
    GlassCard(
        onClick = onClick,
        shape = RoundedCornerShape(14.dp),
        modifier = modifier.heightIn(min = 64.dp).testTag(testTag)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(MaterialTheme.colorScheme.primaryContainer),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(20.dp)
                )
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
private fun CompactToolItem(
    label: String,
    icon: ImageVector,
    testTag: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .heightIn(min = 48.dp)
            .clip(RoundedCornerShape(10.dp))
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = ripple(color = MaterialTheme.colorScheme.primary.copy(alpha = 0.14f)),
                onClick = onClick
            )
            .padding(vertical = 6.dp, horizontal = 2.dp)
            .testTag(testTag),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = label,
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(22.dp)
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.Medium,
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center
        )
    }
}

@Composable
fun ClassicSearchBar(
    query: String,
    placeholder: String,
    onQueryChange: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .liquidGlass(shape = RoundedCornerShape(12.dp)),
        contentAlignment = Alignment.CenterStart
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = Icons.Outlined.Search,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(18.dp)
            )
            Spacer(modifier = Modifier.width(10.dp))
            Box(modifier = Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
                if (query.isEmpty()) {
                    Text(
                        text = placeholder,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                BasicTextField(
                    value = query,
                    onValueChange = onQueryChange,
                    singleLine = true,
                    textStyle = MaterialTheme.typography.bodyMedium.copy(
                        color = MaterialTheme.colorScheme.onSurface
                    ),
                    cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                    modifier = Modifier.fillMaxWidth()
                )
            }
            if (query.isNotEmpty()) {
                IconButton(onClick = { onQueryChange("") }) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = "Clear search",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
        }
    }
}

@Composable
fun DocumentGridCard(
    doc: ScanDocument,
    onClick: () -> Unit,
    onToggleFavorite: () -> Unit,
    modifier: Modifier = Modifier
) {
    val thumbReq = rememberImageRequest(doc.coverPath, 160.dp, 200.dp, cacheKeySuffix = doc.updatedAt.toString())
    val metaLine = remember(doc.id, doc.updatedAt, doc.pageCount) {
        "${formatShortDate(doc.updatedAt)} · ${formatByteSize(doc.totalByteSize)}"
    }

    GlassCard(
        onClick = onClick,
        shape = RoundedCornerShape(14.dp),
        modifier = modifier.testTag("doc_card_${doc.id}")
    ) {
        Column {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(0.82f)
                    .background(MaterialTheme.colorScheme.surfaceVariant)
            ) {
                if (thumbReq != null) {
                    AsyncImage(
                        model = thumbReq,
                        contentDescription = doc.title,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                } else {
                    Icon(
                        imageVector = Icons.Outlined.Description,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(32.dp).align(Alignment.Center)
                    )
                }

                Surface(
                    shape = RoundedCornerShape(6.dp),
                    color = Color.Black.copy(alpha = 0.65f),
                    modifier = Modifier.align(Alignment.BottomStart).padding(6.dp)
                ) {
                    Text(
                        text = "${doc.pageCount}",
                        style = MaterialTheme.typography.labelSmall,
                        color = Color.White,
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                    )
                }

                Box(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .size(48.dp)
                        .clickable(onClick = onToggleFavorite),
                    contentAlignment = Alignment.Center
                ) {
                    Box(
                        modifier = Modifier
                            .size(28.dp)
                            .clip(CircleShape)
                            .background(Color.Black.copy(alpha = 0.42f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = if (doc.isFavorite) Icons.Outlined.Favorite else Icons.Outlined.FavoriteBorder,
                            contentDescription = "Favorite",
                            tint = if (doc.isFavorite) Color(0xFFF87171) else Color.White,
                            modifier = Modifier.size(15.dp)
                        )
                    }
                }
            }

            Column(
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Text(
                    text = doc.title,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Medium,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = metaLine,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1
                )
            }
        }
    }
}

@Composable
fun DocumentListRow(
    doc: ScanDocument,
    onClick: () -> Unit,
    onToggleFavorite: () -> Unit,
    flatInsideCard: Boolean = false,
    trailingContent: @Composable (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val thumbReq = rememberImageRequest(doc.coverPath, 52.dp, 68.dp, cacheKeySuffix = doc.updatedAt.toString())
    val metaLine = remember(doc.id, doc.updatedAt, doc.pageCount) {
        "${doc.pageCount} page${if (doc.pageCount == 1) "" else "s"} · ${formatFullDate(doc.updatedAt)} · ${formatByteSize(doc.totalByteSize)}"
    }

    val content: @Composable () -> Unit = {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable(onClick = onClick)
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(50.dp, 64.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(MaterialTheme.colorScheme.surfaceVariant),
                contentAlignment = Alignment.Center
            ) {
                if (thumbReq != null) {
                    AsyncImage(
                        model = thumbReq,
                        contentDescription = doc.title,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                } else {
                    Icon(
                        imageVector = Icons.Outlined.Description,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(22.dp)
                    )
                }
            }
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = doc.title,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Medium,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                    if (doc.isSensitive) {
                        Icon(
                            imageVector = Icons.Outlined.Lock,
                            contentDescription = "Sensitive document",
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(13.dp)
                        )
                    }
                    if (doc.isBackedUp) {
                        Icon(
                            imageVector = Icons.Outlined.CloudDone,
                            contentDescription = "Backed up",
                            tint = MaterialTheme.colorScheme.tertiary,
                            modifier = Modifier.size(13.dp)
                        )
                    }
                }
                Text(
                    text = metaLine,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            IconButton(onClick = onToggleFavorite) {
                Icon(
                    imageVector = if (doc.isFavorite) Icons.Outlined.Favorite else Icons.Outlined.FavoriteBorder,
                    contentDescription = "Toggle favorite",
                    tint = if (doc.isFavorite) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(20.dp)
                )
            }
            trailingContent?.invoke()
        }
    }

    if (flatInsideCard) {
        Box(modifier = modifier.fillMaxWidth().testTag("doc_row_${doc.id}")) {
            content()
        }
    } else {
        GlassCard(
            shape = RoundedCornerShape(14.dp),
            modifier = modifier.fillMaxWidth().testTag("doc_row_${doc.id}")
        ) {
            content()
        }
    }
}
