package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.ExpandLess
import androidx.compose.material.icons.outlined.ExpandMore
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import com.example.ui.theme.docifySwitchColors
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.model.ExportFormat
import com.example.model.ExportOptions
import com.example.model.ExportResolution
import com.example.model.PageOrientation
import com.example.model.PdfPageLayout
import com.example.model.PdfPageSize
import com.example.model.PdfTextAlign
import com.example.ui.theme.GlassCard
import com.example.ui.theme.LocalLiquidGlass
import java.util.Locale

private val textSwatches = listOf(
    0xFF202B3CL,
    0xFF315A8CL,
    0xFF1E3A5FL,
    0xFF991B1BL,
    0xFF64748BL
)

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun ExportSheet(
    options: ExportOptions,
    onOptionsChange: (ExportOptions) -> Unit,
    onPreviewPdf: ((ExportOptions) -> Unit)? = null,
    onSaveToDevice: (ExportOptions) -> Unit,
    onShare: (ExportOptions) -> Unit,
    onDismiss: () -> Unit
) {
    val glass = LocalLiquidGlass.current
    var showLayoutAdvanced by remember { mutableStateOf(false) }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = glass.strongTop,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                text = "Export & Format",
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold
            )

            OutlinedTextField(
                value = options.fileName,
                onValueChange = { onOptionsChange(options.copy(fileName = it)) },
                label = { Text("File name") },
                suffix = { Text(".${options.format.extension}") },
                singleLine = true,
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.fillMaxWidth().testTag("export_filename_input")
            )

            // Format
            Text("Format", style = MaterialTheme.typography.labelLarge)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                ExportFormat.entries.forEach { fmt ->
                    FilterChip(
                        selected = options.format == fmt,
                        onClick = { onOptionsChange(options.copy(format = fmt)) },
                        label = { Text(fmt.name) },
                        modifier = Modifier.testTag("export_format_${fmt.name.lowercase()}")
                    )
                }
            }

            // PDF-specific controls
            if (options.format == ExportFormat.PDF) {
                Text("Page Layout", style = MaterialTheme.typography.labelLarge)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    PdfPageLayout.entries.forEach { layout ->
                        FilterChip(
                            selected = options.pageLayout == layout,
                            onClick = { onOptionsChange(options.copy(pageLayout = layout)) },
                            label = { Text(layout.label) },
                            modifier = Modifier.testTag("export_layout_${layout.name.lowercase()}")
                        )
                    }
                }
                Text("Page Size", style = MaterialTheme.typography.labelLarge)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    PdfPageSize.entries.forEach { size ->
                        FilterChip(
                            selected = options.pageSize == size,
                            onClick = { onOptionsChange(options.copy(pageSize = size)) },
                            label = { Text(size.label) }
                        )
                    }
                }
                if (options.pageSize == PdfPageSize.CUSTOM) {
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        OutlinedTextField(
                            value = options.customWidthPt.toString(),
                            onValueChange = { v ->
                                v.toIntOrNull()?.let { onOptionsChange(options.copy(customWidthPt = it)) }
                            },
                            label = { Text("Width (pt)") },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedTextField(
                            value = options.customHeightPt.toString(),
                            onValueChange = { v ->
                                v.toIntOrNull()?.let { onOptionsChange(options.copy(customHeightPt = it)) }
                            },
                            label = { Text("Height (pt)") },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
                if (options.pageSize != PdfPageSize.ORIGINAL) {
                    Text("Orientation", style = MaterialTheme.typography.labelLarge)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        PageOrientation.entries.forEach { orient ->
                            FilterChip(
                                selected = options.orientation == orient,
                                onClick = { onOptionsChange(options.copy(orientation = orient)) },
                                label = { Text(orient.label) }
                            )
                        }
                    }
                }

                // Expandable PDF Layout & Text Formatting panel
                GlassCard(
                    onClick = { showLayoutAdvanced = !showLayoutAdvanced },
                    shape = RoundedCornerShape(16.dp),
                    elevation = 4.dp,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 12.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Page Layout, Watermark & Text", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                            Text("Margins, borders, page numbers, heading & notes", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Icon(if (showLayoutAdvanced) Icons.Outlined.ExpandLess else Icons.Outlined.ExpandMore, contentDescription = null)
                    }
                }

                AnimatedVisibility(
                    visible = showLayoutAdvanced,
                    enter = fadeIn() + expandVertically(),
                    exit = fadeOut() + shrinkVertically()
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    // Live mini page preview
                    Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                        val ratio = if (options.orientation == PageOrientation.LANDSCAPE && options.pageSize != PdfPageSize.ORIGINAL) 1.38f else 0.72f
                        Box(
                            modifier = Modifier
                                .width(130.dp)
                                .aspectRatio(ratio)
                                .clip(RoundedCornerShape(6.dp))
                                .background(Color.White)
                                .border(
                                    width = if (options.borderEnabled) 2.dp else 1.dp,
                                    color = if (options.borderEnabled) MaterialTheme.colorScheme.primary else Color(0xFFCBD5E1),
                                    shape = RoundedCornerShape(6.dp)
                                )
                                .padding((options.marginPt / 4f).coerceIn(3f, 16f).dp)
                        ) {
                            Column(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalAlignment = when (options.textAlign) {
                                    PdfTextAlign.LEFT -> Alignment.Start
                                    PdfTextAlign.CENTER -> Alignment.CenterHorizontally
                                    PdfTextAlign.RIGHT -> Alignment.End
                                }
                            ) {
                                if (options.headingText.isNotBlank()) {
                                    Text(
                                        text = options.headingText,
                                        color = Color(options.textColorHex),
                                        fontSize = 8.sp,
                                        fontWeight = FontWeight.Bold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Spacer(modifier = Modifier.height(3.dp))
                                }
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .weight(1f)
                                        .background(Color(0xFFF1F5F9), RoundedCornerShape(3.dp))
                                )
                                if (options.noteText.isNotBlank()) {
                                    Spacer(modifier = Modifier.height(3.dp))
                                    Text(
                                        text = options.noteText,
                                        color = Color(options.textColorHex),
                                        fontSize = 7.sp,
                                        fontWeight = if (options.fontBold) FontWeight.Bold else FontWeight.Normal,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                if (options.pageNumbersEnabled) {
                                    Text(
                                        text = "Page 1 of N",
                                        fontSize = 6.sp,
                                        color = Color(0xFF64748B),
                                        textAlign = TextAlign.Center,
                                        modifier = Modifier.fillMaxWidth().padding(top = 2.dp)
                                    )
                                }
                            }
                            if (options.watermarkText.isNotBlank()) {
                                Text(
                                    text = options.watermarkText,
                                    color = MaterialTheme.colorScheme.primary.copy(alpha = 0.25f),
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 10.sp,
                                    maxLines = 1,
                                    modifier = Modifier.align(Alignment.Center).rotate(-30f)
                                )
                            }
                        }
                    }

                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("Margins", style = MaterialTheme.typography.bodySmall)
                        Text("${options.marginPt.toInt()} pt", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                    }
                    Slider(
                        value = options.marginPt,
                        onValueChange = { onOptionsChange(options.copy(marginPt = it)) },
                        valueRange = 0f..56f
                    )

                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Text("Page borders", style = MaterialTheme.typography.bodyMedium)
                        Switch(checked = options.borderEnabled, onCheckedChange = { onOptionsChange(options.copy(borderEnabled = it)) }, colors = docifySwitchColors())
                    }
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Text("Page numbers (Page X of Y)", style = MaterialTheme.typography.bodyMedium)
                        Switch(checked = options.pageNumbersEnabled, onCheckedChange = { onOptionsChange(options.copy(pageNumbersEnabled = it)) }, colors = docifySwitchColors())
                    }
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Searchable OCR text layer", style = MaterialTheme.typography.bodyMedium)
                            Text("Embed recognized text inside the PDF", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Switch(checked = options.searchableOcr, onCheckedChange = { onOptionsChange(options.copy(searchableOcr = it)) }, colors = docifySwitchColors())
                    }

                    OutlinedTextField(
                        value = options.watermarkText,
                        onValueChange = { onOptionsChange(options.copy(watermarkText = it)) },
                        label = { Text("Diagonal watermark (optional)") },
                        singleLine = true,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = options.headingText,
                        onValueChange = { onOptionsChange(options.copy(headingText = it)) },
                        label = { Text("Header title on page 1") },
                        singleLine = true,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = options.noteText,
                        onValueChange = { onOptionsChange(options.copy(noteText = it)) },
                        label = { Text("Editable note below page 1") },
                        maxLines = 3,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    )

                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("Font Size", style = MaterialTheme.typography.bodySmall)
                        Text("${options.fontSizePt.toInt()} pt", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                    }
                    Slider(
                        value = options.fontSizePt,
                        onValueChange = { onOptionsChange(options.copy(fontSizePt = it)) },
                        valueRange = 10f..24f
                    )

                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("Line Spacing", style = MaterialTheme.typography.bodySmall)
                        Text(String.format(Locale.US, "%.2fx", options.lineSpacing), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                    }
                    Slider(
                        value = options.lineSpacing,
                        onValueChange = { onOptionsChange(options.copy(lineSpacing = it)) },
                        valueRange = 1.0f..1.8f
                    )

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                        FilterChip(
                            selected = options.fontBold,
                            onClick = { onOptionsChange(options.copy(fontBold = !options.fontBold)) },
                            label = { Text("Bold") }
                        )
                        PdfTextAlign.entries.forEach { al ->
                            FilterChip(
                                selected = options.textAlign == al,
                                onClick = { onOptionsChange(options.copy(textAlign = al)) },
                                label = { Text(al.label) }
                            )
                        }
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text("Text Color", style = MaterialTheme.typography.bodySmall)
                        textSwatches.forEach { hex ->
                            val selected = options.textColorHex == hex
                            Box(
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .size(30.dp)
                                    .clip(CircleShape)
                                    .background(Color(hex))
                                    .border(
                                        width = if (selected) 3.dp else 1.dp,
                                        color = if (selected) MaterialTheme.colorScheme.primary else Color.LightGray,
                                        shape = CircleShape
                                    )
                                    .clickable { onOptionsChange(options.copy(textColorHex = hex)) }
                            )
                        }
                    }
                    }
                }

                OutlinedTextField(
                    value = options.password,
                    onValueChange = { onOptionsChange(options.copy(password = it)) },
                    label = { Text("Optional PDF Password (RC4-128)") },
                    leadingIcon = { Icon(Icons.Outlined.Lock, contentDescription = null) },
                    visualTransformation = PasswordVisualTransformation(),
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth().testTag("export_password_input")
                )
            }

            // Resolution
            Text("Resolution", style = MaterialTheme.typography.labelLarge)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                ExportResolution.entries.forEach { res ->
                    FilterChip(
                        selected = options.resolution == res,
                        onClick = { onOptionsChange(options.copy(resolution = res)) },
                        label = { Text(res.label) }
                    )
                }
            }

            // Compression Quality
            if (options.format != ExportFormat.PNG) {
                Column {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("Compression Quality", style = MaterialTheme.typography.labelLarge)
                        Text("${options.quality}%", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                    }
                    Slider(
                        value = options.quality.toFloat(),
                        onValueChange = { onOptionsChange(options.copy(quality = it.toInt())) },
                        valueRange = 35f..96f
                    )
                }
            }

            Spacer(modifier = Modifier.height(4.dp))
            if (options.format == ExportFormat.PDF && onPreviewPdf != null) {
                OutlinedButton(
                    onClick = { onPreviewPdf(options) },
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("export_preview_pdf_button")
                ) {
                    Icon(Icons.Outlined.Visibility, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Preview Final PDF")
                }
            }
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedButton(
                    onClick = { onShare(options) },
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.weight(1f).heightIn(min = 50.dp).testTag("export_share_button")
                ) {
                    Icon(Icons.Outlined.Share, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Share")
                }
                Button(
                    onClick = { onSaveToDevice(options) },
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.weight(1f).heightIn(min = 50.dp).testTag("export_save_button")
                ) {
                    Icon(Icons.Outlined.Download, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Save File")
                }
            }
        }
    }
}
