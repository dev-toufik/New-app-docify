package com.example.ui.screens

import android.media.MediaPlayer
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.AudioFile
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.outlined.Stop
import androidx.compose.material3.Button
import androidx.compose.material3.CenterAlignedTopAppBar
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.RangeSlider
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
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
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.audio.AudioEditorEngine
import com.example.audio.AudioProcessResult
import com.example.audio.AudioTrackInfo
import com.example.model.AudioOutputFormat
import com.example.model.formatByteSize
import com.example.ui.theme.GlassCard
import kotlinx.coroutines.launch
import java.io.File

private val bitratePresets = listOf(64_000, 96_000, 128_000, 192_000)

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun AudioEditorScreen(
    outputDir: File,
    onShareFile: (File, String, String) -> Unit,
    onSaveFile: (File, String, String) -> Unit,
    onShowMessage: (String) -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    BackHandler(onBack = onBack)
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    val tracks = remember { mutableStateListOf<AudioTrackInfo>() }
    var isDecoding by remember { mutableStateOf(false) }
    var isExporting by remember { mutableStateOf(false) }

    var trimRange by remember { mutableStateOf(0f..1f) }
    var volume by remember { mutableFloatStateOf(1.0f) }
    var fadeInSec by remember { mutableFloatStateOf(0f) }
    var fadeOutSec by remember { mutableFloatStateOf(0f) }
    var outputFormat by remember { mutableStateOf(AudioOutputFormat.M4A) }
    var bitrateBps by remember { mutableIntStateOf(128_000) }
    var lastResult by remember { mutableStateOf<AudioProcessResult?>(null) }

    var activePlayer by remember { mutableStateOf<MediaPlayer?>(null) }
    var isPlaying by remember { mutableStateOf(false) }

    fun stopPlayback() {
        runCatching {
            activePlayer?.stop()
            activePlayer?.release()
        }
        activePlayer = null
        isPlaying = false
    }

    DisposableEffect(Unit) {
        onDispose { stopPlayback() }
    }

    fun playFilePreview(file: File) {
        stopPlayback()
        runCatching {
            val mp = MediaPlayer().apply {
                setDataSource(file.absolutePath)
                setOnCompletionListener {
                    stopPlayback()
                }
                prepare()
                start()
            }
            activePlayer = mp
            isPlaying = true
        }.onFailure {
            onShowMessage("Could not play preview audio")
        }
    }

    val audioPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            scope.launch {
                isDecoding = true
                lastResult = null
                val info = AudioEditorEngine.loadAudioTrack(context, uri)
                isDecoding = false
                if (info == null) {
                    onShowMessage("Unsupported audio file. Try MP3, WAV, AAC, M4A, FLAC, or OGG.")
                } else {
                    if (tracks.isEmpty()) trimRange = 0f..1f
                    tracks.add(info)
                }
            }
        }
    }

    val primaryColor = MaterialTheme.colorScheme.primary
    val inactiveBarColor = MaterialTheme.colorScheme.outlineVariant

    Scaffold(
        containerColor = Color.Transparent,
        topBar = {
            CenterAlignedTopAppBar(
                colors = TopAppBarDefaults.centerAlignedTopAppBarColors(containerColor = Color.Transparent),
                title = { Text("Audio Editor", fontWeight = FontWeight.SemiBold) },
                navigationIcon = {
                    IconButton(onClick = { stopPlayback(); onBack() }, modifier = Modifier.testTag("audio_back_button")) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back")
                    }
                }
            )
        },
        modifier = modifier
    ) { padding ->
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(padding).animateContentSize(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // Audio-only file import card
            item {
                GlassCard(
                    shape = RoundedCornerShape(20.dp),
                    elevation = 6.dp,
                    modifier = Modifier.fillMaxWidth().animateContentSize()
                ) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text(
                            text = "Supported inputs: MP3, WAV, AAC, M4A, FLAC, OGG (audio only)",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        if (tracks.isNotEmpty()) {
                            tracks.forEachIndexed { idx, track ->
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f), RoundedCornerShape(10.dp))
                                        .padding(horizontal = 12.dp, vertical = 8.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    Icon(Icons.Outlined.AudioFile, contentDescription = null, tint = primaryColor)
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            track.displayName,
                                            style = MaterialTheme.typography.bodyMedium,
                                            fontWeight = FontWeight.Medium,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            "${AudioEditorEngine.formatDurationMs(track.durationMs)} · ${track.sampleRate / 1000} kHz · ${formatByteSize(track.sizeBytes)}",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    IconButton(onClick = {
                                        tracks.removeAt(idx)
                                        lastResult = null
                                    }) {
                                        Icon(Icons.Outlined.DeleteOutline, contentDescription = "Remove track")
                                    }
                                }
                            }
                        }
                        OutlinedButton(
                            onClick = { audioPicker.launch(arrayOf("audio/*")) },
                            enabled = !isDecoding,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("pick_audio_button")
                        ) {
                            if (isDecoding) {
                                CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                                Spacer(modifier = Modifier.width(8.dp))
                                Text("Decoding audio...")
                            } else {
                                Icon(Icons.Outlined.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(if (tracks.isEmpty()) "Select Audio File" else "Add Track to Merge")
                            }
                        }
                    }
                }
            }

            if (tracks.isNotEmpty()) {
                val primaryTrack = tracks.first()
                // Waveform preview + trim range (single track mode)
                if (tracks.size == 1) {
                    item {
                        GlassCard(
                            shape = RoundedCornerShape(20.dp),
                            elevation = 6.dp,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                    Text("Trim & Cut", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                                    val sMs = (trimRange.start * primaryTrack.durationMs).toLong()
                                    val eMs = (trimRange.endInclusive * primaryTrack.durationMs).toLong()
                                    Text(
                                        "${AudioEditorEngine.formatDurationMs(sMs)} – ${AudioEditorEngine.formatDurationMs(eMs)}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = primaryColor
                                    )
                                }
                                Canvas(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(84.dp)
                                        .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f), RoundedCornerShape(10.dp))
                                        .padding(horizontal = 8.dp, vertical = 10.dp)
                                ) {
                                    val peaks = primaryTrack.peaks
                                    if (peaks.isEmpty()) return@Canvas
                                    val stepX = size.width / peaks.size
                                    val barW = (stepX * 0.62f).coerceAtLeast(2f)
                                    val midY = size.height * 0.5f
                                    peaks.forEachIndexed { i, amp ->
                                        val frac = i.toFloat() / peaks.size
                                        val inRange = frac in trimRange.start..trimRange.endInclusive
                                        val h = (amp * size.height * 0.9f).coerceAtLeast(4f)
                                        drawRoundRect(
                                            color = if (inRange) primaryColor else inactiveBarColor,
                                            topLeft = Offset(i * stepX, midY - h * 0.5f),
                                            size = Size(barW, h),
                                            cornerRadius = CornerRadius(3f, 3f)
                                        )
                                    }
                                }
                                RangeSlider(
                                    value = trimRange,
                                    onValueChange = {
                                        if (it.endInclusive - it.start >= 0.02f) trimRange = it
                                    },
                                    valueRange = 0f..1f
                                )
                            }
                        }
                    }
                } else {
                    item {
                        val totalMs = tracks.sumOf { it.durationMs }
                        GlassCard(
                            shape = RoundedCornerShape(18.dp),
                            elevation = 5.dp,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = "Merging ${tracks.size} tracks · Total length ${AudioEditorEngine.formatDurationMs(totalMs)}",
                                style = MaterialTheme.typography.bodySmall,
                                fontWeight = FontWeight.Medium,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .background(MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.35f))
                                    .padding(14.dp)
                            )
                        }
                    }
                }

                // Volume, Fades, Format & Bitrate Controls
                item {
                    GlassCard(
                        shape = RoundedCornerShape(20.dp),
                        elevation = 6.dp,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text("Effects & Export Settings", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)

                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Text("Volume", style = MaterialTheme.typography.bodySmall)
                                Text("${(volume * 100).toInt()}%", style = MaterialTheme.typography.labelSmall, color = primaryColor)
                            }
                            Slider(value = volume, onValueChange = { volume = it }, valueRange = 0.1f..2.0f)

                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Text("Fade In", style = MaterialTheme.typography.bodySmall)
                                Text(String.format(java.util.Locale.US, "%.1fs", fadeInSec), style = MaterialTheme.typography.labelSmall, color = primaryColor)
                            }
                            Slider(value = fadeInSec, onValueChange = { fadeInSec = it }, valueRange = 0f..5f)

                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Text("Fade Out", style = MaterialTheme.typography.bodySmall)
                                Text(String.format(java.util.Locale.US, "%.1fs", fadeOutSec), style = MaterialTheme.typography.labelSmall, color = primaryColor)
                            }
                            Slider(value = fadeOutSec, onValueChange = { fadeOutSec = it }, valueRange = 0f..5f)

                            Text("Output Format", style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.SemiBold)
                            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                AudioOutputFormat.entries.forEach { fmt ->
                                    FilterChip(
                                        selected = outputFormat == fmt,
                                        onClick = { outputFormat = fmt },
                                        label = { Text(fmt.label) }
                                    )
                                }
                            }

                            if (outputFormat != AudioOutputFormat.WAV) {
                                Text("Bitrate (Compression)", style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.SemiBold)
                                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    bitratePresets.forEach { bps ->
                                        FilterChip(
                                            selected = bitrateBps == bps,
                                            onClick = { bitrateBps = bps },
                                            label = { Text("${bps / 1000} kbps") }
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                // Export Button
                item {
                    Button(
                        onClick = {
                            stopPlayback()
                            scope.launch {
                                isExporting = true
                                val outFile = File(outputDir, "docify_audio_${System.currentTimeMillis()}.${outputFormat.extension}")
                                val origBytes = tracks.sumOf { it.sizeBytes }
                                val startMs = (trimRange.start * primaryTrack.durationMs).toLong()
                                val endMs = (trimRange.endInclusive * primaryTrack.durationMs).toLong()
                                val res = AudioEditorEngine.processAndExportAudio(
                                    clips = tracks.map { it.pcm },
                                    originalBytes = origBytes,
                                    trimStartMs = startMs,
                                    trimEndMs = endMs,
                                    volume = volume,
                                    fadeInMs = (fadeInSec * 1000f).toLong(),
                                    fadeOutMs = (fadeOutSec * 1000f).toLong(),
                                    outputFormat = outputFormat,
                                    bitrateBps = bitrateBps,
                                    outFile = outFile
                                )
                                isExporting = false
                                lastResult = res
                                if (res == null) onShowMessage("Could not encode audio in ${outputFormat.label}")
                            }
                        },
                        enabled = !isExporting,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp).testTag("export_audio_button")
                    ) {
                        if (isExporting) {
                            CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.5.dp, color = MaterialTheme.colorScheme.onPrimary)
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Rendering ${outputFormat.extension.uppercase()}...")
                        } else {
                            Text("Export ${outputFormat.label}", fontWeight = FontWeight.SemiBold)
                        }
                    }
                }
            }

            // Export Result + Real Playback Preview
            lastResult?.let { res ->
                item {
                    GlassCard(
                        shape = RoundedCornerShape(22.dp),
                        strong = true,
                        elevation = 8.dp,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.35f))
                                .padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Text("Audio Ready (${res.format.label})", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                            Text(
                                "Duration: ${AudioEditorEngine.formatDurationMs(res.durationMs)} · ${formatByteSize(res.originalBytes)} → ${formatByteSize(res.outputBytes)}" +
                                    if (res.reductionPercent > 0) " (${res.reductionPercent}% smaller)" else "",
                                style = MaterialTheme.typography.bodySmall
                            )
                            OutlinedButton(
                                onClick = { if (isPlaying) stopPlayback() else playFilePreview(res.outputFile) },
                                modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
                            ) {
                                Icon(
                                    imageVector = if (isPlaying) Icons.Outlined.Stop else Icons.Outlined.PlayArrow,
                                    contentDescription = null,
                                    modifier = Modifier.size(20.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(if (isPlaying) "Stop Preview" else "Play Preview")
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                OutlinedButton(
                                    onClick = { onShareFile(res.outputFile, res.format.mimeType, res.outputFile.name) },
                                    modifier = Modifier.weight(1f).heightIn(min = 48.dp)
                                ) {
                                    Icon(Icons.Outlined.Share, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("Share")
                                }
                                Button(
                                    onClick = { onSaveFile(res.outputFile, res.outputFile.name, res.format.mimeType) },
                                    modifier = Modifier.weight(1f).heightIn(min = 48.dp)
                                ) {
                                    Icon(Icons.Outlined.Download, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("Save")
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
