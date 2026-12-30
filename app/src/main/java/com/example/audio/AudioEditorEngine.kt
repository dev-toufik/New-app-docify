package com.example.audio

import android.content.Context
import android.media.MediaCodec
import android.media.MediaCodecInfo
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaMuxer
import android.net.Uri
import android.provider.OpenableColumns
import com.example.model.AudioOutputFormat
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.tanh

/**
 * Decoded interleaved 16-bit PCM audio representation for editing, waveform preview, and export.
 * Strictly audio-only (no video decoding, editing, or video output).
 */
data class PcmAudioData(
    val samples: ShortArray,
    val sampleRate: Int,
    val channels: Int
) {
    val frameCount: Int get() = if (channels > 0) samples.size / channels else 0
    val durationMs: Long get() = if (sampleRate > 0) (frameCount * 1000L) / sampleRate else 0L

    fun computeWaveformPeaks(bars: Int = 100): FloatArray {
        val count = bars.coerceIn(16, 240)
        if (samples.isEmpty() || channels <= 0) return FloatArray(count)
        val totalFrames = frameCount.coerceAtLeast(1)
        val framesPerBar = max(1, totalFrames / count)
        val peaks = FloatArray(count)
        var maxPeak = 0.001f
        for (b in 0 until count) {
            val startFrame = (b.toLong() * totalFrames / count).toInt()
            val endFrame = min(totalFrames, startFrame + framesPerBar)
            var peak = 0f
            val step = max(1, (endFrame - startFrame) / 120)
            var f = startFrame
            while (f < endFrame) {
                var sum = 0f
                for (c in 0 until channels) {
                    val idx = f * channels + c
                    if (idx < samples.size) sum += abs(samples[idx] / 32768f)
                }
                val avg = sum / channels
                if (avg > peak) peak = avg
                f += step
            }
            peaks[b] = peak
            if (peak > maxPeak) maxPeak = peak
        }
        return FloatArray(count) { i -> (peaks[i] / maxPeak).coerceIn(0.06f, 1f) }
    }
}

data class AudioTrackInfo(
    val uri: Uri,
    val displayName: String,
    val sizeBytes: Long,
    val durationMs: Long,
    val sampleRate: Int,
    val channels: Int,
    val pcm: PcmAudioData,
    val peaks: FloatArray
)

data class AudioProcessResult(
    val outputFile: File,
    val originalBytes: Long,
    val outputBytes: Long,
    val durationMs: Long,
    val format: AudioOutputFormat
) {
    val reductionPercent: Int
        get() = if (originalBytes <= 0L) 0
        else (((originalBytes - outputBytes) * 100.0) / originalBytes).roundToInt()
}

object AudioEditorEngine {

    private const val DEFAULT_TARGET_RATE = 44100

    fun formatDurationMs(ms: Long): String {
        val totalSec = (ms / 1000L).coerceAtLeast(0L)
        val mins = totalSec / 60L
        val secs = totalSec % 60L
        return String.format(java.util.Locale.US, "%d:%02d", mins, secs)
    }

    /**
     * Pure-Kotlin trim by normalized fractions [0f..1f] or millisecond range.
     */
    fun trimPcm(src: PcmAudioData, startMs: Long, endMs: Long): PcmAudioData {
        val totalFrames = src.frameCount
        if (totalFrames == 0 || src.sampleRate <= 0 || src.channels <= 0) return src
        val sFrame = ((startMs.coerceAtLeast(0L) * src.sampleRate) / 1000L).toInt().coerceIn(0, totalFrames - 1)
        val eFrame = ((endMs.coerceAtLeast(startMs + 50L) * src.sampleRate) / 1000L).toInt().coerceIn(sFrame + 1, totalFrames)
        val startIdx = sFrame * src.channels
        val endIdx = min(src.samples.size, eFrame * src.channels)
        return src.copy(samples = src.samples.copyOfRange(startIdx, endIdx))
    }

    /**
     * Pure-Kotlin gain adjustment with gentle soft clipping plus smooth linear fade-in / fade-out.
     */
    fun applyVolumeAndFades(
        src: PcmAudioData,
        volume: Float = 1f,
        fadeInMs: Long = 0L,
        fadeOutMs: Long = 0L
    ): PcmAudioData {
        val ch = src.channels.coerceAtLeast(1)
        val totalFrames = src.frameCount
        if (totalFrames == 0) return src

        val gain = volume.coerceIn(0f, 2.5f)
        val fadeInFrames = ((fadeInMs.coerceAtLeast(0L) * src.sampleRate) / 1000L).toInt().coerceIn(0, totalFrames)
        val fadeOutFrames = ((fadeOutMs.coerceAtLeast(0L) * src.sampleRate) / 1000L).toInt().coerceIn(0, totalFrames)
        val out = ShortArray(src.samples.size)

        for (f in 0 until totalFrames) {
            var env = gain
            if (fadeInFrames > 0 && f < fadeInFrames) {
                env *= (f.toFloat() / fadeInFrames)
            }
            val fromEnd = totalFrames - 1 - f
            if (fadeOutFrames > 0 && fromEnd < fadeOutFrames) {
                env *= (fromEnd.toFloat() / fadeOutFrames)
            }
            for (c in 0 until ch) {
                val idx = f * ch + c
                val x = (src.samples[idx] / 32768f) * env
                val limited = if (abs(x) > 0.9f) tanh(x.toDouble()).toFloat() else x
                out[idx] = (limited * 32767f).roundToInt().coerceIn(-32768, 32767).toShort()
            }
        }
        return src.copy(samples = out)
    }

    /**
     * Merges multiple PCM clips sequentially, matching the first clip's sample rate & channel count.
     */
    fun mergePcm(clips: List<PcmAudioData>): PcmAudioData {
        require(clips.isNotEmpty()) { "At least one audio clip is required" }
        if (clips.size == 1) return clips.first()
        val targetRate = clips.first().sampleRate
        val targetChannels = clips.first().channels
        val converted = clips.map { resampleAndMatchChannels(it, targetRate, targetChannels) }
        val totalLen = converted.sumOf { it.samples.size }
        val merged = ShortArray(totalLen)
        var offset = 0
        for (clip in converted) {
            System.arraycopy(clip.samples, 0, merged, offset, clip.samples.size)
            offset += clip.samples.size
        }
        return PcmAudioData(merged, targetRate, targetChannels)
    }

    private fun resampleAndMatchChannels(src: PcmAudioData, targetRate: Int, targetChannels: Int): PcmAudioData {
        val chOut = targetChannels.coerceIn(1, 2)
        val chIn = src.channels.coerceIn(1, 2)
        if (src.sampleRate == targetRate && chIn == chOut) return src

        val srcFrames = src.frameCount
        if (srcFrames == 0) return PcmAudioData(ShortArray(0), targetRate, chOut)
        val dstFrames = ((srcFrames.toLong() * targetRate) / src.sampleRate.coerceAtLeast(1)).toInt().coerceAtLeast(1)
        val out = ShortArray(dstFrames * chOut)

        for (df in 0 until dstFrames) {
            val pos = (df.toDouble() * (srcFrames - 1)) / max(1, dstFrames - 1)
            val i0 = pos.toInt().coerceIn(0, srcFrames - 1)
            val i1 = min(srcFrames - 1, i0 + 1)
            val frac = (pos - i0).toFloat()

            for (c in 0 until chOut) {
                val sample0: Int = when {
                    chIn == chOut -> src.samples[i0 * chIn + c].toInt()
                    chIn == 1 && chOut == 2 -> src.samples[i0].toInt()
                    else -> ((src.samples[i0 * 2].toInt() + src.samples[i0 * 2 + 1].toInt()) / 2)
                }
                val sample1: Int = when {
                    chIn == chOut -> src.samples[i1 * chIn + c].toInt()
                    chIn == 1 && chOut == 2 -> src.samples[i1].toInt()
                    else -> ((src.samples[i1 * 2].toInt() + src.samples[i1 * 2 + 1].toInt()) / 2)
                }
                val interp = sample0 + (sample1 - sample0) * frac
                out[df * chOut + c] = interp.roundToInt().coerceIn(-32768, 32767).toShort()
            }
        }
        return PcmAudioData(out, targetRate, chOut)
    }

    /**
     * Pure-Kotlin 16-bit PCM WAV encoder (useful for export & JVM unit tests).
     */
    fun encodeWavBytes(pcm: PcmAudioData): ByteArray {
        val dataSize = pcm.samples.size * 2
        val totalSize = 44 + dataSize
        val buf = ByteBuffer.allocate(totalSize).order(ByteOrder.LITTLE_ENDIAN)
        buf.put("RIFF".toByteArray(Charsets.US_ASCII))
        buf.putInt(36 + dataSize)
        buf.put("WAVE".toByteArray(Charsets.US_ASCII))
        buf.put("fmt ".toByteArray(Charsets.US_ASCII))
        buf.putInt(16) // PCM chunk size
        buf.putShort(1) // AudioFormat 1 = PCM
        buf.putShort(pcm.channels.toShort())
        buf.putInt(pcm.sampleRate)
        buf.putInt(pcm.sampleRate * pcm.channels * 2) // byteRate
        buf.putShort((pcm.channels * 2).toShort()) // blockAlign
        buf.putShort(16) // bitsPerSample
        buf.put("data".toByteArray(Charsets.US_ASCII))
        buf.putInt(dataSize)
        for (s in pcm.samples) buf.putShort(s)
        return buf.array()
    }

    fun writeWavFile(pcm: PcmAudioData, outFile: File): Boolean = runCatching {
        outFile.parentFile?.mkdirs()
        FileOutputStream(outFile).use { it.write(encodeWavBytes(pcm)) }
        outFile.exists() && outFile.length() > 44L
    }.getOrDefault(false)

    /**
     * Pure-Kotlin 16-bit PCM WAV decoder (supports standard RIFF/WAVE PCM files).
     */
    fun decodeWavBytes(bytes: ByteArray): PcmAudioData? {
        if (bytes.size < 44) return null
        val buf = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN)
        val riff = ByteArray(4).also { buf.get(it) }.toString(Charsets.US_ASCII)
        if (riff != "RIFF") return null
        buf.int // chunk size
        val wave = ByteArray(4).also { buf.get(it) }.toString(Charsets.US_ASCII)
        if (wave != "WAVE") return null

        var sampleRate = DEFAULT_TARGET_RATE
        var channels = 1
        var bitsPerSample = 16
        var audioFormat = 1
        var dataOffset = -1
        var dataSize = 0

        while (buf.remaining() >= 8) {
            val id = ByteArray(4).also { buf.get(it) }.toString(Charsets.US_ASCII)
            val chunkSize = buf.int
            val nextPos = (buf.position() + chunkSize + (chunkSize and 1)).coerceAtMost(bytes.size)
            when (id) {
                "fmt " -> {
                    if (chunkSize >= 16 && buf.remaining() >= 16) {
                        audioFormat = buf.short.toInt() and 0xFFFF
                        channels = (buf.short.toInt() and 0xFFFF).coerceIn(1, 2)
                        sampleRate = buf.int.coerceAtLeast(8000)
                        buf.int // byteRate
                        buf.short // blockAlign
                        bitsPerSample = buf.short.toInt() and 0xFFFF
                    }
                }
                "data" -> {
                    dataOffset = buf.position()
                    dataSize = chunkSize.coerceAtMost(bytes.size - dataOffset)
                    break
                }
            }
            buf.position(nextPos)
        }

        if (audioFormat != 1 || bitsPerSample != 16 || dataOffset < 0 || dataSize <= 0) return null
        val sampleCount = dataSize / 2
        val samples = ShortArray(sampleCount)
        buf.position(dataOffset)
        for (i in 0 until sampleCount) {
            samples[i] = buf.short
        }
        return PcmAudioData(samples, sampleRate, channels)
    }

    /**
     * Loads and decodes an audio URI (MP3, WAV, AAC, M4A, FLAC, OGG) into PCM memory.
     * Strictly ignores any non-audio track. Caps duration at 180s to avoid OOM on handhelds.
     */
    suspend fun loadAudioTrack(
        context: Context,
        uri: Uri,
        maxDurationSec: Int = 180
    ): AudioTrackInfo? = withContext(Dispatchers.IO) {
        val (name, size) = queryDisplayNameAndSize(context, uri)
        val pcm = decodeAudioToPcm(context, uri, maxDurationSec) ?: return@withContext null
        AudioTrackInfo(
            uri = uri,
            displayName = name,
            sizeBytes = size,
            durationMs = pcm.durationMs,
            sampleRate = pcm.sampleRate,
            channels = pcm.channels,
            pcm = pcm,
            peaks = pcm.computeWaveformPeaks(100)
        )
    }

    fun queryDisplayNameAndSize(context: Context, uri: Uri): Pair<String, Long> {
        var name = "Audio_Track"
        var size = 0L
        runCatching {
            context.contentResolver.query(
                uri,
                arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE),
                null,
                null,
                null
            )?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val nameIdx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    val sizeIdx = cursor.getColumnIndex(OpenableColumns.SIZE)
                    if (nameIdx >= 0) cursor.getString(nameIdx)?.let { name = it }
                    if (sizeIdx >= 0 && !cursor.isNull(sizeIdx)) size = cursor.getLong(sizeIdx)
                }
            }
        }
        return name to size
    }

    private fun decodeAudioToPcm(context: Context, uri: Uri, maxDurationSec: Int): PcmAudioData? {
        // Fast path for standard 16-bit PCM WAV files
        val ext = queryDisplayNameAndSize(context, uri).first.substringAfterLast('.', "").lowercase()
        if (ext == "wav") {
            val wavBytes = runCatching {
                context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
            }.getOrNull()
            if (wavBytes != null) {
                decodeWavBytes(wavBytes)?.let { return it }
            }
        }

        val extractor = MediaExtractor()
        var codec: MediaCodec? = null
        return try {
            extractor.setDataSource(context, uri, null)
            var audioTrackIndex = -1
            var format: MediaFormat? = null
            for (i in 0 until extractor.trackCount) {
                val trackFormat = extractor.getTrackFormat(i)
                val mime = trackFormat.getString(MediaFormat.KEY_MIME) ?: continue
                if (mime.startsWith("audio/")) {
                    audioTrackIndex = i
                    format = trackFormat
                    break
                }
            }
            if (audioTrackIndex < 0 || format == null) return null

            val mime = format.getString(MediaFormat.KEY_MIME) ?: return null
            extractor.selectTrack(audioTrackIndex)
            var sampleRate = format.getInteger(MediaFormat.KEY_SAMPLE_RATE)
            var channels = format.getInteger(MediaFormat.KEY_CHANNEL_COUNT).coerceIn(1, 2)
            val maxSamples = sampleRate * channels * maxDurationSec

            codec = MediaCodec.createDecoderByType(mime)
            codec.configure(format, null, null, 0)
            codec.start()

            val bufferInfo = MediaCodec.BufferInfo()
            val pcmOut = ByteArrayOutputStream()
            var inputDone = false
            var outputDone = false
            val maxBytes = maxSamples * 2

            while (!outputDone && pcmOut.size() < maxBytes) {
                if (!inputDone) {
                    val inIdx = codec.dequeueInputBuffer(10_000)
                    if (inIdx >= 0) {
                        val inBuf = codec.getInputBuffer(inIdx) ?: continue
                        val read = extractor.readSampleData(inBuf, 0)
                        if (read < 0) {
                            codec.queueInputBuffer(inIdx, 0, 0, 0L, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                            inputDone = true
                        } else {
                            codec.queueInputBuffer(inIdx, 0, read, extractor.sampleTime, 0)
                            extractor.advance()
                        }
                    }
                }

                val outIdx = codec.dequeueOutputBuffer(bufferInfo, 10_000)
                when {
                    outIdx >= 0 -> {
                        val outBuf = codec.getOutputBuffer(outIdx)
                        if (outBuf != null && bufferInfo.size > 0) {
                            val chunk = ByteArray(bufferInfo.size)
                            outBuf.position(bufferInfo.offset)
                            outBuf.limit(bufferInfo.offset + bufferInfo.size)
                            outBuf.get(chunk)
                            val remaining = maxBytes - pcmOut.size()
                            if (remaining > 0) pcmOut.write(chunk, 0, min(chunk.size, remaining))
                        }
                        codec.releaseOutputBuffer(outIdx, false)
                        if ((bufferInfo.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) {
                            outputDone = true
                        }
                    }
                    outIdx == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> {
                        val outFmt = codec.outputFormat
                        if (outFmt.containsKey(MediaFormat.KEY_SAMPLE_RATE)) {
                            sampleRate = outFmt.getInteger(MediaFormat.KEY_SAMPLE_RATE)
                        }
                        if (outFmt.containsKey(MediaFormat.KEY_CHANNEL_COUNT)) {
                            channels = outFmt.getInteger(MediaFormat.KEY_CHANNEL_COUNT).coerceIn(1, 2)
                        }
                    }
                }
            }

            val raw = pcmOut.toByteArray()
            if (raw.size < 4) return null
            val shorts = ShortArray(raw.size / 2)
            ByteBuffer.wrap(raw).order(ByteOrder.LITTLE_ENDIAN).asShortBuffer().get(shorts)
            PcmAudioData(shorts, sampleRate, channels)
        } catch (_: Exception) {
            null
        } finally {
            runCatching { codec?.stop() }
            runCatching { codec?.release() }
            runCatching { extractor.release() }
        }
    }

    /**
     * Full processing + real on-device export pipeline for Audio Editor & Converter/Compressor.
     * Supports M4A (audio-only AAC-LC), AAC (ADTS), and WAV (PCM 16-bit).
     */
    suspend fun processAndExportAudio(
        clips: List<PcmAudioData>,
        originalBytes: Long,
        trimStartMs: Long,
        trimEndMs: Long,
        volume: Float,
        fadeInMs: Long,
        fadeOutMs: Long,
        outputFormat: AudioOutputFormat,
        bitrateBps: Int,
        outFile: File
    ): AudioProcessResult? = withContext(Dispatchers.IO) {
        if (clips.isEmpty()) return@withContext null
        val merged = mergePcm(clips)
        val trimmed = if (clips.size == 1) trimPcm(merged, trimStartMs, trimEndMs) else merged
        val effected = applyVolumeAndFades(trimmed, volume, fadeInMs, fadeOutMs)
        val normalized = if (outputFormat != AudioOutputFormat.WAV) {
            resampleAndMatchChannels(effected, effected.sampleRate.coerceIn(16000, 48000), effected.channels.coerceIn(1, 2))
        } else {
            effected
        }

        outFile.parentFile?.mkdirs()
        val ok = when (outputFormat) {
            AudioOutputFormat.WAV -> writeWavFile(normalized, outFile)
            AudioOutputFormat.AAC -> encodePcmToAacAdts(normalized, outFile, bitrateBps)
            AudioOutputFormat.M4A -> encodePcmToM4a(normalized, outFile, bitrateBps)
        }
        if (!ok || !outFile.exists() || outFile.length() == 0L) return@withContext null
        AudioProcessResult(
            outputFile = outFile,
            originalBytes = originalBytes,
            outputBytes = outFile.length(),
            durationMs = normalized.durationMs,
            format = outputFormat
        )
    }

    private fun encodePcmToAacAdts(pcm: PcmAudioData, outFile: File, bitrateBps: Int): Boolean {
        val sampleRate = pcm.sampleRate
        val channels = pcm.channels.coerceIn(1, 2)
        val format = MediaFormat.createAudioFormat(MediaFormat.MIMETYPE_AUDIO_AAC, sampleRate, channels).apply {
            setInteger(MediaFormat.KEY_AAC_PROFILE, MediaCodecInfo.CodecProfileLevel.AACObjectLC)
            setInteger(MediaFormat.KEY_BIT_RATE, bitrateBps.coerceIn(48_000, 256_000))
            setInteger(MediaFormat.KEY_MAX_INPUT_SIZE, 16384)
        }
        var codec: MediaCodec? = null
        return try {
            codec = MediaCodec.createEncoderByType(MediaFormat.MIMETYPE_AUDIO_AAC)
            codec.configure(format, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
            codec.start()

            FileOutputStream(outFile).use { fos ->
                feedAndDrainEncoder(
                    codec = codec,
                    pcm = pcm,
                    onEncoded = { data, _, _ ->
                        val adtsHeader = buildAdtsHeader(data.size + 7, sampleRate, channels)
                        fos.write(adtsHeader)
                        fos.write(data)
                    }
                )
            }
            outFile.exists() && outFile.length() > 0L
        } catch (_: Exception) {
            false
        } finally {
            runCatching { codec?.stop() }
            runCatching { codec?.release() }
        }
    }

    private fun encodePcmToM4a(pcm: PcmAudioData, outFile: File, bitrateBps: Int): Boolean {
        val sampleRate = pcm.sampleRate
        val channels = pcm.channels.coerceIn(1, 2)
        val format = MediaFormat.createAudioFormat(MediaFormat.MIMETYPE_AUDIO_AAC, sampleRate, channels).apply {
            setInteger(MediaFormat.KEY_AAC_PROFILE, MediaCodecInfo.CodecProfileLevel.AACObjectLC)
            setInteger(MediaFormat.KEY_BIT_RATE, bitrateBps.coerceIn(48_000, 256_000))
            setInteger(MediaFormat.KEY_MAX_INPUT_SIZE, 16384)
        }
        var codec: MediaCodec? = null
        var muxer: MediaMuxer? = null
        var muxerStarted = false
        var trackIndex = -1
        return try {
            codec = MediaCodec.createEncoderByType(MediaFormat.MIMETYPE_AUDIO_AAC)
            codec.configure(format, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
            codec.start()
            muxer = MediaMuxer(outFile.absolutePath, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)

            feedAndDrainEncoder(
                codec = codec,
                pcm = pcm,
                onFormatChanged = { newFormat ->
                    if (!muxerStarted) {
                        trackIndex = muxer.addTrack(newFormat)
                        muxer.start()
                        muxerStarted = true
                    }
                },
                onEncoded = { data, info, _ ->
                    if (muxerStarted && trackIndex >= 0 && (info.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG) == 0) {
                        val buf = ByteBuffer.wrap(data)
                        muxer.writeSampleData(trackIndex, buf, info)
                    }
                }
            )
            outFile.exists() && outFile.length() > 0L
        } catch (_: Exception) {
            false
        } finally {
            if (muxerStarted) runCatching { muxer?.stop() }
            runCatching { muxer?.release() }
            runCatching { codec?.stop() }
            runCatching { codec?.release() }
        }
    }

    private fun feedAndDrainEncoder(
        codec: MediaCodec,
        pcm: PcmAudioData,
        onFormatChanged: (MediaFormat) -> Unit = {},
        onEncoded: (ByteArray, MediaCodec.BufferInfo, ByteBuffer) -> Unit
    ) {
        val rawBytes = ByteArray(pcm.samples.size * 2)
        ByteBuffer.wrap(rawBytes).order(ByteOrder.LITTLE_ENDIAN).asShortBuffer().put(pcm.samples)

        val info = MediaCodec.BufferInfo()
        val bytesPerFrame = pcm.channels * 2
        var offset = 0
        var inputDone = false
        var outputDone = false
        var framesSent = 0L

        while (!outputDone) {
            if (!inputDone) {
                val inIdx = codec.dequeueInputBuffer(10_000)
                if (inIdx >= 0) {
                    val inBuf = codec.getInputBuffer(inIdx) ?: continue
                    inBuf.clear()
                    val remaining = rawBytes.size - offset
                    if (remaining <= 0) {
                        val ptsUs = (framesSent * 1_000_000L) / pcm.sampleRate.coerceAtLeast(1)
                        codec.queueInputBuffer(inIdx, 0, 0, ptsUs, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                        inputDone = true
                    } else {
                        val chunkSize = min(inBuf.capacity(), remaining)
                        inBuf.put(rawBytes, offset, chunkSize)
                        val ptsUs = (framesSent * 1_000_000L) / pcm.sampleRate.coerceAtLeast(1)
                        codec.queueInputBuffer(inIdx, 0, chunkSize, ptsUs, 0)
                        offset += chunkSize
                        framesSent += (chunkSize / bytesPerFrame.coerceAtLeast(1))
                    }
                }
            }

            val outIdx = codec.dequeueOutputBuffer(info, 10_000)
            when {
                outIdx == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> {
                    onFormatChanged(codec.outputFormat)
                }
                outIdx >= 0 -> {
                    val outBuf = codec.getOutputBuffer(outIdx)
                    if (outBuf != null && info.size > 0) {
                        val encoded = ByteArray(info.size)
                        outBuf.position(info.offset)
                        outBuf.limit(info.offset + info.size)
                        outBuf.get(encoded)
                        onEncoded(encoded, info, outBuf)
                    }
                    codec.releaseOutputBuffer(outIdx, false)
                    if ((info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) {
                        outputDone = true
                    }
                }
                outIdx == MediaCodec.INFO_TRY_AGAIN_LATER && inputDone -> {
                    // Continue waiting briefly until EOS drains
                }
            }
        }
    }

    private fun buildAdtsHeader(packetLen: Int, sampleRate: Int, channels: Int): ByteArray {
        val freqIdx = when (sampleRate) {
            96000 -> 0; 88200 -> 1; 64000 -> 2; 48000 -> 3; 44100 -> 4
            32000 -> 5; 24000 -> 6; 22050 -> 7; 16000 -> 8; 12000 -> 9
            11025 -> 10; 8000 -> 11; 7350 -> 12
            else -> 4
        }
        val profile = 2 // AAC-LC
        val chanCfg = channels.coerceIn(1, 2)
        return byteArrayOf(
            0xFF.toByte(),
            0xF9.toByte(),
            (((profile - 1) shl 6) + (freqIdx shl 2) + (chanCfg shr 2)).toByte(),
            (((chanCfg and 3) shl 6) + (packetLen shr 11)).toByte(),
            ((packetLen and 0x7FF) shr 3).toByte(),
            (((packetLen and 7) shl 5) + 0x1F).toByte(),
            0xFC.toByte()
        )
    }

    /** Generates a clean sine wave PCM clip (used for testing DSP pipelines). */
    fun generateSineTestPcm(durationMs: Long = 500L, frequencyHz: Double = 440.0, sampleRate: Int = 16000): PcmAudioData {
        val frames = ((durationMs * sampleRate) / 1000L).toInt().coerceAtLeast(1)
        val out = ShortArray(frames) { i ->
            (sin(2.0 * PI * frequencyHz * i / sampleRate) * 16000.0).roundToInt().toShort()
        }
        return PcmAudioData(out, sampleRate, 1)
    }
}
