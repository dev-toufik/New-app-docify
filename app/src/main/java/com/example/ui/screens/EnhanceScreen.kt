package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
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
import androidx.compose.material.icons.automirrored.rounded.RotateRight
import androidx.compose.material.icons.outlined.Compare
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.model.PendingPageEdit
import com.example.model.ScanFilter
import com.example.ui.theme.LaserCyan
import com.example.ui.theme.NavyDeep
import com.example.ui.theme.StudioGlass
import com.example.ui.theme.StudioVoid
import java.io.File

private enum class AdjustParam(val label: String) {
    CLARITY("Clarity"),
    BRIGHTNESS("Brightness"),
    CONTRAST("Contrast"),
    SHARPNESS("Sharpness")
}

@Composable
fun EnhanceScreen(
    edit: PendingPageEdit,
    isProcessing: Boolean,
    onSelectFilter: (ScanFilter) -> Unit,
    onClarityChange: (Float) -> Unit,
    onBrightnessChange: (Float) -> Unit,
    onContrastChange: (Float) -> Unit,
    onSharpnessChange: (Float) -> Unit,
    onRotateRight: () -> Unit,
    onResetToOriginal: () -> Unit,
    onSavePage: () -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    BackHandler(onBack = onBack)
    var showingOriginal by remember { mutableStateOf(false) }
    var activeParam by remember { mutableStateOf(AdjustParam.CLARITY) }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(StudioVoid)
            .statusBarsPadding()
            .navigationBarsPadding()
    ) {
        // Top bar
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onBack, modifier = Modifier.testTag("enhance_back_button")) {
                    Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back", tint = Color.White)
                }
                Text("Enhance Page", style = MaterialTheme.typography.titleLarge, color = Color.White, fontWeight = FontWeight.SemiBold)
            }
            Row {
                IconButton(onClick = onResetToOriginal, modifier = Modifier.testTag("enhance_reset_button")) {
                    Icon(Icons.Outlined.RestartAlt, contentDescription = "Restore original", tint = Color.White)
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

            Surface(
                shape = RoundedCornerShape(999.dp),
                color = StudioGlass,
                modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 8.dp)
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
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
                Surface(shape = RoundedCornerShape(14.dp), color = StudioGlass) {
                    CircularProgressIndicator(
                        color = LaserCyan,
                        modifier = Modifier.padding(16.dp).size(28.dp),
                        strokeWidth = 3.dp
                    )
                }
            }
        }

        // Controls panel
        Surface(
            color = Color(0xFF141A24),
            shape = RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(top = 14.dp, bottom = 14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                // 6 Professional Filters
                LazyRow(
                    contentPadding = PaddingValues(horizontal = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(ScanFilter.entries) { filter ->
                        val selected = edit.filter == filter
                        Surface(
                            onClick = { onSelectFilter(filter) },
                            shape = RoundedCornerShape(10.dp),
                            color = if (selected) LaserCyan else Color.White.copy(alpha = 0.08f),
                            border = if (selected) null else BorderStroke(0.75.dp, Color.White.copy(alpha = 0.16f)),
                            modifier = Modifier.heightIn(min = 48.dp).testTag("filter_${filter.name.lowercase()}")
                        ) {
                            Box(modifier = Modifier.padding(horizontal = 14.dp), contentAlignment = Alignment.Center) {
                                Text(
                                    text = filter.displayLabel,
                                    color = if (selected) Color.White else Color.White.copy(alpha = 0.9f),
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium
                                )
                            }
                        }
                    }
                }

                // Adjustment parameter tabs
                LazyRow(
                    contentPadding = PaddingValues(horizontal = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(AdjustParam.entries) { param ->
                        FilterChip(
                            selected = activeParam == param,
                            onClick = { activeParam = param },
                            label = { Text(param.label) },
                            shape = RoundedCornerShape(8.dp),
                            colors = FilterChipDefaults.filterChipColors(
                                labelColor = Color.White.copy(alpha = 0.8f),
                                selectedContainerColor = Color.White.copy(alpha = 0.16f),
                                selectedLabelColor = Color.White
                            )
                        )
                    }
                }

                // Active Slider
                val (value, range, labelText) = when (activeParam) {
                    AdjustParam.CLARITY -> Triple(edit.clarity, 0f..1f, "${(edit.clarity * 100).toInt()}%")
                    AdjustParam.BRIGHTNESS -> Triple(edit.brightness, -0.6f..0.6f, "${(edit.brightness * 100).toInt()}")
                    AdjustParam.CONTRAST -> Triple(edit.contrast, 0.6f..1.8f, String.format(java.util.Locale.US, "%.1fx", edit.contrast))
                    AdjustParam.SHARPNESS -> Triple(edit.sharpness, 0f..1f, "${(edit.sharpness * 100).toInt()}%")
                }
                Column(modifier = Modifier.padding(horizontal = 18.dp)) {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text(activeParam.label, color = Color.White.copy(alpha = 0.85f), style = MaterialTheme.typography.labelMedium)
                        Text(labelText, color = Color(0xFF93C5FD), style = MaterialTheme.typography.labelMedium)
                    }
                    Slider(
                        value = value,
                        valueRange = range,
                        onValueChange = { v ->
                            when (activeParam) {
                                AdjustParam.CLARITY -> onClarityChange(v)
                                AdjustParam.BRIGHTNESS -> onBrightnessChange(v)
                                AdjustParam.CONTRAST -> onContrastChange(v)
                                AdjustParam.SHARPNESS -> onSharpnessChange(v)
                            }
                        },
                        colors = SliderDefaults.colors(
                            thumbColor = Color.White,
                            activeTrackColor = LaserCyan,
                            inactiveTrackColor = Color.White.copy(alpha = 0.2f)
                        )
                    )
                }

                Button(
                    onClick = onSavePage,
                    enabled = !isProcessing,
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = LaserCyan, contentColor = Color.White),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp)
                        .heightIn(min = 50.dp)
                        .testTag("save_page_button")
                ) {
                    Icon(Icons.Rounded.Check, contentDescription = null, modifier = Modifier.size(20.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Save Page", fontWeight = FontWeight.SemiBold)
                }
            }
        }
    }
}
