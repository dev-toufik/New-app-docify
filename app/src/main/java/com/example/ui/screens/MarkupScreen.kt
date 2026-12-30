package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Redo
import androidx.compose.material.icons.automirrored.rounded.Undo
import androidx.compose.material.icons.outlined.LayersClear
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.imaging.DocumentProcessor
import com.example.imaging.MarkupItem
import com.example.imaging.MarkupRenderer
import com.example.imaging.MarkupTool
import com.example.model.ScanPage
import com.example.ui.theme.GlassButton
import com.example.ui.theme.GlassButtonStyle
import com.example.ui.theme.GlassCard
import com.example.ui.theme.GlassDialog
import com.example.ui.theme.GlassTopBar
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Real-time Canvas annotation & markup editor supporting pen, highlighter, underline,
 * strike-through, arrow, rectangle, circle, text notes, and date stamps.
 */
@Composable
fun MarkupScreen(
    page: ScanPage,
    onSaveMarkup: (page: ScanPage, items: List<MarkupItem>) -> Unit,
    onBack: () -> Unit
) {
    BackHandler(onBack = onBack)

    val items = remember { mutableStateListOf<MarkupItem>() }
    val redoItems = remember { mutableStateListOf<MarkupItem>() }
    var activeTool by remember { mutableStateOf(MarkupTool.PEN) }
    var colorInt by remember { mutableIntStateOf(android.graphics.Color.parseColor("#E11D48")) }
    var strokeRatio by remember { mutableFloatStateOf(0.01f) }
    var currentPoints by remember { mutableStateOf<List<Pair<Float, Float>>>(emptyList()) }

    var pendingTextAnchor by remember { mutableStateOf<Pair<Float, Float>?>(null) }
    var textDraft by remember { mutableStateOf("") }

    val pageAspect = remember(page.processedImagePath) {
        val opts = android.graphics.BitmapFactory.Options().apply { inJustDecodeBounds = true }
        android.graphics.BitmapFactory.decodeFile(page.processedImagePath, opts)
        if (opts.outWidth > 0 && opts.outHeight > 0) opts.outWidth.toFloat() / opts.outHeight.toFloat() else 0.72f
    }

    val palette = listOf(
        android.graphics.Color.parseColor("#E11D48"), // Crimson
        android.graphics.Color.parseColor("#F59E0B"), // Amber highlight
        android.graphics.Color.parseColor("#0F766E"), // Teal
        android.graphics.Color.parseColor("#1D4ED8"), // Blue
        android.graphics.Color.parseColor("#0F172A")  // Ink Black
    )

    Column(modifier = Modifier.fillMaxSize()) {
        GlassTopBar(
            title = "Markup & Annotate",
            subtitle = "Page ${page.orderIndex + 1} • ${items.size} mark(s)",
            onBack = onBack,
            actions = {
                IconButton(
                    enabled = items.isNotEmpty(),
                    onClick = {
                        val last = items.removeLastOrNull() ?: return@IconButton
                        redoItems.add(last)
                    }
                ) { Icon(Icons.AutoMirrored.Rounded.Undo, contentDescription = "Undo markup") }
                IconButton(
                    enabled = redoItems.isNotEmpty(),
                    onClick = {
                        val last = redoItems.removeLastOrNull() ?: return@IconButton
                        items.add(last)
                    }
                ) { Icon(Icons.AutoMirrored.Rounded.Redo, contentDescription = "Redo markup") }
                IconButton(
                    enabled = items.isNotEmpty(),
                    onClick = { items.clear(); redoItems.clear() }
                ) { Icon(Icons.Outlined.LayersClear, contentDescription = "Clear annotations") }
            }
        )

        // Interactive Page Canvas matching exact aspect ratio so saved coordinates align 1:1
        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 6.dp),
            contentAlignment = Alignment.Center
        ) {
            Box(
                modifier = Modifier
                    .aspectRatio(pageAspect)
                    .clip(RoundedCornerShape(14.dp))
                    .background(Color.White)
                    .border(1.dp, Color.White.copy(alpha = 0.6f), RoundedCornerShape(14.dp))
            ) {
                AsyncImage(
                    model = page.processedImagePath,
                    contentDescription = "Page to annotate",
                    modifier = Modifier.fillMaxSize(),
                    contentScale = ContentScale.FillBounds
                )
                Canvas(
                    modifier = Modifier
                        .fillMaxSize()
                        .pointerInput(activeTool, colorInt, strokeRatio) {
                            detectTapGestures { offset ->
                                val nx = (offset.x / size.width).coerceIn(0f, 1f)
                                val ny = (offset.y / size.height).coerceIn(0f, 1f)
                                when (activeTool) {
                                    MarkupTool.TEXT -> {
                                        textDraft = ""
                                        pendingTextAnchor = nx to ny
                                    }
                                    MarkupTool.DATE -> {
                                        val stamp = SimpleDateFormat("dd MMM yyyy", Locale.getDefault()).format(Date())
                                        items.add(MarkupItem(MarkupTool.DATE, colorInt, strokeRatio, listOf(nx to ny), text = stamp))
                                        redoItems.clear()
                                    }
                                    else -> Unit
                                }
                            }
                        }
                        .pointerInput(activeTool, colorInt, strokeRatio) {
                            if (activeTool == MarkupTool.TEXT || activeTool == MarkupTool.DATE) return@pointerInput
                            detectDragGestures(
                                onDragStart = { offset ->
                                    val p = (offset.x / size.width).coerceIn(0f, 1f) to (offset.y / size.height).coerceIn(0f, 1f)
                                    currentPoints = listOf(p)
                                },
                                onDrag = { change, _ ->
                                    change.consume()
                                    val p = (change.position.x / size.width).coerceIn(0f, 1f) to (change.position.y / size.height).coerceIn(0f, 1f)
                                    currentPoints = if (activeTool == MarkupTool.PEN || activeTool == MarkupTool.HIGHLIGHT) {
                                        currentPoints + p
                                    } else {
                                        listOf(currentPoints.firstOrNull() ?: p, p)
                                    }
                                },
                                onDragEnd = {
                                    if (currentPoints.isNotEmpty()) {
                                        items.add(MarkupItem(activeTool, colorInt, strokeRatio, currentPoints))
                                        redoItems.clear()
                                    }
                                    currentPoints = emptyList()
                                },
                                onDragCancel = { currentPoints = emptyList() }
                            )
                        }
                ) {
                    val previewList = if (currentPoints.isNotEmpty()) {
                        items + MarkupItem(activeTool, colorInt, strokeRatio, currentPoints)
                    } else items
                    drawIntoCanvas { canvas ->
                        MarkupRenderer.drawItemsOnCanvas(canvas.nativeCanvas, size.width, size.height, previewList)
                    }
                }
            }
        }

        // Tool strip & properties
        GlassCard(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 6.dp),
            strong = true
        ) {
            Column(
                modifier = Modifier.padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    MarkupTool.entries.forEach { tool ->
                        FilterChip(
                            selected = activeTool == tool,
                            onClick = { activeTool = tool },
                            label = { Text(tool.label) }
                        )
                    }
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                        palette.forEach { c ->
                            val sel = colorInt == c
                            Box(
                                modifier = Modifier
                                    .size(48.dp)
                                    .clip(CircleShape)
                                    .clickable { colorInt = c },
                                contentAlignment = Alignment.Center
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(if (sel) 28.dp else 22.dp)
                                        .clip(CircleShape)
                                        .background(Color(c))
                                        .border(if (sel) 2.5.dp else 1.dp, Color.White, CircleShape)
                                )
                            }
                        }
                    }
                    Slider(
                        value = strokeRatio,
                        onValueChange = { strokeRatio = it },
                        valueRange = 0.004f..0.028f,
                        modifier = Modifier.width(120.dp)
                    )
                }
                GlassButton(
                    text = if (activeTool == MarkupTool.TEXT || activeTool == MarkupTool.DATE) "Tap page to place • Save Markup" else "Save Markup to Page",
                    icon = Icons.Rounded.Check,
                    enabled = items.isNotEmpty(),
                    modifier = Modifier.fillMaxWidth(),
                    onClick = { onSaveMarkup(page, items.toList()) }
                )
            }
        }
        Spacer(modifier = Modifier.height(4.dp))
    }

    pendingTextAnchor?.let { anchor ->
        GlassDialog(
            onDismissRequest = { pendingTextAnchor = null },
            title = "Add Note Stamp",
            content = {
                OutlinedTextField(
                    value = textDraft,
                    onValueChange = { textDraft = it },
                    label = { Text("Text annotation") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp)
                )
            },
            actions = {
                GlassButton(text = "Cancel", style = GlassButtonStyle.SECONDARY, onClick = { pendingTextAnchor = null })
                GlassButton(
                    text = "Place",
                    enabled = textDraft.isNotBlank(),
                    onClick = {
                        items.add(MarkupItem(MarkupTool.TEXT, colorInt, strokeRatio, listOf(anchor), text = textDraft.trim()))
                        redoItems.clear()
                        pendingTextAnchor = null
                    }
                )
            }
        )
    }
}
