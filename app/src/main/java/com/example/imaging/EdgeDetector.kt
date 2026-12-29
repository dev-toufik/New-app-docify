package com.example.imaging

import android.graphics.Bitmap
import com.example.model.CropQuad
import com.example.model.NormPoint
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt

/**
 * Pure-Kotlin on-device document edge and quadrilateral detector.
 * Works identically on live CameraX Y-plane luminance buffers and still Bitmaps.
 */
object EdgeDetector {

    /**
     * Detects a page quadrilateral from a Bitmap. Returns null if no clear page boundary is found.
     */
    fun detectFromBitmap(bitmap: Bitmap, maxSide: Int = 180): CropQuad? {
        val srcW = bitmap.width
        val srcH = bitmap.height
        if (srcW < 40 || srcH < 40) return null

        val scale = maxSide.toFloat() / max(srcW, srcH).toFloat()
        val w = (srcW * scale).toInt().coerceAtLeast(32)
        val h = (srcH * scale).toInt().coerceAtLeast(32)

        val scaled = if (scale < 1f) {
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

        return detectFromGrayscale(gray, w, h)
    }

    /**
     * Detects a page quadrilateral from a grayscale buffer (0..255).
     * Combines bright-region segmentation and Sobel gradient boundary extraction.
     */
    fun detectFromGrayscale(rawGray: IntArray, w: Int, h: Int): CropQuad? {
        if (w < 32 || h < 32 || rawGray.size < w * h) return null

        val blurred = boxBlur3x3(rawGray, w, h)
        val grad = sobelMagnitude(blurred, w, h)

        val edgeQuad = detectFromBrightRegion(blurred, w, h)
        if (edgeQuad != null && isGoodDocumentQuad(edgeQuad)) {
            return edgeQuad
        }

        val gradQuad = detectFromGradientContour(grad, w, h)
        if (gradQuad != null && isGoodDocumentQuad(gradQuad)) {
            return gradQuad
        }

        return null
    }

    private fun boxBlur3x3(src: IntArray, w: Int, h: Int): IntArray {
        val dst = IntArray(w * h)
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

    /**
     * Computes Otsu threshold separating bright foreground paper from darker desk/background.
     */
    private fun otsuThreshold(data: IntArray): Int {
        val hist = IntArray(256)
        for (v in data) {
            hist[v.coerceIn(0, 255)]++
        }
        val total = data.size.toFloat()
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

    private fun detectFromBrightRegion(gray: IntArray, w: Int, h: Int): CropQuad? {
        // Check if there is meaningful contrast between paper and background.
        val sortedSample = IntArray(min(gray.size, 2500))
        val step = max(1, gray.size / sortedSample.size)
        for (i in sortedSample.indices) {
            sortedSample[i] = gray[(i * step).coerceAtMost(gray.lastIndex)]
        }
        sortedSample.sort()
        val p15 = sortedSample[(sortedSample.size * 0.15f).toInt()]
        val p85 = sortedSample[(sortedSample.size * 0.85f).toInt()]
        if (p85 - p15 < 34) return null

        val threshold = otsuThreshold(gray).coerceIn(60, 220)
        val mask = BooleanArray(w * h)
        var brightCount = 0
        for (i in gray.indices) {
            val b = gray[i] >= threshold
            mask[i] = b
            if (b) brightCount++
        }
        val ratio = brightCount.toFloat() / (w * h).toFloat()
        if (ratio < 0.08f || ratio > 0.90f) return null

        // Erode once (remove small glints/desk edges) using 4-neighbor check.
        val cleaned = BooleanArray(w * h)
        for (y in 1 until h - 1) {
            for (x in 1 until w - 1) {
                val idx = y * w + x
                if (mask[idx] && mask[idx - 1] && mask[idx + 1] && mask[idx - w] && mask[idx + w]) {
                    cleaned[idx] = true
                }
            }
        }

        // Find largest connected component via iterative BFS.
        val visited = BooleanArray(w * h)
        val queue = IntArray(w * h)
        var bestComponent: IntArray? = null
        var bestSize = 0
        val minComp = (w * h * 0.08f).toInt()

        for (y in 1 until h - 1) {
            for (x in 1 until w - 1) {
                val start = y * w + x
                if (!cleaned[start] || visited[start]) continue
                var head = 0
                var tail = 0
                queue[tail++] = start
                visited[start] = true
                while (head < tail) {
                    val cur = queue[head++]
                    val cy = cur / w
                    val cx = cur % w
                    if (cx > 0) {
                        val n = cur - 1
                        if (cleaned[n] && !visited[n]) {
                            visited[n] = true
                            queue[tail++] = n
                        }
                    }
                    if (cx < w - 1) {
                        val n = cur + 1
                        if (cleaned[n] && !visited[n]) {
                            visited[n] = true
                            queue[tail++] = n
                        }
                    }
                    if (cy > 0) {
                        val n = cur - w
                        if (cleaned[n] && !visited[n]) {
                            visited[n] = true
                            queue[tail++] = n
                        }
                    }
                    if (cy < h - 1) {
                        val n = cur + w
                        if (cleaned[n] && !visited[n]) {
                            visited[n] = true
                            queue[tail++] = n
                        }
                    }
                }
                if (tail > bestSize && tail >= minComp) {
                    bestSize = tail
                    bestComponent = queue.copyOf(tail)
                }
            }
        }

        val comp = bestComponent ?: return null
        val compMask = BooleanArray(w * h)
        for (idx in comp) compMask[idx] = true

        // Collect boundary points of the largest bright sheet.
        val boundary = ArrayList<NormPoint>()
        val invW = 1f / (w - 1).coerceAtLeast(1)
        val invH = 1f / (h - 1).coerceAtLeast(1)
        for (idx in comp) {
            val y = idx / w
            val x = idx % w
            val isEdge = x == 0 || x == w - 1 || y == 0 || y == h - 1 ||
                !compMask[idx - 1] || !compMask[idx + 1] || !compMask[idx - w] || !compMask[idx + w]
            if (isEdge) {
                boundary.add(NormPoint(x * invW, y * invH))
            }
        }

        if (boundary.size < 16) return null
        val hull = convexHull(boundary)
        return approxFourCorners(hull)
    }

    private fun detectFromGradientContour(grad: IntArray, w: Int, h: Int): CropQuad? {
        val threshold = max(38, (otsuThreshold(grad) * 1.15f).toInt()).coerceAtMost(180)
        val pts = ArrayList<NormPoint>()
        val invW = 1f / (w - 1).coerceAtLeast(1)
        val invH = 1f / (h - 1).coerceAtLeast(1)
        val borderX = max(2, w / 40)
        val borderY = max(2, h / 40)

        // Scan inward from each row's left & right edges to locate outer frame points.
        for (y in borderY until h - borderY step 2) {
            val row = y * w
            for (x in borderX until w / 2) {
                if (grad[row + x] >= threshold) {
                    pts.add(NormPoint(x * invW, y * invH))
                    break
                }
            }
            for (x in w - borderX - 1 downTo w / 2) {
                if (grad[row + x] >= threshold) {
                    pts.add(NormPoint(x * invW, y * invH))
                    break
                }
            }
        }
        // Scan inward from top & bottom edges.
        for (x in borderX until w - borderX step 2) {
            for (y in borderY until h / 2) {
                if (grad[y * w + x] >= threshold) {
                    pts.add(NormPoint(x * invW, y * invH))
                    break
                }
            }
            for (y in h - borderY - 1 downTo h / 2) {
                if (grad[y * w + x] >= threshold) {
                    pts.add(NormPoint(x * invW, y * invH))
                    break
                }
            }
        }

        if (pts.size < 20) return null
        val hull = convexHull(pts)
        return approxFourCorners(hull)
    }

    /**
     * Andrew's monotone chain convex hull in O(n log n).
     */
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

    /**
     * Approximates a convex hull to the maximum-area inscribed quadrilateral,
     * which naturally snaps to the 4 physical corners of a perspective-tilted sheet of paper.
     */
    private fun approxFourCorners(hullInput: List<NormPoint>): CropQuad? {
        if (hullInput.size < 4) return null
        // Downsample very dense hulls slightly to keep O(n^2) corner search instant.
        val hull = if (hullInput.size > 48) {
            val step = hullInput.size / 48f
            List(48) { i -> hullInput[(i * step).toInt().coerceAtMost(hullInput.lastIndex)] }
        } else {
            hullInput
        }
        val n = hull.size

        // Initial extreme corners via rotating sum/diff heuristics, then iteratively maximize area.
        var i0 = 0
        var i1 = 0
        var i2 = 0
        var i3 = 0
        var minSum = Float.MAX_VALUE
        var maxSum = -Float.MAX_VALUE
        var minDiff = Float.MAX_VALUE
        var maxDiff = -Float.MAX_VALUE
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
            indices[0] = 0
            indices[1] = n / 4
            indices[2] = n / 2
            indices[3] = (3 * n) / 4
        }

        // Coordinate ascent: move each corner along the hull to maximize quad area.
        var bestArea = quadArea(hull[indices[0]], hull[indices[1]], hull[indices[2]], hull[indices[3]])
        repeat(6) {
            var improved = false
            for (k in 0..3) {
                var bestIdx = indices[k]
                for (cand in 0 until n) {
                    if (cand == indices[(k + 1) % 4] || cand == indices[(k + 2) % 4] || cand == indices[(k + 3) % 4]) {
                        continue
                    }
                    val old = indices[k]
                    indices[k] = cand
                    val area = quadArea(
                        hull[indices[0]],
                        hull[indices[1]],
                        hull[indices[2]],
                        hull[indices[3]]
                    )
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

        val corners = listOf(hull[indices[0]], hull[indices[1]], hull[indices[2]], hull[indices[3]])
        return CropQuad.orderPoints(corners)
    }

    private fun isGoodDocumentQuad(quad: CropQuad): Boolean {
        if (!quad.isValidConvex(minArea = 0.08f)) return false
        val area = quad.area()
        if (area < 0.08f || area > 0.96f) return false

        val top = quad.topLeft.distanceTo(quad.topRight)
        val bot = quad.bottomLeft.distanceTo(quad.bottomRight)
        val left = quad.topLeft.distanceTo(quad.bottomLeft)
        val right = quad.topRight.distanceTo(quad.bottomRight)
        val minEdge = min(min(top, bot), min(left, right))
        if (minEdge < 0.16f) return false

        // Reject wildly stretched slivers.
        val avgW = (top + bot) * 0.5f
        val avgH = (left + right) * 0.5f
        val aspect = max(avgW, avgH) / max(0.01f, min(avgW, avgH))
        return aspect <= 3.2f
    }

    private fun quadArea(a: NormPoint, b: NormPoint, c: NormPoint, d: NormPoint): Float {
        return abs(
            (a.x * b.y - b.x * a.y) +
                (b.x * c.y - c.x * b.y) +
                (c.x * d.y - d.x * c.y) +
                (d.x * a.y - a.x * d.y)
        ) * 0.5f
    }

    private fun cross(o: NormPoint, a: NormPoint, b: NormPoint): Float =
        (a.x - o.x) * (b.y - o.y) - (a.y - o.y) * (b.x - o.x)
}
