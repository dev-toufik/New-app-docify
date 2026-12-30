package com.example.imaging

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Typeface
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin

enum class MarkupTool(val label: String) {
    PEN("Pen"),
    HIGHLIGHT("Highlight"),
    UNDERLINE("Underline"),
    STRIKE("Strike"),
    ARROW("Arrow"),
    RECT("Rect"),
    CIRCLE("Circle"),
    TEXT("Text"),
    DATE("Date")
}

data class MarkupItem(
    val tool: MarkupTool,
    val colorInt: Int,
    val strokeRatio: Float,
    val points: List<Pair<Float, Float>> = emptyList(), // normalized 0..1
    val text: String = "",
    val alpha: Float = 1f
)

/**
 * Pure Android Canvas renderer that flattens vector markup annotations onto a page JPEG
 * while keeping the original raw photo completely untouched.
 */
object MarkupRenderer {

    fun drawItemsOnCanvas(canvas: Canvas, width: Float, height: Float, items: List<MarkupItem>) {
        val baseDim = minOf(width, height).coerceAtLeast(100f)
        for (item in items) {
            val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = item.colorInt
                alpha = (item.alpha.coerceIn(0.15f, 1f) * 255).toInt()
                strokeCap = Paint.Cap.ROUND
                strokeJoin = Paint.Join.ROUND
                style = Paint.Style.STROKE
                strokeWidth = (item.strokeRatio * baseDim).coerceIn(2f, 64f)
            }
            when (item.tool) {
                MarkupTool.PEN, MarkupTool.HIGHLIGHT -> {
                    if (item.points.isEmpty()) continue
                    if (item.tool == MarkupTool.HIGHLIGHT) {
                        paint.strokeCap = Paint.Cap.SQUARE
                        paint.strokeWidth = (item.strokeRatio * baseDim * 3.4f).coerceIn(14f, 88f)
                        paint.alpha = (0.38f * 255).toInt()
                    }
                    val path = Path()
                    val first = item.points.first()
                    path.moveTo(first.first * width, first.second * height)
                    if (item.points.size == 1) {
                        canvas.drawPoint(first.first * width, first.second * height, paint)
                    } else {
                        for (i in 1 until item.points.size) {
                            val prev = item.points[i - 1]
                            val curr = item.points[i]
                            path.quadTo(
                                prev.first * width, prev.second * height,
                                ((prev.first + curr.first) * 0.5f) * width,
                                ((prev.second + curr.second) * 0.5f) * height
                            )
                        }
                        val last = item.points.last()
                        path.lineTo(last.first * width, last.second * height)
                        canvas.drawPath(path, paint)
                    }
                }
                MarkupTool.UNDERLINE, MarkupTool.STRIKE -> {
                    if (item.points.size < 2) continue
                    val start = item.points.first()
                    val end = item.points.last()
                    val y = if (item.tool == MarkupTool.UNDERLINE) end.second * height else ((start.second + end.second) * 0.5f) * height
                    canvas.drawLine(start.first * width, y, end.first * width, y, paint)
                }
                MarkupTool.ARROW -> {
                    if (item.points.size < 2) continue
                    val start = item.points.first()
                    val end = item.points.last()
                    val x1 = start.first * width
                    val y1 = start.second * height
                    val x2 = end.first * width
                    val y2 = end.second * height
                    canvas.drawLine(x1, y1, x2, y2, paint)
                    val angle = atan2((y2 - y1).toDouble(), (x2 - x1).toDouble())
                    val headLen = (paint.strokeWidth * 4.5f).coerceIn(18f, 56f)
                    val ax1 = (x2 - headLen * cos(angle - Math.PI / 6)).toFloat()
                    val ay1 = (y2 - headLen * sin(angle - Math.PI / 6)).toFloat()
                    val ax2 = (x2 - headLen * cos(angle + Math.PI / 6)).toFloat()
                    val ay2 = (y2 - headLen * sin(angle + Math.PI / 6)).toFloat()
                    canvas.drawLine(x2, y2, ax1, ay1, paint)
                    canvas.drawLine(x2, y2, ax2, ay2, paint)
                }
                MarkupTool.RECT -> {
                    if (item.points.size < 2) continue
                    val s = item.points.first()
                    val e = item.points.last()
                    canvas.drawRect(
                        minOf(s.first, e.first) * width,
                        minOf(s.second, e.second) * height,
                        maxOf(s.first, e.first) * width,
                        maxOf(s.second, e.second) * height,
                        paint
                    )
                }
                MarkupTool.CIRCLE -> {
                    if (item.points.size < 2) continue
                    val s = item.points.first()
                    val e = item.points.last()
                    canvas.drawOval(
                        minOf(s.first, e.first) * width,
                        minOf(s.second, e.second) * height,
                        maxOf(s.first, e.first) * width,
                        maxOf(s.second, e.second) * height,
                        paint
                    )
                }
                MarkupTool.TEXT, MarkupTool.DATE -> {
                    val anchor = item.points.firstOrNull() ?: continue
                    if (item.text.isBlank()) continue
                    val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                        color = item.colorInt
                        style = Paint.Style.FILL
                        typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
                        textSize = (baseDim * (0.036f + item.strokeRatio * 1.4f)).coerceIn(22f, 92f)
                    }
                    // Subtle white pill behind text for high readability on scanned documents
                    val x = anchor.first * width
                    val y = anchor.second * height
                    val tw = textPaint.measureText(item.text)
                    val fm = textPaint.fontMetrics
                    val pad = textPaint.textSize * 0.28f
                    val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                        color = android.graphics.Color.argb(215, 255, 255, 255)
                        style = Paint.Style.FILL
                    }
                    canvas.drawRoundRect(
                        x - pad,
                        y + fm.ascent - pad * 0.6f,
                        x + tw + pad,
                        y + fm.descent + pad * 0.6f,
                        pad,
                        pad,
                        bgPaint
                    )
                    canvas.drawText(item.text, x, y, textPaint)
                }
            }
        }
    }

    suspend fun flattenMarkupToFile(
        pageImagePath: String,
        items: List<MarkupItem>,
        outputFile: File
    ): Boolean = withContext(Dispatchers.IO) {
        if (items.isEmpty()) return@withContext false
        val base = DocumentProcessor.decodeBitmap(pageImagePath, maxDimension = 2000) ?: return@withContext false
        val out = Bitmap.createBitmap(base.width, base.height, Bitmap.Config.ARGB_8888)
        try {
            val canvas = Canvas(out)
            canvas.drawBitmap(base, 0f, 0f, null)
            drawItemsOnCanvas(canvas, base.width.toFloat(), base.height.toFloat(), items)
            DocumentProcessor.saveJpeg(out, outputFile, quality = 92)
            outputFile.exists() && outputFile.length() > 0L
        } finally {
            base.recycle()
            out.recycle()
        }
    }
}
