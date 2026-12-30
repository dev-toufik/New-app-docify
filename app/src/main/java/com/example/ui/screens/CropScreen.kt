package com.example.ui.screens

import android.graphics.Bitmap
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.RotateRight
import androidx.compose.material.icons.filled.AutoFixHigh
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.CropFree
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.imaging.DocumentProcessor
import com.example.model.CornerHandle
import com.example.model.CropQuad
import com.example.model.NormPoint
import com.example.model.PendingPageEdit
import com.example.ui.theme.ScannerVermilionLight
import com.example.ui.theme.StudioGlass
import com.example.ui.theme.StudioGlassPill
import com.example.ui.theme.StudioVoid
import com.example.ui.theme.glassPressScale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.hypot
import kotlin.math.min
import kotlin.math.roundToInt

@Composable
fun CropScreen(
    edit: PendingPageEdit,
    pendingImportCount: Int,
    isProcessing: Boolean,
    onQuadChange: (CropQuad) -> Unit,
    onAutoDetect: () -> Unit,
    onFullPage: () -> Unit,
    onRotateClockwise: () -> Unit,
    onConfirm: () -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    BackHandler(onBack = onBack)

    var previewBitmap by remember { mutableStateOf<Bitmap?>(null) }
    var activeHandle by remember { mutableStateOf<CornerHandle?>(null) }
    val isValidQuad = remember(edit.quad) { edit.quad.isValidConvex(minArea = 0.01f) }

    LaunchedEffect(edit.rawImagePath) {
        val loaded = withContext(Dispatchers.IO) {
            DocumentProcessor.decodeBitmap(edit.rawImagePath, maxDimension = 1400)
        }
        previewBitmap = loaded
    }

    DisposableEffect(Unit) {
        onDispose {
            previewBitmap = null
        }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(StudioVoid)
    ) {
        // Top header bar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .windowInsetsPadding(WindowInsets.statusBars)
                .padding(horizontal = 8.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            StudioGlassPill(shape = CircleShape, modifier = Modifier.padding(end = 8.dp)) {
                IconButton(
                    onClick = onBack,
                    modifier = Modifier.testTag("crop_back_button")
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = stringResource(R.string.cd_back),
                        tint = Color.White
                    )
                }
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = stringResource(R.string.crop_title),
                    style = MaterialTheme.typography.titleLarge,
                    color = Color.White
                )
                Text(
                    text = if (pendingImportCount > 0) {
                        "${stringResource(R.string.crop_hint)} • $pendingImportCount more queued"
                    } else {
                        stringResource(R.string.crop_hint)
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = Color.White.copy(alpha = 0.68f)
                )
            }
        }

        // Validation hint banner
        AnimatedVisibility(visible = !isValidQuad) {
            Surface(
                color = MaterialTheme.colorScheme.error,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = stringResource(R.string.crop_invalid_quad),
                    style = MaterialTheme.typography.labelMedium,
                    color = Color.White,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
                )
            }
        }

        // Interactive photo canvas with draggable 4 corners + magnifier loupe
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .padding(horizontal = 18.dp, vertical = 12.dp),
            contentAlignment = Alignment.Center
        ) {
            val bmp = previewBitmap
            if (bmp == null) {
                CircularProgressIndicator(color = ScannerVermilionLight)
            } else {
                val maxW = constraints.maxWidth.toFloat()
                val maxH = constraints.maxHeight.toFloat()
                val imgAspect = bmp.width.toFloat() / bmp.height.coerceAtLeast(1).toFloat()
                val boxAspect = maxW / maxH.coerceAtLeast(1f)

                val drawW: Float
                val drawH: Float
                if (imgAspect > boxAspect) {
                    drawW = maxW
                    drawH = maxW / imgAspect
                } else {
                    drawH = maxH
                    drawW = maxH * imgAspect
                }
                val offsetX = (maxW - drawW) * 0.5f
                val offsetY = (maxH - drawH) * 0.5f
                val imageRect = Rect(offsetX, offsetY, offsetX + drawW, offsetY + drawH)

                val density = LocalDensity.current
                val hitRadiusPx = with(density) { 44.dp.toPx() }
                val latestQuad by rememberUpdatedState(edit.quad)
                val latestOnQuadChange by rememberUpdatedState(onQuadChange)
                val latestRect by rememberUpdatedState(imageRect)

                val imageBitmap = remember(bmp) { bmp.asImageBitmap() }

                Box(modifier = Modifier.fillMaxSize()) {
                    // Underlying photo
                    Image(
                        bitmap = imageBitmap,
                        contentDescription = stringResource(R.string.crop_title),
                        contentScale = ContentScale.Fit,
                        modifier = Modifier.fillMaxSize()
                    )

                    // Interactive scrim + quad + corner handles
                    Canvas(
                        modifier = Modifier
                            .fillMaxSize()
                            .pointerInput(bmp) {
                                detectDragGestures(
                                    onDragStart = { start ->
                                        val rect = latestRect
                                        val quad = latestQuad
                                        val candidates = CornerHandle.entries.map { handle ->
                                            val p = quad[handle]
                                            val screenPt = Offset(
                                                x = rect.left + p.x * rect.width,
                                                y = rect.top + p.y * rect.height
                                            )
                                            handle to hypot(
                                                start.x - screenPt.x,
                                                start.y - screenPt.y
                                            )
                                        }
                                        val closest = candidates.minByOrNull { it.second }
                                        activeHandle = if (closest != null && closest.second <= hitRadiusPx * 1.45f) {
                                            closest.first
                                        } else {
                                            null
                                        }
                                    },
                                    onDrag = { change, _ ->
                                        val handle = activeHandle ?: return@detectDragGestures
                                        change.consume()
                                        val rect = latestRect
                                        val nx = ((change.position.x - rect.left) / rect.width).coerceIn(0f, 1f)
                                        val ny = ((change.position.y - rect.top) / rect.height).coerceIn(0f, 1f)
                                        latestOnQuadChange(latestQuad.withCorner(handle, NormPoint(nx, ny)))
                                    },
                                    onDragEnd = { activeHandle = null },
                                    onDragCancel = { activeHandle = null }
                                )
                            }
                            .testTag("crop_quad_canvas")
                    ) {
                        val q = edit.quad
                        val tl = Offset(imageRect.left + q.topLeft.x * imageRect.width, imageRect.top + q.topLeft.y * imageRect.height)
                        val tr = Offset(imageRect.left + q.topRight.x * imageRect.width, imageRect.top + q.topRight.y * imageRect.height)
                        val br = Offset(imageRect.left + q.bottomRight.x * imageRect.width, imageRect.top + q.bottomRight.y * imageRect.height)
                        val bl = Offset(imageRect.left + q.bottomLeft.x * imageRect.width, imageRect.top + q.bottomLeft.y * imageRect.height)

                        // Dimmed exterior scrim with even-odd cutout
                        val scrimPath = Path().apply {
                            fillType = PathFillType.EvenOdd
                            addRect(imageRect)
                            moveTo(tl.x, tl.y)
                            lineTo(tr.x, tr.y)
                            lineTo(br.x, br.y)
                            lineTo(bl.x, bl.y)
                            close()
                        }
                        drawPath(scrimPath, color = Color.Black.copy(alpha = 0.56f))

                        val strokeColor = if (isValidQuad) ScannerVermilionLight else Color(0xFFFF5A5F)
                        val quadPath = Path().apply {
                            moveTo(tl.x, tl.y)
                            lineTo(tr.x, tr.y)
                            lineTo(br.x, br.y)
                            lineTo(bl.x, bl.y)
                            close()
                        }
                        drawPath(
                            path = quadPath,
                            color = strokeColor,
                            style = Stroke(width = 2.75.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
                        )

                        // Subtle edge midpoint ticks
                        listOf(
                            Offset((tl.x + tr.x) * 0.5f, (tl.y + tr.y) * 0.5f),
                            Offset((tr.x + br.x) * 0.5f, (tr.y + br.y) * 0.5f),
                            Offset((br.x + bl.x) * 0.5f, (br.y + bl.y) * 0.5f),
                            Offset((bl.x + tl.x) * 0.5f, (bl.y + tl.y) * 0.5f)
                        ).forEach { mid ->
                            drawCircle(color = strokeColor, radius = 3.5.dp.toPx(), center = mid)
                        }

                        // Corner handles
                        val handlePoints = listOf(
                            CornerHandle.TOP_LEFT to tl,
                            CornerHandle.TOP_RIGHT to tr,
                            CornerHandle.BOTTOM_RIGHT to br,
                            CornerHandle.BOTTOM_LEFT to bl
                        )
                        handlePoints.forEach { (handle, pt) ->
                            val isActive = handle == activeHandle
                            val outerR = if (isActive) 17.dp.toPx() else 13.dp.toPx()
                            val innerR = if (isActive) 7.dp.toPx() else 5.5.dp.toPx()
                            drawCircle(
                                color = strokeColor.copy(alpha = if (isActive) 0.38f else 0.22f),
                                radius = outerR + 6.dp.toPx(),
                                center = pt
                            )
                            drawCircle(
                                color = Color.White,
                                radius = outerR,
                                center = pt
                            )
                            drawCircle(
                                color = strokeColor,
                                radius = outerR,
                                center = pt,
                                style = Stroke(width = 3.dp.toPx())
                            )
                            drawCircle(
                                color = strokeColor,
                                radius = innerR,
                                center = pt
                            )
                        }
                    }

                    // Magnifier loupe placed opposite the active corner so finger never covers it
                    val dragging = activeHandle
                    if (dragging != null) {
                        val cornerNorm = edit.quad[dragging]
                        val loupeAlignment = when {
                            cornerNorm.x < 0.5f && cornerNorm.y < 0.5f -> Alignment.TopEnd
                            cornerNorm.x >= 0.5f && cornerNorm.y < 0.5f -> Alignment.TopStart
                            cornerNorm.x < 0.5f -> Alignment.TopEnd
                            else -> Alignment.TopStart
                        }
                        Surface(
                            shape = CircleShape,
                            border = BorderStroke(2.5.dp, ScannerVermilionLight),
                            shadowElevation = 8.dp,
                            color = StudioVoid,
                            modifier = Modifier
                                .align(loupeAlignment)
                                .padding(8.dp)
                                .size(104.dp)
                        ) {
                            Canvas(modifier = Modifier.fillMaxSize()) {
                                val srcPatchSize = (min(bmp.width, bmp.height) * 0.16f).toInt().coerceAtLeast(32)
                                val cx = (cornerNorm.x * bmp.width).roundToInt()
                                val cy = (cornerNorm.y * bmp.height).roundToInt()
                                val left = (cx - srcPatchSize / 2).coerceIn(0, (bmp.width - srcPatchSize).coerceAtLeast(0))
                                val top = (cy - srcPatchSize / 2).coerceIn(0, (bmp.height - srcPatchSize).coerceAtLeast(0))
                                val safeW = srcPatchSize.coerceAtMost(bmp.width - left)
                                val safeH = srcPatchSize.coerceAtMost(bmp.height - top)

                                drawImage(
                                    image = imageBitmap,
                                    srcOffset = IntOffset(left, top),
                                    srcSize = IntSize(safeW, safeH),
                                    dstOffset = IntOffset.Zero,
                                    dstSize = IntSize(size.width.roundToInt(), size.height.roundToInt())
                                )

                                // Precision crosshair aligned to corner inside patch
                                val px = ((cx - left).toFloat() / safeW.coerceAtLeast(1)) * size.width
                                val py = ((cy - top).toFloat() / safeH.coerceAtLeast(1)) * size.height
                                val len = 14.dp.toPx()
                                drawLine(
                                    color = ScannerVermilionLight,
                                    start = Offset(px - len, py),
                                    end = Offset(px + len, py),
                                    strokeWidth = 2.dp.toPx()
                                )
                                drawLine(
                                    color = ScannerVermilionLight,
                                    start = Offset(px, py - len),
                                    end = Offset(px, py + len),
                                    strokeWidth = 2.dp.toPx()
                                )
                                drawCircle(
                                    color = Color.White,
                                    radius = 3.dp.toPx(),
                                    center = Offset(px, py),
                                    style = Stroke(1.5.dp.toPx())
                                )
                            }
                        }
                    }

                    if (isProcessing) {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .background(Color.Black.copy(alpha = 0.35f)),
                            contentAlignment = Alignment.Center
                        ) {
                            CircularProgressIndicator(color = ScannerVermilionLight)
                        }
                    }
                }
            }
        }

        // Bottom frosted glass tool deck
        Surface(
            color = Color.Transparent,
            shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp))
                .background(Brush.verticalGradient(listOf(Color(0xD9192826), Color(0xEC0E1817))))
                .border(
                    width = 1.dp,
                    brush = Brush.verticalGradient(listOf(Color.White.copy(alpha = 0.28f), Color.Transparent)),
                    shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)
                )
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .windowInsetsPadding(WindowInsets.navigationBars)
                    .padding(horizontal = 16.dp, vertical = 14.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceEvenly,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    CropToolAction(
                        icon = Icons.Filled.AutoFixHigh,
                        label = stringResource(R.string.action_auto_detect),
                        onClick = onAutoDetect,
                        testTag = "crop_auto_button"
                    )
                    CropToolAction(
                        icon = Icons.Filled.CropFree,
                        label = stringResource(R.string.action_full_page),
                        onClick = onFullPage,
                        testTag = "crop_full_button"
                    )
                    CropToolAction(
                        icon = Icons.AutoMirrored.Filled.RotateRight,
                        label = stringResource(R.string.action_rotate),
                        onClick = onRotateClockwise,
                        testTag = "crop_rotate_button"
                    )
                }
                Spacer(Modifier.height(14.dp))
                Button(
                    onClick = onConfirm,
                    enabled = isValidQuad && !isProcessing,
                    shape = RoundedCornerShape(16.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.primary,
                        contentColor = MaterialTheme.colorScheme.onPrimary
                    ),
                    contentPadding = PaddingValues(vertical = 15.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("crop_confirm_button")
                ) {
                    Icon(Icons.Filled.Check, contentDescription = null, modifier = Modifier.size(19.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = stringResource(R.string.action_straighten),
                        style = MaterialTheme.typography.labelLarge
                    )
                }
            }
        }
    }
}

@Composable
private fun CropToolAction(
    icon: ImageVector,
    label: String,
    onClick: () -> Unit,
    testTag: String
) {
    val interactionSource = remember { MutableInteractionSource() }
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier
            .glassPressScale(interactionSource, pressedScale = 0.92f)
            .clip(RoundedCornerShape(14.dp))
            .clickable(
                interactionSource = interactionSource,
                indication = ripple(color = Color.White.copy(alpha = 0.2f)),
                onClick = onClick
            )
            .padding(horizontal = 18.dp, vertical = 8.dp)
            .testTag(testTag)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = Color.White,
            modifier = Modifier.size(22.dp)
        )
        Spacer(Modifier.height(4.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = Color.White.copy(alpha = 0.85f)
        )
    }
}
