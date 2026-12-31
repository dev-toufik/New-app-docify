package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectTapGestures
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
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.Redo
import androidx.compose.material.icons.automirrored.rounded.RotateLeft
import androidx.compose.material.icons.automirrored.rounded.RotateRight
import androidx.compose.material.icons.automirrored.rounded.Undo
import androidx.compose.material.icons.outlined.Compare
import androidx.compose.material.icons.outlined.Crop
import androidx.compose.material.icons.outlined.DoneAll
import androidx.compose.material.icons.outlined.RestartAlt
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.model.ImageAdjustments
import com.example.model.PendingPageEdit
import com.example.model.ScanFilter
import com.example.ui.theme.StudioGlass
import com.example.ui.theme.StudioGlassPill
import com.example.ui.theme.StudioVoid
import com.example.ui.theme.TrustTeal
import com.example.ui.theme.glassPressScale
import java.io.File
import java.util.Locale

private enum class AdjustParam(val label: String) {
    CLARITY("Clarity"),
    BRIGHTNESS("Brightness"),
    CONTRAST("Contrast"),
    SATURATION("Saturation"),
    SHARPNESS("Sharpness"),
    EXPOSURE("Exposure"),
    HIGHLIGHTS("Highlights"),
    SHADOWS("Shadows"),
    TEMPERATURE("Temp"),
    TINT("Tint"),
    WHITE_BALANCE("White Bal"),
    DETAILS("Details"),
    NOISE_REDUCTION("Denoise"),
    BW_THRESHOLD("B&W Cut")
}

@Composable
fun EnhanceScreen(
    edit: PendingPageEdit,
    isProcessing: Boolean,
    canUndo: Boolean = false,
    canRedo: Boolean = false,
    canApplyToAll: Boolean = false,
    onSelectFilter: (ScanFilter) -> Unit,
    onClarityChange: (Float) -> Unit,
    onAdjustmentsChange: (ImageAdjustments, Boolean) -> Unit,
    onUndo: () -> Unit = {},
    onRedo: () -> Unit = {},
    onApplyToAllPages: () -> Unit = {},
    onRotateRight: () -> Unit,
    onResetToOriginal: () -> Unit,
    onSavePage: () -> Unit,
    onBack: () -> Unit,
    onRotateLeft: () -> Unit = {},
    onOpenCrop: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    BackHandler(onBack = onBack)
    var showingOriginal by remember { mutableStateOf(false) }
    var activeParam by remember { mutableStateOf(AdjustParam.CLARITY) }
    val adj = edit.adjustments
    val availableParams = remember(edit.filter) {
        if (edit.filter == ScanFilter.BLACK_AND_WHITE) AdjustParam.entries
        else AdjustParam.entries.filter { it != AdjustParam.BW_THRESHOLD }
    }
    if (activeParam !in availableParams) {
        activeParam = AdjustParam.CLARITY
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(StudioVoid)
            .statusBarsPadding()
            .navigationBarsPadding()
    ) {
        // Top bar
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 6.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onBack, modifier = Modifier.testTag("enhance_back_button")) {
                    Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back", tint = Color.White)
                }
                Text("Enhance", style = MaterialTheme.typography.titleLarge, color = Color.White, fontWeight = FontWeight.SemiBold)
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onUndo, enabled = canUndo, modifier = Modifier.testTag("enhance_undo_button")) {
                    Icon(Icons.AutoMirrored.Rounded.Undo, contentDescription = "Undo", tint = if (canUndo) Color.White else Color.White.copy(alpha = 0.35f))
                }
                IconButton(onClick = onRedo, enabled = canRedo, modifier = Modifier.testTag("enhance_redo_button")) {
                    Icon(Icons.AutoMirrored.Rounded.Redo, contentDescription = "Redo", tint = if (canRedo) Color.White else Color.White.copy(alpha = 0.35f))
                }
                IconButton(onClick = onResetToOriginal, modifier = Modifier.testTag("enhance_reset_button")) {
                    Icon(Icons.Outlined.RestartAlt, contentDescription = "Reset original", tint = Color.White)
                }
                if (onOpenCrop != null) {
                    IconButton(onClick = onOpenCrop, modifier = Modifier.testTag("enhance_crop_button")) {
                        Icon(
                            Icons.Outlined.Crop,
                            contentDescription = "Crop page",
                            tint = Color.White
                        )
                    }
                }
                IconButton(onClick = onRotateLeft, modifier = Modifier.testTag("enhance_rotate_left_button")) {
                    Icon(
                        Icons.AutoMirrored.Rounded.RotateLeft,
                        contentDescription = "Rotate left",
                        tint = Color.White
                    )
                }
                IconButton(onClick = onRotateRight, modifier = Modifier.testTag("enhance_rotate_button")) {
                    Icon(Icons.AutoMirrored.Rounded.RotateRight, contentDescription = "Rotate right", tint = Color.White)
                }
            }
        }

        // Image preview area with hold-to-compare
        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 8.dp)
                .pointerInput(Unit) {
                    detectTapGestures(onPress = {
                        showingOriginal = true
                        tryAwaitRelease()
                        showingOriginal = false
                    })
                },
            contentAlignment = Alignment.Center
        ) {
            val previewPath = if (showingOriginal) edit.rawImagePath else (edit.processedPreviewPath ?: edit.rawImagePath)
            AsyncImage(
                model = File(previewPath),
                contentDescription = "Enhanced page preview",
                contentScale = ContentScale.Fit,
                modifier = Modifier.fillMaxSize()
            )

            StudioGlassPill(
                modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 8.dp)
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 7.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(Icons.Outlined.Compare, contentDescription = null, tint = Color.White, modifier = Modifier.size(14.dp))
                    Text(
                        text = if (showingOriginal) "Showing Original" else "Hold image to compare",
                        style = MaterialTheme.typography.labelSmall,
                        color = Color.White
                    )
                }
            }

            if (isProcessing) {
                StudioGlassPill(shape = RoundedCornerShape(16.dp)) {
                    CircularProgressIndicator(
                        color = com.example.ui.theme.ScannerAccentLight,
                        modifier = Modifier.padding(16.dp).size(28.dp),
                        strokeWidth = 3.dp
                    )
                }
            }
        }

        // Clean slate controls panel
        Surface(
            color = com.example.ui.theme.SurfaceDark,
            shape = RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp),
            modifier = Modifier
                .fillMaxWidth()
                .border(
                    width = 1.dp,
                    color = com.example.ui.theme.BorderDark,
                    shape = RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp)
                )
        ) {
            Column(
                modifier = Modifier.padding(top = 14.dp, bottom = 14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                // 9 Professional Scanner Filters
                LazyRow(
                    contentPadding = PaddingValues(horizontal = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(ScanFilter.entries) { filter ->
                        val selected = edit.filter == filter
                        val chipInteraction = remember { MutableInteractionSource() }
                        Surface(
                            onClick = { onSelectFilter(filter) },
                            interactionSource = chipInteraction,
                            shape = RoundedCornerShape(12.dp),
                            color = if (selected) com.example.ui.theme.ScannerAccentLight else com.example.ui.theme.SurfaceHighDark,
                            border = BorderStroke(
                                if (selected) 1.dp else 0.75.dp,
                                if (selected) com.example.ui.theme.ScannerAccentLight else com.example.ui.theme.BorderDark
                            ),
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .glassPressScale(chipInteraction, 0.94f)
                                .testTag("filter_${filter.name.lowercase()}")
                        ) {
                            Box(modifier = Modifier.padding(horizontal = 14.dp), contentAlignment = Alignment.Center) {
                                Text(
                                    text = filter.displayLabel,
                                    color = if (selected) com.example.ui.theme.OnPrimaryDark else com.example.ui.theme.InkDark,
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium
                                )
                            }
                        }
                    }
                }

                // 12+ Manual Adjustment Parameter Chips
                LazyRow(
                    contentPadding = PaddingValues(horizontal = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(availableParams) { param ->
                        FilterChip(
                            selected = activeParam == param,
                            onClick = { activeParam = param },
                            label = { Text(param.label, maxLines = 1) },
                            shape = RoundedCornerShape(8.dp),
                            colors = FilterChipDefaults.filterChipColors(
                                labelColor = Color.White.copy(alpha = 0.8f),
                                selectedContainerColor = Color.White.copy(alpha = 0.18f),
                                selectedLabelColor = Color.White
                            )
                        )
                    }
                }

                // Active Slider
                val (value, range, labelText) = when (activeParam) {
                    AdjustParam.CLARITY -> Triple(edit.clarity, 0f..1f, "${(edit.clarity * 100).toInt()}%")
                    AdjustParam.BRIGHTNESS -> Triple(adj.brightness, -0.6f..0.6f, "${(adj.brightness * 100).toInt()}")
                    AdjustParam.CONTRAST -> Triple(adj.contrast, 0.55f..1.9f, String.format(Locale.US, "%.2fx", adj.contrast))
                    AdjustParam.SATURATION -> Triple(adj.saturation, 0f..2f, "${(adj.saturation * 100).toInt()}%")
                    AdjustParam.SHARPNESS -> Triple(adj.sharpness, 0f..1f, "${(adj.sharpness * 100).toInt()}%")
                    AdjustParam.EXPOSURE -> Triple(adj.exposure, -0.8f..0.8f, String.format(Locale.US, "%+.2f EV", adj.exposure))
                    AdjustParam.HIGHLIGHTS -> Triple(adj.highlights, -1f..1f, "${(adj.highlights * 100).toInt()}")
                    AdjustParam.SHADOWS -> Triple(adj.shadows, -1f..1f, "${(adj.shadows * 100).toInt()}")
                    AdjustParam.TEMPERATURE -> Triple(adj.temperature, -1f..1f, "${(adj.temperature * 100).toInt()}")
                    AdjustParam.TINT -> Triple(adj.tint, -1f..1f, "${(adj.tint * 100).toInt()}")
                    AdjustParam.WHITE_BALANCE -> Triple(adj.whiteBalance, 0f..1f, "${(adj.whiteBalance * 100).toInt()}%")
                    AdjustParam.DETAILS -> Triple(adj.details, 0f..1f, "${(adj.details * 100).toInt()}%")
                    AdjustParam.NOISE_REDUCTION -> Triple(adj.noiseReduction, 0f..1f, "${(adj.noiseReduction * 100).toInt()}%")
                    AdjustParam.BW_THRESHOLD -> Triple(adj.bwThreshold, 0.15f..0.85f, "${(adj.bwThreshold * 100).toInt()}%")
                }

                Column(modifier = Modifier.padding(horizontal = 18.dp)) {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text(activeParam.label, color = Color.White.copy(alpha = 0.85f), style = MaterialTheme.typography.labelMedium)
                        Text(labelText, color = com.example.ui.theme.ScannerAccentLight, style = MaterialTheme.typography.labelMedium)
                    }
                    Slider(
                        value = value.coerceIn(range.start, range.endInclusive),
                        valueRange = range,
                        onValueChange = { v ->
                            when (activeParam) {
                                AdjustParam.CLARITY -> onClarityChange(v)
                                AdjustParam.BRIGHTNESS -> onAdjustmentsChange(adj.copy(brightness = v), false)
                                AdjustParam.CONTRAST -> onAdjustmentsChange(adj.copy(contrast = v), false)
                                AdjustParam.SATURATION -> onAdjustmentsChange(adj.copy(saturation = v), false)
                                AdjustParam.SHARPNESS -> onAdjustmentsChange(adj.copy(sharpness = v), false)
                                AdjustParam.EXPOSURE -> onAdjustmentsChange(adj.copy(exposure = v), false)
                                AdjustParam.HIGHLIGHTS -> onAdjustmentsChange(adj.copy(highlights = v), false)
                                AdjustParam.SHADOWS -> onAdjustmentsChange(adj.copy(shadows = v), false)
                                AdjustParam.TEMPERATURE -> onAdjustmentsChange(adj.copy(temperature = v), false)
                                AdjustParam.TINT -> onAdjustmentsChange(adj.copy(tint = v), false)
                                AdjustParam.WHITE_BALANCE -> onAdjustmentsChange(adj.copy(whiteBalance = v), false)
                                AdjustParam.DETAILS -> onAdjustmentsChange(adj.copy(details = v), false)
                                AdjustParam.NOISE_REDUCTION -> onAdjustmentsChange(adj.copy(noiseReduction = v), false)
                                AdjustParam.BW_THRESHOLD -> onAdjustmentsChange(adj.copy(bwThreshold = v), false)
                            }
                        },
                        onValueChangeFinished = {
                            if (activeParam != AdjustParam.CLARITY) {
                                onAdjustmentsChange(adj, true)
                            }
                        },
                        colors = SliderDefaults.colors(
                            thumbColor = Color.White,
                            activeTrackColor = TrustTeal,
                            inactiveTrackColor = Color.White.copy(alpha = 0.22f)
                        )
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    if (canApplyToAll) {
                        OutlinedButton(
                            onClick = onApplyToAllPages,
                            enabled = !isProcessing,
                            shape = RoundedCornerShape(12.dp),
                            border = BorderStroke(1.dp, Color.White.copy(alpha = 0.35f)),
                            colors = ButtonDefaults.outlinedButtonColors(contentColor = Color.White),
                            modifier = Modifier.weight(1f).heightIn(min = 50.dp).testTag("apply_all_pages_button")
                        ) {
                            Icon(Icons.Outlined.DoneAll, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("All Pages", maxLines = 1)
                        }
                    }
                    Button(
                        onClick = onSavePage,
                        enabled = !isProcessing,
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = com.example.ui.theme.ScannerAccentLight,
                            contentColor = com.example.ui.theme.OnPrimaryDark
                        ),
                        modifier = Modifier.weight(1.3f).heightIn(min = 50.dp).testTag("save_page_button")
                    ) {
                        Icon(Icons.Rounded.Check, contentDescription = null, modifier = Modifier.size(20.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Save Page", fontWeight = FontWeight.SemiBold)
                    }
                }
            }
        }
    }
}
