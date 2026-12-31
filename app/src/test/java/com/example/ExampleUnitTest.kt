package com.example

import com.example.imaging.DocumentProcessor
import com.example.imaging.EdgeDetector
import com.example.model.CropQuad
import com.example.model.NormPoint
import com.example.model.ScanFilter
import com.example.model.sanitizeFileStem
import com.example.model.sanitizePdfFileName
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

class ExampleUnitTest {

    @Test
    fun cropQuad_validatesConvexAndRejectsSelfIntersecting() {
        val valid = CropQuad.defaultInset(0.1f)
        assertTrue(valid.isValidConvex())

        val bowtie = CropQuad(
            topLeft = NormPoint(0.1f, 0.1f),
            topRight = NormPoint(0.9f, 0.9f),
            bottomRight = NormPoint(0.9f, 0.1f),
            bottomLeft = NormPoint(0.1f, 0.9f)
        )
        assertFalse(bowtie.isValidConvex())
    }

    @Test
    fun cropQuad_ordersArbitraryPointsClockwise() {
        val unordered = listOf(
            NormPoint(0.8f, 0.9f),
            NormPoint(0.1f, 0.2f),
            NormPoint(0.2f, 0.85f),
            NormPoint(0.85f, 0.15f)
        )
        val ordered = CropQuad.orderPoints(unordered)
        assertEquals(0.1f, ordered.topLeft.x, 1e-4f)
        assertEquals(0.85f, ordered.topRight.x, 1e-4f)
        assertEquals(0.8f, ordered.bottomRight.x, 1e-4f)
        assertEquals(0.2f, ordered.bottomLeft.x, 1e-4f)
        assertTrue(ordered.isValidConvex())
    }

    @Test
    fun homography_mapsDestinationCornersExactlyToSourceQuad() {
        val dst = floatArrayOf(0f, 0f, 100f, 0f, 100f, 140f, 0f, 140f)
        val src = floatArrayOf(22f, 18f, 180f, 32f, 195f, 240f, 10f, 225f)
        val h = DocumentProcessor.solveHomography(dst, src)
        assertNotNull(h)
        h!!
        for (i in 0 until 4) {
            val x = dst[i * 2].toDouble()
            val y = dst[i * 2 + 1].toDouble()
            val w = h[6] * x + h[7] * y + 1.0
            val mappedU = (h[0] * x + h[1] * y + h[2]) / w
            val mappedV = (h[3] * x + h[4] * y + h[5]) / w
            assertTrue("Expected u=${src[i * 2]}, got $mappedU", abs(mappedU - src[i * 2]) < 1e-4)
            assertTrue("Expected v=${src[i * 2 + 1]}, got $mappedV", abs(mappedV - src[i * 2 + 1]) < 1e-4)
        }
    }

    @Test
    fun edgeDetector_detectsBrightSheetOnDarkBackground() {
        val w = 100
        val h = 120
        val gray = IntArray(w * h) { 38 }
        for (y in 20..98) {
            for (x in 18..82) {
                gray[y * w + x] = 232
            }
        }
        val quad = EdgeDetector.detectFromGrayscale(gray, w, h)
        assertNotNull("Should detect bright sheet quad", quad)
        quad!!
        assertTrue(quad.isValidConvex(minArea = 0.2f))
        assertTrue(quad.topLeft.x in 0.12f..0.24f)
        assertTrue(quad.topRight.x in 0.76f..0.88f)
        assertTrue(quad.topLeft.y in 0.12f..0.24f)
        assertTrue(quad.bottomRight.y in 0.76f..0.88f)
    }

    @Test
    fun sanitizePdfFileName_removesIllegalCharactersAndAddsExtension() {
        assertEquals("Tax_Receipt_2026.pdf", sanitizePdfFileName("Tax/Receipt:2026"))
        assertEquals("Contract.pdf", sanitizePdfFileName("Contract.pdf"))
        assertEquals("Docify_Scan.pdf", sanitizePdfFileName("   "))
    }

    @Test
    fun sanitizeFileStem_stripsKnownExtensionsAndWhitespace() {
        assertEquals("My_ID_Card", sanitizeFileStem("My ID Card.png"))
        assertEquals("Bundle", sanitizeFileStem("Bundle.zip"))
        assertEquals("Docify_Scan", sanitizeFileStem(""))
    }

    @Test
    fun scanFilter_migratesLegacyV1NamesAndResolvesV2Entries() {
        assertEquals(ScanFilter.ENHANCE, ScanFilter.fromStored("BW_CRISP"))
        assertEquals(ScanFilter.MAGIC_COLOR, ScanFilter.fromStored("ENHANCED_TEXT"))
        assertEquals(ScanFilter.COLOR_ENHANCEMENT, ScanFilter.fromStored("COLOR_BOOST"))
        assertEquals(ScanFilter.COLOR_ENHANCEMENT, ScanFilter.fromStored("COLOR_DOCUMENT"))
        assertEquals(ScanFilter.NO_SHADOW, ScanFilter.fromStored("BACKGROUND_CLEANUP"))
        assertEquals(ScanFilter.BLACK_AND_WHITE, ScanFilter.fromStored("BLACK_AND_WHITE"))
        assertEquals(ScanFilter.MAGIC_COLOR, ScanFilter.fromStored("UNKNOWN_FILTER"))
        assertEquals(12, ScanFilter.entries.size)
    }

    @Test
    fun imageAdjustments_detectsNeutralAndModifiedStates() {
        val neutral = com.example.model.ImageAdjustments()
        assertTrue(neutral.isNeutral())
        assertFalse(neutral.copy(temperature = 0.25f).isNeutral())
        assertFalse(neutral.copy(noiseReduction = 0.3f).isNeutral())
    }

    @Test
    fun imageTools_computesAspectLockedSizesAndSupportedConversions() {
        val (w, h) = com.example.imaging.ImageToolsEngine.computeTargetSize(
            srcW = 2000, srcH = 1000, resizePercent = null, targetWidth = 800, targetHeight = null, keepAspectRatio = true
        )
        assertEquals(800, w)
        assertEquals(400, h)

        val (pw, ph) = com.example.imaging.ImageToolsEngine.computeTargetSize(
            srcW = 1000, srcH = 800, resizePercent = 50, targetWidth = null, targetHeight = null, keepAspectRatio = true
        )
        assertEquals(500, pw)
        assertEquals(400, ph)

        assertTrue("PDF" in com.example.imaging.ImageToolsEngine.supportedConversionsForExtension("jpg"))
        assertTrue("WEBP" in com.example.imaging.ImageToolsEngine.supportedConversionsForExtension("png"))
        assertTrue("JPG ZIP" in com.example.imaging.ImageToolsEngine.supportedConversionsForExtension("pdf"))
        assertTrue("M4A" in com.example.imaging.ImageToolsEngine.supportedConversionsForExtension("wav"))
        assertTrue(com.example.imaging.ImageToolsEngine.supportedConversionsForExtension("unknown").isEmpty())
    }

    @Test
    fun audioEditor_trimsMergesFadesAndRoundTripsWavPcm() {
        val clipA = com.example.audio.AudioEditorEngine.generateSineTestPcm(durationMs = 500L, frequencyHz = 440.0, sampleRate = 16000)
        val clipB = com.example.audio.AudioEditorEngine.generateSineTestPcm(durationMs = 300L, frequencyHz = 880.0, sampleRate = 16000)

        val trimmed = com.example.audio.AudioEditorEngine.trimPcm(clipA, startMs = 100L, endMs = 350L)
        assertTrue(trimmed.durationMs in 240L..260L)

        val merged = com.example.audio.AudioEditorEngine.mergePcm(listOf(clipA, clipB))
        assertTrue(merged.durationMs in 790L..810L)

        val faded = com.example.audio.AudioEditorEngine.applyVolumeAndFades(clipA, volume = 1.2f, fadeInMs = 50L, fadeOutMs = 50L)
        assertEquals(0, faded.samples.first().toInt())
        assertEquals(0, faded.samples.last().toInt())

        val wavBytes = com.example.audio.AudioEditorEngine.encodeWavBytes(clipA)
        val decoded = com.example.audio.AudioEditorEngine.decodeWavBytes(wavBytes)
        assertNotNull(decoded)
        decoded!!
        assertEquals(clipA.sampleRate, decoded.sampleRate)
        assertEquals(clipA.channels, decoded.channels)
        assertEquals(clipA.samples.size, decoded.samples.size)
        assertEquals(clipA.samples[100], decoded.samples[100])

        val peaks = clipA.computeWaveformPeaks(48)
        assertEquals(48, peaks.size)
        assertTrue(peaks.all { it in 0f..1f })
    }
}
