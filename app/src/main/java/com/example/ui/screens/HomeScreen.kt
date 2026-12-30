package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.expandVertically
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.Image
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
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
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
import com.example.ui.theme.BrandButtonEnd
import com.example.ui.theme.BrandButtonMid
import com.example.ui.theme.BrandButtonStart
import com.example.ui.theme.GlassCard
import com.example.ui.theme.LocalLiquidGlass
import com.example.ui.theme.glassPressScale
import com.example.ui.theme.liquidGlass
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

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
        if (q.isEmpty()) recentDocuments.take(10)
        else recentDocuments.filter {
            it.title.lowercase().contains(q) || it.ocrText.lowercase().contains(q)
        }.take(15)
    }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 120.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // Classic minimalist top header
        item {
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
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .size(34.dp)
                            .clip(RoundedCornerShape(8.dp))
                    )
                    Column {
                        Text(
                            text = "Docify",
                            style = MaterialTheme.typography.headlineMedium,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onBackground
                        )
                        Text(
                            text = buildString {
                                if (!userDisplayName.isNullOrBlank()) append("Hi, $userDisplayName · ")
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

        // Sleek borderless search bar (Oken Scanner style)
        item {
            ClassicSearchBar(
                query = searchQuery,
                placeholder = "Search documents or text",
                onQueryChange = onSearchChange,
                modifier = Modifier.testTag("home_search_input")
            )
        }

        // Draft Recovery Strip (animated entrance/exit)
        item {
            AnimatedVisibility(
                visible = draft != null,
                enter = fadeIn() + expandVertically(),
                exit = fadeOut() + shrinkVertically()
            ) {
                GlassCard(
                    shape = RoundedCornerShape(18.dp),
                    strong = true,
                    elevation = 6.dp,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.42f))
                            .padding(start = 16.dp, end = 8.dp, top = 8.dp, bottom = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Unsaved scan",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onPrimaryContainer
                            )
                            Text(
                                text = "Continue editing your last capture",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.78f)
                            )
                        }
                        TextButton(onClick = onDiscardDraft, modifier = Modifier.testTag("discard_draft_button")) {
                            Text("Discard")
                        }
                        TextButton(onClick = onResumeDraft, modifier = Modifier.testTag("resume_draft_button")) {
                            Text("Resume", fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }

        // Liquid Glass 4-icon Quick Tools Card + Quick Scan / Import PDF strip
        item {
            GlassCard(
                shape = RoundedCornerShape(22.dp),
                elevation = 8.dp,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 8.dp, vertical = 14.dp),
                        horizontalArrangement = Arrangement.SpaceEvenly
                    ) {
                        ClassicToolIcon(
                            label = "Smart Scan",
                            icon = Icons.Outlined.DocumentScanner,
                            highlighted = true,
                            testTag = "hero_scan_button",
                            onClick = onScanDocument,
                            modifier = Modifier.weight(1f)
                        )
                        ClassicToolIcon(
                            label = "ID Card",
                            icon = Icons.Outlined.Badge,
                            highlighted = false,
                            testTag = "id_card_tile",
                            onClick = onIdCardScan,
                            modifier = Modifier.weight(1f)
                        )
                        ClassicToolIcon(
                            label = "Book Scan",
                            icon = Icons.Outlined.AutoStories,
                            highlighted = false,
                            testTag = "book_scan_tile",
                            onClick = onBookScan,
                            modifier = Modifier.weight(1f)
                        )
                        ClassicToolIcon(
                            label = "Gallery",
                            icon = Icons.Outlined.PhotoLibrary,
                            highlighted = false,
                            testTag = "import_gallery_tile",
                            onClick = onImportGallery,
                            modifier = Modifier.weight(1f)
                        )
                    }
                    HorizontalDivider(
                        thickness = 0.75.dp,
                        color = MaterialTheme.colorScheme.outlineVariant
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .clickable(onClick = onQuickScan)
                                .padding(horizontal = 14.dp)
                                .testTag("quick_scan_tile"),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.Center
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.FlashOn,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = "Quick Scan",
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                        Box(
                            modifier = Modifier
                                .width(0.75.dp)
                                .height(22.dp)
                                .background(MaterialTheme.colorScheme.outlineVariant)
                        )
                        Row(
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .clickable(onClick = onImportPdf)
                                .padding(horizontal = 14.dp)
                                .testTag("import_pdf_tile"),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.Center
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.PictureAsPdf,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = "Import PDF",
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }
                }
            }
        }

        // All-in-One Studio Tools row
        item {
            GlassCard(
                shape = RoundedCornerShape(20.dp),
                elevation = 6.dp,
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 8.dp, vertical = 12.dp),
                    horizontalArrangement = Arrangement.SpaceEvenly
                ) {
                    ClassicToolIcon(
                        label = "Image",
                        icon = Icons.Outlined.Tune,
                        highlighted = false,
                        testTag = "home_image_tools",
                        onClick = onOpenImageTools,
                        modifier = Modifier.weight(1f)
                    )
                    ClassicToolIcon(
                        label = "Audio",
                        icon = Icons.Outlined.GraphicEq,
                        highlighted = false,
                        testTag = "home_audio_tools",
                        onClick = onOpenAudioEditor,
                        modifier = Modifier.weight(1f)
                    )
                    ClassicToolIcon(
                        label = "Convert",
                        icon = Icons.Outlined.SwapHoriz,
                        highlighted = false,
                        testTag = "home_converter_tools",
                        onClick = onOpenConverter,
                        modifier = Modifier.weight(1f)
                    )
                    ClassicToolIcon(
                        label = "Compress",
                        icon = Icons.Outlined.Compress,
                        highlighted = false,
                        testTag = "home_compressor_tools",
                        onClick = onOpenCompressor,
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }

        // Section header
        item {
            Row(
                modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = if (searchQuery.isBlank()) "Recent" else "Results",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onBackground
                    )
                    if (recentDocuments.isNotEmpty()) {
                        Text(
                            text = "${displayed.size}",
                            style = MaterialTheme.typography.labelSmall,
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
                        Text("All Files", style = MaterialTheme.typography.labelLarge)
                    }
                }
            }
        }

        // Recent Documents or Calm Minimal Empty State
        if (displayed.isEmpty()) {
            item {
                GlassCard(
                    shape = RoundedCornerShape(22.dp),
                    elevation = 6.dp,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(horizontal = 24.dp, vertical = 34.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Image(
                            painter = painterResource(id = R.drawable.img_empty_scans),
                            contentDescription = "No scans yet",
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .size(88.dp)
                                .clip(RoundedCornerShape(14.dp))
                        )
                        Text(
                            text = if (searchQuery.isBlank()) "No scans yet" else "No matching documents",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(
                            text = "Tap the scan button below to capture a document, receipt, or ID card offline.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center
                        )
                        if (searchQuery.isBlank()) {
                            Spacer(modifier = Modifier.height(4.dp))
                            Button(
                                onClick = onScanDocument,
                                shape = RoundedCornerShape(10.dp),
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
            items(displayed.chunked(2)) { pair ->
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
            item {
                GlassCard(
                    shape = RoundedCornerShape(20.dp),
                    elevation = 6.dp,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column {
                        displayed.forEachIndexed { idx, doc ->
                            DocumentListRow(
                                doc = doc,
                                onClick = { onOpenDocument(doc.id) },
                                onToggleFavorite = { onToggleFavorite(doc) },
                                flatInsideCard = true
                            )
                            if (idx < displayed.lastIndex) {
                                HorizontalDivider(
                                    modifier = Modifier.padding(start = 74.dp),
                                    thickness = 0.75.dp,
                                    color = MaterialTheme.colorScheme.outlineVariant
                                )
                            }
                        }
                    }
                }
            }
        }

        // Restrained status footer
        item {
            Row(
                modifier = Modifier.fillMaxWidth().padding(top = 6.dp),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = Icons.Outlined.Lock,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f),
                    modifier = Modifier.size(13.dp)
                )
                Spacer(modifier = Modifier.width(6.dp))
                val note = lastBackupAt?.let {
                    "Last backup ${SimpleDateFormat("MMM d, HH:mm", Locale.getDefault()).format(Date(it))}"
                } ?: "100% Free · On-device storage · No ads"
                Text(
                    text = note,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.8f)
                )
            }
        }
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
            .heightIn(min = 50.dp)
            .liquidGlass(
                shape = RoundedCornerShape(16.dp),
                strong = false,
                elevation = 4.dp
            ),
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
private fun ClassicToolIcon(
    label: String,
    icon: ImageVector,
    highlighted: Boolean,
    testTag: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val interactionSource = remember { MutableInteractionSource() }
    val glass = LocalLiquidGlass.current
    val primary = MaterialTheme.colorScheme.primary
    val secondary = MaterialTheme.colorScheme.secondary

    Column(
        modifier = modifier
            .glassPressScale(interactionSource, pressedScale = 0.92f)
            .clip(RoundedCornerShape(14.dp))
            .clickable(
                interactionSource = interactionSource,
                indication = ripple(color = primary.copy(alpha = 0.2f)),
                onClick = onClick
            )
            .padding(vertical = 4.dp, horizontal = 2.dp)
            .testTag(testTag),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Box(
            modifier = Modifier
                .size(50.dp)
                .then(
                    if (highlighted) Modifier.shadow(
                        elevation = 8.dp,
                        shape = CircleShape,
                        ambientColor = primary.copy(alpha = 0.45f),
                        spotColor = primary.copy(alpha = 0.45f)
                    ) else Modifier
                )
                .clip(CircleShape)
                .background(
                    if (highlighted) Brush.linearGradient(listOf(BrandButtonStart, BrandButtonMid, BrandButtonEnd))
                    else Brush.verticalGradient(
                        listOf(
                            MaterialTheme.colorScheme.primaryContainer.copy(alpha = if (glass.isDark) 0.72f else 0.92f),
                            MaterialTheme.colorScheme.primaryContainer.copy(alpha = if (glass.isDark) 0.42f else 0.6f)
                        )
                    )
                )
                .border(
                    width = 1.dp,
                    brush = Brush.verticalGradient(
                        if (highlighted) listOf(Color.White.copy(alpha = 0.7f), Color.White.copy(alpha = 0.14f))
                        else listOf(glass.rimHighlight, glass.rimShadow.copy(alpha = 0.25f))
                    ),
                    shape = CircleShape
                ),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = if (highlighted) Color.White else primary,
                modifier = Modifier.size(22.dp)
            )
        }
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            fontWeight = if (highlighted) FontWeight.SemiBold else FontWeight.Medium,
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center
        )
    }
}

@Composable
fun DocumentGridCard(
    doc: ScanDocument,
    onClick: () -> Unit,
    onToggleFavorite: () -> Unit,
    modifier: Modifier = Modifier
) {
    GlassCard(
        onClick = onClick,
        shape = RoundedCornerShape(18.dp),
        elevation = 6.dp,
        modifier = modifier.testTag("doc_card_${doc.id}")
    ) {
        Column {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(0.82f)
                    .background(MaterialTheme.colorScheme.surfaceVariant)
            ) {
                val cover = doc.coverPath
                if (cover != null && File(cover).exists()) {
                    AsyncImage(
                        model = File(cover),
                        contentDescription = doc.title,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                } else {
                    Icon(
                        imageVector = Icons.Outlined.Description,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(34.dp).align(Alignment.Center)
                    )
                }

                // Subtle bottom-left page counter
                Surface(
                    shape = RoundedCornerShape(6.dp),
                    color = Color.Black.copy(alpha = 0.62f),
                    modifier = Modifier.align(Alignment.BottomStart).padding(7.dp)
                ) {
                    Text(
                        text = "${doc.pageCount}",
                        style = MaterialTheme.typography.labelSmall,
                        color = Color.White,
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                    )
                }

                // Favorite button (48dp touch target)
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
                            .background(Color.Black.copy(alpha = 0.36f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = if (doc.isFavorite) Icons.Outlined.Favorite else Icons.Outlined.FavoriteBorder,
                            contentDescription = "Favorite",
                            tint = if (doc.isFavorite) Color(0xFFFF6B6B) else Color.White,
                            modifier = Modifier.size(15.dp)
                        )
                    }
                }
            }

            Column(
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 9.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Text(
                    text = doc.title,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Medium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                val dateStr = remember(doc.updatedAt) {
                    SimpleDateFormat("MMM d", Locale.getDefault()).format(Date(doc.updatedAt))
                }
                Text(
                    text = "$dateStr · ${formatByteSize(doc.totalByteSize)}",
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
                    .clip(RoundedCornerShape(6.dp))
                    .background(MaterialTheme.colorScheme.surfaceVariant),
                contentAlignment = Alignment.Center
            ) {
                val cover = doc.coverPath
                if (cover != null && File(cover).exists()) {
                    AsyncImage(
                        model = File(cover),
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
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(13.dp)
                        )
                    }
                }
                val dateStr = remember(doc.updatedAt) {
                    SimpleDateFormat("MMM d, yyyy", Locale.getDefault()).format(Date(doc.updatedAt))
                }
                Text(
                    text = "${doc.pageCount} page${if (doc.pageCount == 1) "" else "s"} · $dateStr · ${formatByteSize(doc.totalByteSize)}",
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
            shape = RoundedCornerShape(18.dp),
            elevation = 5.dp,
            modifier = modifier.fillMaxWidth().testTag("doc_row_${doc.id}")
        ) {
            content()
        }
    }
}
