package com.example.imaging

import android.graphics.Bitmap
import com.example.model.CropQuad
import com.example.model.NormPoint
import kotlin.math.abs
import kotlin.math.acos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt

/**
 * Result of document boundary detection with a normalized confidence score [0f..1f].
 */
data class QuadDetection(
    val quad: CropQuad,
    val confidence: Float
)

/**
 * Pure-Kotlin on-device document edge and quadrilateral detector.
 *
 * Upgraded multi-cue pipeline:
 * 1. Bright foreground region (paper/receipt on darker desk) via Otsu + hole-safe connected components.
 * 2. Dark/colored foreground region (ID cards, colored covers on bright desk).
 * 3. Strong Sobel gradient edge projection with noise rejection (requires multi-pixel edges).
 * 4. Strict geometric scoring: convexity, rectangularity (fill ratio vs bounding quad),
 *    corner angle sanity (48°..132°), opposite-edge symmetry, and minimum area.
 */
object EdgeDetector {

    /**
     * Detects a page quadrilateral from a Bitmap. Returns null if no clear rectangular boundary is found.
     */
    fun detectFromBitmap(bitmap: Bitmap, maxSide: Int = 280): CropQuad? =
        detectFromBitmapWithConfidence(bitmap, maxSide)?.quad

    /**
     * Detects a page quadrilateral and confidence score from a Bitmap.
     */
    fun detectFromBitmapWithConfidence(bitmap: Bitmap, maxSide: Int = 280): QuadDetection? {
        val srcW = bitmap.width
        val srcH = bitmap.height
        if (srcW < 40 || srcH < 40) return null

        val scale = min(1f, maxSide.toFloat() / max(srcW, srcH).toFloat())
        val w = (srcW * scale).toInt().coerceAtLeast(36)
        val h = (srcH * scale).toInt().coerceAtLeast(36)

        val scaled = if (scale < 0.999f) {
            Bitmap.createScaledBitmap(bitmap, w, h, true)
        } else {
            bitmap
        }

        val pixels = IntArray(w * h)
        scaled.getPixels(pixels, 0, w, 0, 0, w, h)
        if (scaled !== bitmap) scaled.recycle()

        val gray = IntArray(w * h)
        for (i in pixels.indices) {
            val c = pixels[i]
            val r = (c shr 16) and 0xFF
            val g = (c shr 8) and 0xFF
            val b = c and 0xFF
            gray[i] = (r * 77 + g * 150 + b * 29) shr 8
        }

        return detectFromGrayscaleWithConfidence(gray, w, h)
    }

    /**
     * Detects a page quadrilateral from a grayscale buffer (0..255).
     */
    fun detectFromGrayscale(rawGray: IntArray, w: Int, h: Int): CropQuad? =
        detectFromGrayscaleWithConfidence(rawGray, w, h)?.quad

    /**
     * Detects a document quadrilateral with confidence scoring from a grayscale buffer.
     * Evaluates bright foreground, dark/colored foreground, and strong edge contour candidates,
     * selecting the highest-scoring true rectangle.
     */
    fun detectFromGrayscaleWithConfidence(rawGray: IntArray, w: Int, h: Int): QuadDetection? {
        if (w < 36 || h < 36 || rawGray.size < w * h) return null

        val blurred = boxBlur3x3(rawGray, w, h)
        val grad = sobelMagnitude(blurred, w, h)

        val stats = contrastStats(blurred, w * h)
        if (stats.p85 - stats.p15 < 24) return null

        val threshold = otsuThreshold(blurred, w * h).coerceIn(50, 225)
        val candidates = ArrayList<QuadDetection>(3)

        // Cue 1: Bright document (paper, white card, receipt) on darker surface
        detectFromPolarityRegion(blurred, grad, w, h, threshold, brightForeground = true)?.let {
            candidates.add(it)
        }

        // Cue 2: Darker/colored card or certificate on bright/white desk
        detectFromPolarityRegion(blurred, grad, w, h, threshold, brightForeground = false)?.let {
            candidates.add(it)
        }

        // Cue 3: Multi-pixel confirmed gradient contour (helps when lighting creates glare/shadows)
        detectFromGradientContour(grad, w, h)?.let {
            candidates.add(it)
        }

        val best = candidates.maxByOrNull { it.confidence } ?: return null
        return if (best.confidence >= 0.42f) best else null
    }

    private data class ContrastStats(val p15: Int, val p85: Int)

    private fun contrastStats(gray: IntArray, length: Int): ContrastStats {
        val sampleCount = min(length, 2400)
        val step = max(1, length / sampleCount)
        val sample = IntArray(sampleCount)
        for (i in 0 until sampleCount) {
            sample[i] = gray[(i * step).coerceAtMost(length - 1)]
        }
        sample.sort()
        return ContrastStats(
            p15 = sample[(sampleCount * 0.15f).toInt()],
            p85 = sample[(sampleCount * 0.85f).toInt()]
        )
    }

    private fun boxBlur3x3(src: IntArray, w: Int, h: Int): IntArray {
        val size = w * h
        val dst = IntArray(size)
        for (y in 0 until h) {
            val y0 = (y - 1).coerceAtLeast(0)
            val y1 = (y + 1).coerceAtMost(h - 1)
            for (x in 0 until w) {
                val x0 = (x - 1).coerceAtLeast(0)
                val x1 = (x + 1).coerceAtMost(w - 1)
                var sum = 0
                var count = 0
                for (ny in y0..y1) {
                    val row = ny * w
                    for (nx in x0..x1) {
                        sum += src[row + nx]
                        count++
                    }
                }
                dst[y * w + x] = sum / count
            }
        }
        return dst
    }

    private fun sobelMagnitude(gray: IntArray, w: Int, h: Int): IntArray {
        val mag = IntArray(w * h)
        for (y in 1 until h - 1) {
            val rowPrev = (y - 1) * w
            val rowCurr = y * w
            val rowNext = (y + 1) * w
            for (x in 1 until w - 1) {
                val gx = -gray[rowPrev + x - 1] + gray[rowPrev + x + 1] -
                    2 * gray[rowCurr + x - 1] + 2 * gray[rowCurr + x + 1] -
                    gray[rowNext + x - 1] + gray[rowNext + x + 1]
                val gy = -gray[rowPrev + x - 1] - 2 * gray[rowPrev + x] - gray[rowPrev + x + 1] +
                    gray[rowNext + x - 1] + 2 * gray[rowNext + x] + gray[rowNext + x + 1]
                mag[rowCurr + x] = min(255, sqrt((gx * gx + gy * gy).toFloat()).toInt())
            }
        }
        return mag
    }

    private fun otsuThreshold(data: IntArray, length: Int): Int {
        val hist = IntArray(256)
        for (i in 0 until length) {
            hist[data[i].coerceIn(0, 255)]++
        }
        val total = length.toFloat()
        var sumAll = 0f
        for (i in 0..255) sumAll += i * hist[i]

        var sumB = 0f
        var wB = 0f
        var maxVar = -1f
        var bestT = 128

        for (t in 0..255) {
            wB += hist[t]
            if (wB <= 0f) continue
            val wF = total - wB
            if (wF <= 0f) break
            sumB += t * hist[t]
            val mB = sumB / wB
            val mF = (sumAll - sumB) / wF
            val between = wB * wF * (mB - mF) * (mB - mF)
            if (between > maxVar) {
                maxVar = between
                bestT = t
            }
        }
        return bestT
    }

    private fun detectFromPolarityRegion(
        gray: IntArray,
        grad: IntArray,
        w: Int,
        h: Int,
        threshold: Int,
        brightForeground: Boolean
    ): QuadDetection? {
        val total = w * h
        val mask = BooleanArray(total)
        var fgCount = 0
        for (i in 0 until total) {
            val fg = if (brightForeground) gray[i] >= threshold else gray[i] < threshold
            mask[i] = fg
            if (fg) fgCount++
        }
        val ratio = fgCount.toFloat() / total.toFloat()
        if (ratio < 0.08f || ratio > 0.88f) return null

        // Light morphological close (dilate then erode) to avoid text/photos splitting the sheet,
        // wait: simple 1px erode removes thin noise bridges connecting the card to the background edge.
        val cleaned = BooleanArray(total)
        for (y in 1 until h - 1) {
            val row = y * w
            for (x in 1 until w - 1) {
                val idx = row + x
                if (mask[idx] && mask[idx - 1] && mask[idx + 1] && mask[idx - w] && mask[idx + w]) {
                    cleaned[idx] = true
                }
            }
        }

        // Evaluate top connected components rather than assuming the largest blob is always the page.
        val visited = BooleanArray(total)
        val queue = IntArray(total)
        val minComp = (total * 0.09f).toInt()
        val maxComp = (total * 0.90f).toInt()
        val invW = 1f / (w - 1).coerceAtLeast(1)
        val invH = 1f / (h - 1).coerceAtLeast(1)

        var bestDetection: QuadDetection? = null

        for (y in 1 until h - 1) {
            for (x in 1 until w - 1) {
                val start = y * w + x
                if (!cleaned[start] || visited[start]) continue
                var head = 0
                var tail = 0
                var borderTouches = 0
                queue[tail++] = start
                visited[start] = true
                while (head < tail) {
                    val cur = queue[head++]
                    val cy = cur / w
                    val cx = cur % w
                    if (cx <= 1 || cx >= w - 2 || cy <= 1 || cy >= h - 2) borderTouches++
                    if (cx > 0) {
                        val n = cur - 1
                        if (cleaned[n] && !visited[n]) { visited[n] = true; queue[tail++] = n }
                    }
                    if (cx < w - 1) {
                        val n = cur + 1
                        if (cleaned[n] && !visited[n]) { visited[n] = true; queue[tail++] = n }
                    }
                    if (cy > 0) {
                        val n = cur - w
                        if (cleaned[n] && !visited[n]) { visited[n] = true; queue[tail++] = n }
                    }
                    if (cy < h - 1) {
                        val n = cur + w
                        if (cleaned[n] && !visited[n]) { visited[n] = true; queue[tail++] = n }
                    }
                }
                if (tail < minComp || tail > maxComp) continue

                val borderPenalty = borderTouches.toFloat() / max(1, (w + h))
                // Skip full-background regions touching most of the image frame
                if (borderPenalty > 0.72f) continue

                val compMask = BooleanArray(total)
                for (i in 0 until tail) compMask[queue[i]] = true

                val boundary = ArrayList<NormPoint>()
                for (i in 0 until tail) {
                    val idx = queue[i]
                    val cy = idx / w
                    val cx = idx % w
                    val isEdge = cx == 0 || cx == w - 1 || cy == 0 || cy == h - 1 ||
                        !compMask[idx - 1] || !compMask[idx + 1] || !compMask[idx - w] || !compMask[idx + w]
                    if (isEdge) boundary.add(NormPoint(cx * invW, cy * invH))
                }
                if (boundary.size < 20) continue

                val hull = convexHull(boundary)
                val quad = approxFourCorners(hull) ?: continue
                if (!isGoodDocumentQuad(quad)) continue

                val quadAreaFrac = quad.area().coerceAtLeast(0.01f)
                val compAreaFrac = tail.toFloat() / total.toFloat()
                // Rectangularity: real documents fill most of their enclosing quad
                val fillRatio = (compAreaFrac / quadAreaFrac).coerceIn(0f, 1.2f)
                if (fillRatio < 0.62f) continue

                val edgeSupport = measureEdgeSupport(quad, grad, w, h)
                val score = scoreCandidate(quad, fillRatio.coerceAtMost(1f), edgeSupport, borderPenalty)
                if (bestDetection == null || score > bestDetection.confidence) {
                    bestDetection = QuadDetection(quad, score)
                }
            }
        }
        return bestDetection
    }

    private fun detectFromGradientContour(grad: IntArray, w: Int, h: Int): QuadDetection? {
        val threshold = max(44, (otsuThreshold(grad, w * h) * 1.2f).toInt()).coerceAtMost(195)
        val pts = ArrayList<NormPoint>()
        val invW = 1f / (w - 1).coerceAtLeast(1)
        val invH = 1f / (h - 1).coerceAtLeast(1)
        val borderX = max(3, w / 32)
        val borderY = max(3, h / 32)

        // Require 2 consecutive edge pixels to reject isolated texture speckles
        for (y in borderY until h - borderY step 2) {
            val row = y * w
            for (x in borderX until w / 2 - 1) {
                if (grad[row + x] >= threshold && grad[row + x + 1] >= threshold * 0.75f) {
                    pts.add(NormPoint(x * invW, y * invH))
                    break
                }
            }
            for (x in w - borderX - 1 downTo w / 2 + 1) {
                if (grad[row + x] >= threshold && grad[row + x - 1] >= threshold * 0.75f) {
                    pts.add(NormPoint(x * invW, y * invH))
                    break
                }
            }
        }
        for (x in borderX until w - borderX step 2) {
            for (y in borderY until h / 2 - 1) {
                if (grad[y * w + x] >= threshold && grad[(y + 1) * w + x] >= threshold * 0.75f) {
                    pts.add(NormPoint(x * invW, y * invH))
                    break
                }
            }
            for (y in h - borderY - 1 downTo h / 2 + 1) {
                if (grad[y * w + x] >= threshold && grad[(y - 1) * w + x] >= threshold * 0.75f) {
                    pts.add(NormPoint(x * invW, y * invH))
                    break
                }
            }
        }

        if (pts.size < 24) return null
        val hull = convexHull(pts)
        val quad = approxFourCorners(hull) ?: return null
        if (!isGoodDocumentQuad(quad)) return null

        val edgeSupport = measureEdgeSupport(quad, grad, w, h)
        if (edgeSupport < 0.30f) return null
        val score = scoreCandidate(quad, fillRatio = 0.85f, edgeSupport = edgeSupport, borderPenalty = 0.1f) * 0.92f
        return QuadDetection(quad, score)
    }

    /**
     * Measures the fraction of points along the 4 quad edges that actually sit on strong gradients.
     */
    private fun measureEdgeSupport(quad: CropQuad, grad: IntArray, w: Int, h: Int): Float {
        val corners = listOf(quad.topLeft, quad.topRight, quad.bottomRight, quad.bottomLeft)
        val samplesPerEdge = 18
        val strongThr = 28
        var hits = 0
        var total = 0
        for (e in 0..3) {
            val a = corners[e]
            val b = corners[(e + 1) % 4]
            for (s in 1 until samplesPerEdge) {
                val t = s.toFloat() / samplesPerEdge
                val px = ((a.x + (b.x - a.x) * t) * (w - 1)).toInt().coerceIn(2, w - 3)
                val py = ((a.y + (b.y - a.y) * t) * (h - 1)).toInt().coerceIn(2, h - 3)
                var maxG = 0
                for (dy in -2..2) {
                    val row = (py + dy) * w
                    for (dx in -2..2) {
                        val g = grad[row + px + dx]
                        if (g > maxG) maxG = g
                    }
                }
                if (maxG >= strongThr) hits++
                total++
            }
        }
        return if (total > 0) hits.toFloat() / total else 0f
    }

    private fun scoreCandidate(
        quad: CropQuad,
        fillRatio: Float,
        edgeSupport: Float,
        borderPenalty: Float
    ): Float {
        val area = quad.area().coerceIn(0f, 1f)
        // Sweet spot for framed documents: 20%..80% of frame area
        val areaScore = when {
            area < 0.10f -> 0f
            area < 0.22f -> (area - 0.10f) / 0.12f
            area <= 0.84f -> 1f
            else -> ((0.96f - area) / 0.12f).coerceIn(0.2f, 1f)
        }
        val angleScore = cornerAngleRegularity(quad)
        val symmetryScore = oppositeEdgeSymmetry(quad)
        val raw = fillRatio * 0.26f + edgeSupport * 0.30f + areaScore * 0.18f + angleScore * 0.16f + symmetryScore * 0.10f
        return (raw - borderPenalty * 0.25f).coerceIn(0f, 1f)
    }

    private fun cornerAngleRegularity(quad: CropQuad): Float {
        val pts = quad.asList()
        var maxDeviation = 0f
        for (i in 0..3) {
            val prev = pts[(i + 3) % 4]
            val curr = pts[i]
            val next = pts[(i + 1) % 4]
            val v1x = prev.x - curr.x; val v1y = prev.y - curr.y
            val v2x = next.x - curr.x; val v2y = next.y - curr.y
            val denom = (hypot(v1x, v1y) * hypot(v2x, v2y)).coerceAtLeast(1e-5f)
            val cosA = ((v1x * v2x + v1y * v2y) / denom).coerceIn(-1f, 1f)
            val deg = Math.toDegrees(acos(cosA.toDouble())).toFloat()
            maxDeviation = max(maxDeviation, abs(deg - 90f))
        }
        return (1f - (maxDeviation / 50f)).coerceIn(0f, 1f)
    }

    private fun oppositeEdgeSymmetry(quad: CropQuad): Float {
        val top = quad.topLeft.distanceTo(quad.topRight)
        val bot = quad.bottomLeft.distanceTo(quad.bottomRight)
        val left = quad.topLeft.distanceTo(quad.bottomLeft)
        val right = quad.topRight.distanceTo(quad.bottomRight)
        val wRatio = min(top, bot) / max(0.01f, max(top, bot))
        val hRatio = min(left, right) / max(0.01f, max(left, right))
        return ((wRatio + hRatio) * 0.5f).coerceIn(0f, 1f)
    }

    private fun convexHull(points: List<NormPoint>): List<NormPoint> {
        if (points.size <= 3) return points
        val sorted = points.sortedWith(compareBy({ it.x }, { it.y }))
        val lower = ArrayList<NormPoint>()
        for (p in sorted) {
            while (lower.size >= 2 && cross(lower[lower.size - 2], lower[lower.size - 1], p) <= 0f) {
                lower.removeAt(lower.lastIndex)
            }
            lower.add(p)
        }
        val upper = ArrayList<NormPoint>()
        for (i in sorted.lastIndex downTo 0) {
            val p = sorted[i]
            while (upper.size >= 2 && cross(upper[upper.size - 2], upper[upper.size - 1], p) <= 0f) {
                upper.removeAt(upper.lastIndex)
            }
            upper.add(p)
        }
        lower.removeAt(lower.lastIndex)
        upper.removeAt(upper.lastIndex)
        return lower + upper
    }

    private fun approxFourCorners(hullInput: List<NormPoint>): CropQuad? {
        if (hullInput.size < 4) return null
        val hull = if (hullInput.size > 48) {
            val step = hullInput.size / 48f
            List(48) { i -> hullInput[(i * step).toInt().coerceAtMost(hullInput.lastIndex)] }
        } else {
            hullInput
        }
        val n = hull.size

        var i0 = 0; var i1 = 0; var i2 = 0; var i3 = 0
        var minSum = Float.MAX_VALUE; var maxSum = -Float.MAX_VALUE
        var minDiff = Float.MAX_VALUE; var maxDiff = -Float.MAX_VALUE
        for (i in 0 until n) {
            val p = hull[i]
            val s = p.x + p.y
            val d = p.x - p.y
            if (s < minSum) { minSum = s; i0 = i }
            if (d > maxDiff) { maxDiff = d; i1 = i }
            if (s > maxSum) { maxSum = s; i2 = i }
            if (d < minDiff) { minDiff = d; i3 = i }
        }

        val indices = intArrayOf(i0, i1, i2, i3)
        if (indices.toSet().size < 4) {
            indices[0] = 0; indices[1] = n / 4; indices[2] = n / 2; indices[3] = (3 * n) / 4
        }

        var bestArea = quadArea(hull[indices[0]], hull[indices[1]], hull[indices[2]], hull[indices[3]])
        repeat(6) {
            var improved = false
            for (k in 0..3) {
                var bestIdx = indices[k]
                for (cand in 0 until n) {
                    if (cand == indices[(k + 1) % 4] || cand == indices[(k + 2) % 4] || cand == indices[(k + 3) % 4]) continue
                    val old = indices[k]
                    indices[k] = cand
                    val area = quadArea(hull[indices[0]], hull[indices[1]], hull[indices[2]], hull[indices[3]])
                    if (area > bestArea + 1e-6f) {
                        bestArea = area
                        bestIdx = cand
                        improved = true
                    }
                    indices[k] = old
                }
                indices[k] = bestIdx
            }
            if (!improved) return@repeat
        }

        return CropQuad.orderPoints(listOf(hull[indices[0]], hull[indices[1]], hull[indices[2]], hull[indices[3]]))
    }

    internal fun isGoodDocumentQuad(quad: CropQuad): Boolean {
        if (!quad.isValidConvex(minArea = 0.09f)) return false
        val area = quad.area()
        if (area < 0.09f || area > 0.94f) return false

        val top = quad.topLeft.distanceTo(quad.topRight)
        val bot = quad.bottomLeft.distanceTo(quad.bottomRight)
        val left = quad.topLeft.distanceTo(quad.bottomLeft)
        val right = quad.topRight.distanceTo(quad.bottomRight)
        val minEdge = min(min(top, bot), min(left, right))
        if (minEdge < 0.16f) return false

        // Reject wildly asymmetrical trapezoids/triangles
        val wRatio = min(top, bot) / max(0.01f, max(top, bot))
        val hRatio = min(left, right) / max(0.01f, max(left, right))
        if (wRatio < 0.45f || hRatio < 0.45f) return false

        // Check corner angles stay reasonably rectangular (48°..132°)
        val pts = quad.asList()
        for (i in 0..3) {
            val prev = pts[(i + 3) % 4]
            val curr = pts[i]
            val next = pts[(i + 1) % 4]
            val v1x = prev.x - curr.x; val v1y = prev.y - curr.y
            val v2x = next.x - curr.x; val v2y = next.y - curr.y
            val denom = (hypot(v1x, v1y) * hypot(v2x, v2y)).coerceAtLeast(1e-5f)
            val cosA = ((v1x * v2x + v1y * v2y) / denom).coerceIn(-1f, 1f)
            val deg = Math.toDegrees(acos(cosA.toDouble()))
            if (deg < 48.0 || deg > 132.0) return false
        }

        val avgW = (top + bot) * 0.5f
        val avgH = (left + right) * 0.5f
        val aspect = max(avgW, avgH) / max(0.01f, min(avgW, avgH))
        return aspect <= 3.0f
    }

    private fun quadArea(a: NormPoint, b: NormPoint, c: NormPoint, d: NormPoint): Float = abs(
        (a.x * b.y - b.x * a.y) +
            (b.x * c.y - c.x * b.y) +
            (c.x * d.y - d.x * c.y) +
            (d.x * a.y - a.x * d.y)
    ) * 0.5f

    private fun cross(o: NormPoint, a: NormPoint, b: NormPoint): Float =
        (a.x - o.x) * (b.y - o.y) - (a.y - o.y) * (b.x - o.x)
}
