package com.example.ui.screens

import android.graphics.BitmapFactory
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Redo
import androidx.compose.material.icons.automirrored.rounded.Undo
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Draw
import androidx.compose.material.icons.outlined.LayersClear
import androidx.compose.material.icons.outlined.Save
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.imaging.SavedSignature
import com.example.imaging.SignatureStore
import com.example.imaging.SignatureStroke
import com.example.model.ScanPage
import com.example.ui.theme.GlassButton
import com.example.ui.theme.GlassButtonStyle
import com.example.ui.theme.GlassCard
import com.example.ui.theme.GlassTopBar
import kotlinx.coroutines.launch

/**
 * Reusable Signature Studio:
 * - Draw new transparent-PNG signatures (color, thickness, undo/redo, clear, save)
 * - Manage & reuse saved signatures
 * - When launched with a [targetPage], stamp/drag/resize/rotate any saved signature onto that page!
 */
@Composable
fun SignatureScreen(
    targetPage: ScanPage? = null,
    onApplySignatureToPage: ((page: ScanPage, sigFile: java.io.File, cx: Float, cy: Float, widthRatio: Float, rotationDeg: Float, opacity: Float) -> Unit)? = null,
    onShowMessage: (String) -> Unit,
    onBack: () -> Unit
) {
    BackHandler(onBack = onBack)

    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val store = remember(context) { SignatureStore(context) }

    var savedList by remember { mutableStateOf(store.listSignatures()) }
    var activeTab by remember { mutableIntStateOf(if (targetPage != null && savedList.isNotEmpty()) 1 else 0) }
    var selectedSig by remember { mutableStateOf<SavedSignature?>(savedList.firstOrNull()) }

    // Draw state
    val strokes = remember { mutableStateListOf<SignatureStroke>() }
    val redoStrokes = remember { mutableStateListOf<SignatureStroke>() }
    var currentPoints by remember { mutableStateOf<List<Pair<Float, Float>>>(emptyList()) }
    var inkColorInt by remember { mutableIntStateOf(android.graphics.Color.parseColor("#0F172A")) }
    var strokeRatio by remember { mutableFloatStateOf(0.018f) }
    var sigLabel by remember { mutableStateOf("") }

    // Stamp placement state (normalized relative to preview)
    var centerX by remember { mutableFloatStateOf(0.72f) }
    var centerY by remember { mutableFloatStateOf(0.80f) }
    var widthRatio by remember { mutableFloatStateOf(0.32f) }
    var rotationDeg by remember { mutableFloatStateOf(0f) }
    var opacity by remember { mutableFloatStateOf(0.95f) }

    val colorOptions = listOf(
        android.graphics.Color.parseColor("#0F172A") to "Black",
        android.graphics.Color.parseColor("#1D4ED8") to "Blue",
        android.graphics.Color.parseColor("#0F766E") to "Teal",
        android.graphics.Color.parseColor("#B91C1C") to "Red"
    )

    LaunchedEffect(savedList) {
        if (selectedSig == null || savedList.none { it.id == selectedSig?.id }) {
            selectedSig = savedList.firstOrNull()
        }
    }

    Column(modifier = Modifier.fillMaxSize()) {
        GlassTopBar(
            title = if (targetPage != null) "Sign Page" else "Signature Studio",
            subtitle = if (targetPage != null) "Draw or stamp a transparent signature" else "${savedList.size} saved signature(s)",
            onBack = onBack,
            actions = {
                if (activeTab == 0) {
                    IconButton(
                        enabled = strokes.isNotEmpty(),
                        onClick = {
                            val last = strokes.removeLastOrNull() ?: return@IconButton
                            redoStrokes.add(last)
                        }
                    ) { Icon(Icons.AutoMirrored.Rounded.Undo, contentDescription = "Undo stroke") }
                    IconButton(
                        enabled = redoStrokes.isNotEmpty(),
                        onClick = {
                            val last = redoStrokes.removeLastOrNull() ?: return@IconButton
                            strokes.add(last)
                        }
                    ) { Icon(Icons.AutoMirrored.Rounded.Redo, contentDescription = "Redo stroke") }
                    IconButton(
                        enabled = strokes.isNotEmpty(),
                        onClick = { strokes.clear(); redoStrokes.clear() }
                    ) { Icon(Icons.Outlined.LayersClear, contentDescription = "Clear pad") }
                }
            }
        )

        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            FilterChip(
                selected = activeTab == 0,
                onClick = { activeTab = 0 },
                label = { Text("Draw New") },
                leadingIcon = if (activeTab == 0) { { Icon(Icons.Outlined.Draw, null, modifier = Modifier.size(16.dp)) } } else null
            )
            FilterChip(
                selected = activeTab == 1,
                onClick = { activeTab = 1 },
                label = { Text("Saved (${savedList.size})") }
            )
            if (targetPage != null && selectedSig != null) {
                FilterChip(
                    selected = activeTab == 2,
                    onClick = { activeTab = 2 },
                    label = { Text("Stamp on Page") },
                    leadingIcon = if (activeTab == 2) { { Icon(Icons.Rounded.Check, null, modifier = Modifier.size(16.dp)) } } else null
                )
            }
        }

        when (activeTab) {
            0 -> {
                // Draw signature pad
                LazyColumn(
                    modifier = Modifier.weight(1f).fillMaxWidth().padding(horizontal = 14.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    item {
                        Spacer(modifier = Modifier.height(4.dp))
                        GlassCard(modifier = Modifier.fillMaxWidth(), strong = true) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(220.dp)
                                    .padding(10.dp)
                                    .clip(RoundedCornerShape(16.dp))
                                    .background(Color.White)
                                    .border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(16.dp))
                                    .pointerInput(inkColorInt, strokeRatio) {
                                        detectDragGestures(
                                            onDragStart = { offset ->
                                                currentPoints = listOf(
                                                    (offset.x / size.width).coerceIn(0f, 1f) to
                                                        (offset.y / size.height).coerceIn(0f, 1f)
                                                )
                                            },
                                            onDrag = { change, _ ->
                                                change.consume()
                                                val p = (change.position.x / size.width).coerceIn(0f, 1f) to
                                                    (change.position.y / size.height).coerceIn(0f, 1f)
                                                currentPoints = currentPoints + p
                                            },
                                            onDragEnd = {
                                                if (currentPoints.isNotEmpty()) {
                                                    strokes.add(SignatureStroke(currentPoints, inkColorInt, strokeRatio))
                                                    redoStrokes.clear()
                                                }
                                                currentPoints = emptyList()
                                            },
                                            onDragCancel = { currentPoints = emptyList() }
                                        )
                                    }
                            ) {
                                // Subtle signature baseline guide
                                Canvas(modifier = Modifier.fillMaxSize()) {
                                    val baseY = size.height * 0.78f
                                    drawLine(
                                        color = Color(0xFFCBD5E1),
                                        start = Offset(size.width * 0.08f, baseY),
                                        end = Offset(size.width * 0.92f, baseY),
                                        strokeWidth = 2f
                                    )

                                    fun renderStroke(stroke: SignatureStroke) {
                                        if (stroke.points.isEmpty()) return
                                        val pxW = (stroke.strokeWidthRatio * size.height).coerceIn(3f, 24f)
                                        val c = Color(stroke.colorInt)
                                        if (stroke.points.size == 1) {
                                            val pt = stroke.points.first()
                                            drawCircle(c, pxW * 0.5f, Offset(pt.first * size.width, pt.second * size.height))
                                        } else {
                                            val path = Path().apply {
                                                val first = stroke.points.first()
                                                moveTo(first.first * size.width, first.second * size.height)
                                                for (i in 1 until stroke.points.size) {
                                                    val prev = stroke.points[i - 1]
                                                    val curr = stroke.points[i]
                                                    quadraticTo(
                                                        prev.first * size.width, prev.second * size.height,
                                                        ((prev.first + curr.first) * 0.5f) * size.width,
                                                        ((prev.second + curr.second) * 0.5f) * size.height
                                                    )
                                                }
                                                val last = stroke.points.last()
                                                lineTo(last.first * size.width, last.second * size.height)
                                            }
                                            drawPath(path, c, style = Stroke(width = pxW, cap = StrokeCap.Round, join = StrokeJoin.Round))
                                        }
                                    }

                                    strokes.forEach { renderStroke(it) }
                                    if (currentPoints.isNotEmpty()) {
                                        renderStroke(SignatureStroke(currentPoints, inkColorInt, strokeRatio))
                                    }
                                }
                                if (strokes.isEmpty() && currentPoints.isEmpty()) {
                                    Text(
                                        text = "Sign here with your finger",
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = Color(0xFF94A3B8),
                                        modifier = Modifier.align(Alignment.Center)
                                    )
                                }
                            }
                        }
                    }

                    item {
                        GlassCard(modifier = Modifier.fillMaxWidth()) {
                            Column(
                                modifier = Modifier.padding(14.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Text("Ink Color", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)
                                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                    colorOptions.forEach { (colorInt, label) ->
                                        val selected = inkColorInt == colorInt
                                        Box(
                                            modifier = Modifier
                                                .size(48.dp)
                                                .clip(CircleShape)
                                                .clickable { inkColorInt = colorInt },
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Box(
                                                modifier = Modifier
                                                    .size(if (selected) 34.dp else 28.dp)
                                                    .clip(CircleShape)
                                                    .background(Color(colorInt))
                                                    .border(
                                                        width = if (selected) 3.dp else 1.dp,
                                                        color = if (selected) MaterialTheme.colorScheme.primary else Color.White,
                                                        shape = CircleShape
                                                    )
                                            ) {
                                                if (selected) {
                                                    Icon(
                                                        Icons.Rounded.Check,
                                                        contentDescription = label,
                                                        tint = Color.White,
                                                        modifier = Modifier.size(16.dp).align(Alignment.Center)
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }
                                Text(
                                    "Pen Thickness",
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.SemiBold
                                )
                                Slider(
                                    value = strokeRatio,
                                    onValueChange = { strokeRatio = it },
                                    valueRange = 0.008f..0.042f
                                )
                                OutlinedTextField(
                                    value = sigLabel,
                                    onValueChange = { sigLabel = it },
                                    label = { Text("Label (optional)") },
                                    singleLine = true,
                                    modifier = Modifier.fillMaxWidth(),
                                    shape = RoundedCornerShape(12.dp)
                                )
                                GlassButton(
                                    text = if (targetPage != null) "Save & Place on Page" else "Save Transparent PNG",
                                    icon = Icons.Outlined.Save,
                                    enabled = strokes.isNotEmpty(),
                                    modifier = Modifier.fillMaxWidth(),
                                    onClick = {
                                        scope.launch {
                                            val saved = store.saveSignature(strokes.toList(), label = sigLabel)
                                            if (saved != null) {
                                                savedList = store.listSignatures()
                                                selectedSig = saved
                                                strokes.clear()
                                                redoStrokes.clear()
                                                sigLabel = ""
                                                onShowMessage("Signature saved")
                                                activeTab = if (targetPage != null) 2 else 1
                                            } else {
                                                onShowMessage("Could not save signature")
                                            }
                                        }
                                    }
                                )
                            }
                        }
                    }
                }
            }

            1 -> {
                if (savedList.isEmpty()) {
                    Box(modifier = Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Text("No saved signatures yet", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                            GlassButton(text = "Draw First Signature", icon = Icons.Outlined.Draw, onClick = { activeTab = 0 })
                        }
                    }
                } else {
                    LazyColumn(
                        modifier = Modifier.weight(1f).fillMaxWidth().padding(horizontal = 14.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        items(savedList, key = { it.id }) { sig ->
                            val isSel = selectedSig?.id == sig.id
                            GlassCard(
                                modifier = Modifier.fillMaxWidth(),
                                strong = isSel,
                                onClick = {
                                    selectedSig = sig
                                    if (targetPage != null) activeTab = 2
                                }
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth().padding(12.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .width(120.dp)
                                            .height(58.dp)
                                            .clip(RoundedCornerShape(10.dp))
                                            .background(Color.White)
                                            .border(
                                                1.dp,
                                                if (isSel) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline,
                                                RoundedCornerShape(10.dp)
                                            ),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        AsyncImage(
                                            model = sig.file,
                                            contentDescription = sig.label,
                                            modifier = Modifier.fillMaxSize().padding(6.dp),
                                            contentScale = ContentScale.Fit
                                        )
                                    }
                                    Spacer(modifier = Modifier.width(12.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(sig.label, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                                        Text("Transparent PNG", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    }
                                    if (targetPage != null) {
                                        GlassButton(
                                            text = "Use",
                                            style = GlassButtonStyle.SECONDARY,
                                            onClick = { selectedSig = sig; activeTab = 2 }
                                        )
                                    }
                                    IconButton(onClick = {
                                        store.deleteSignature(sig)
                                        savedList = store.listSignatures()
                                        onShowMessage("Deleted signature")
                                    }) {
                                        Icon(Icons.Outlined.DeleteOutline, contentDescription = "Delete signature", tint = MaterialTheme.colorScheme.error)
                                    }
                                }
                            }
                        }
                    }
                }
            }

            2 -> {
                val page = targetPage
                val sig = selectedSig
                if (page != null && sig != null) {
                    val sigBitmap = remember(sig.file.absolutePath) { BitmapFactory.decodeFile(sig.file.absolutePath) }
                    Column(
                        modifier = Modifier.weight(1f).fillMaxWidth().padding(horizontal = 14.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        GlassCard(modifier = Modifier.weight(1f).fillMaxWidth(), strong = true) {
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .padding(10.dp)
                                    .pointerInput(sig.id) {
                                        detectDragGestures { change, dragAmount ->
                                            change.consume()
                                            centerX = (centerX + dragAmount.x / size.width.coerceAtLeast(1)).coerceIn(0.08f, 0.92f)
                                            centerY = (centerY + dragAmount.y / size.height.coerceAtLeast(1)).coerceIn(0.08f, 0.92f)
                                        }
                                    },
                                contentAlignment = Alignment.Center
                            ) {
                                AsyncImage(
                                    model = page.processedImagePath,
                                    contentDescription = "Page preview",
                                    modifier = Modifier.fillMaxSize(),
                                    contentScale = ContentScale.Fit
                                )
                                if (sigBitmap != null) {
                                    Image(
                                        bitmap = sigBitmap.asImageBitmap(),
                                        contentDescription = "Signature placement",
                                        modifier = Modifier
                                            .fillMaxWidth(widthRatio)
                                            .aspectRatio(sigBitmap.width.toFloat() / sigBitmap.height.coerceAtLeast(1))
                                            .graphicsLayer {
                                                translationX = (centerX - 0.5f) * 700f
                                                translationY = (centerY - 0.5f) * 900f
                                                rotationZ = rotationDeg
                                                alpha = opacity
                                            }
                                            .border(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.65f), RoundedCornerShape(6.dp))
                                    )
                                }
                            }
                        }

                        GlassCard(modifier = Modifier.fillMaxWidth()) {
                            Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Text("Drag on preview to move • Size ${(widthRatio * 100).toInt()}% • Angle ${rotationDeg.toInt()}°", style = MaterialTheme.typography.labelSmall)
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text("Size", modifier = Modifier.width(56.dp), style = MaterialTheme.typography.labelMedium)
                                    Slider(value = widthRatio, onValueChange = { widthRatio = it }, valueRange = 0.12f..0.75f, modifier = Modifier.weight(1f))
                                }
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text("Rotate", modifier = Modifier.width(56.dp), style = MaterialTheme.typography.labelMedium)
                                    Slider(value = rotationDeg, onValueChange = { rotationDeg = it }, valueRange = -45f..45f, modifier = Modifier.weight(1f))
                                }
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text("Opacity", modifier = Modifier.width(56.dp), style = MaterialTheme.typography.labelMedium)
                                    Slider(value = opacity, onValueChange = { opacity = it }, valueRange = 0.25f..1f, modifier = Modifier.weight(1f))
                                }
                                GlassButton(
                                    text = "Apply Signature to Page",
                                    icon = Icons.Rounded.Check,
                                    modifier = Modifier.fillMaxWidth(),
                                    onClick = {
                                        onApplySignatureToPage?.invoke(page, sig.file, centerX, centerY, widthRatio, rotationDeg, opacity)
                                    }
                                )
                            }
                        }
                        Spacer(modifier = Modifier.height(4.dp))
                    }
                }
            }
        }
    }
}
