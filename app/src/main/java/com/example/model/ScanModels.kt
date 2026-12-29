package com.example.model

import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min

/**
 * A point in normalized [0f..1f] image coordinates.
 */
data class NormPoint(val x: Float, val y: Float) {
    fun clamped(): NormPoint = NormPoint(x.coerceIn(0f, 1f), y.coerceIn(0f, 1f))
    fun distanceTo(other: NormPoint): Float = hypot(x - other.x, y - other.y)
}

enum class CornerHandle {
    TOP_LEFT,
    TOP_RIGHT,
    BOTTOM_RIGHT,
    BOTTOM_LEFT
}

data class CropQuad(
    val topLeft: NormPoint,
    val topRight: NormPoint,
    val bottomRight: NormPoint,
    val bottomLeft: NormPoint
) {
    fun asList(): List<NormPoint> = listOf(topLeft, topRight, bottomRight, bottomLeft)

    operator fun get(handle: CornerHandle): NormPoint = when (handle) {
        CornerHandle.TOP_LEFT -> topLeft
        CornerHandle.TOP_RIGHT -> topRight
        CornerHandle.BOTTOM_RIGHT -> bottomRight
        CornerHandle.BOTTOM_LEFT -> bottomLeft
    }

    fun withCorner(handle: CornerHandle, point: NormPoint): CropQuad {
        val clamped = point.clamped()
        return when (handle) {
            CornerHandle.TOP_LEFT -> copy(topLeft = clamped)
            CornerHandle.TOP_RIGHT -> copy(topRight = clamped)
            CornerHandle.BOTTOM_RIGHT -> copy(bottomRight = clamped)
            CornerHandle.BOTTOM_LEFT -> copy(bottomLeft = clamped)
        }
    }

    fun rotateClockwise(): CropQuad = CropQuad(
        topLeft = NormPoint(1f - bottomLeft.y, bottomLeft.x),
        topRight = NormPoint(1f - topLeft.y, topLeft.x),
        bottomRight = NormPoint(1f - topRight.y, topRight.x),
        bottomLeft = NormPoint(1f - bottomRight.y, bottomRight.x)
    ).let { CropQuad(it.topLeft.clamped(), it.topRight.clamped(), it.bottomRight.clamped(), it.bottomLeft.clamped()) }

    fun signedArea(): Float {
        val pts = asList()
        var sum = 0f
        for (i in pts.indices) {
            val a = pts[i]
            val b = pts[(i + 1) % pts.size]
            sum += (a.x * b.y - b.x * a.y)
        }
        return sum * 0.5f
    }

    fun area(): Float = abs(signedArea())

    fun isValidConvex(minArea: Float = 0.01f): Boolean {
        val pts = asList()
        if (area() < minArea) return false
        var pos = 0
        var neg = 0
        for (i in pts.indices) {
            val a = pts[i]
            val b = pts[(i + 1) % pts.size]
            val c = pts[(i + 2) % pts.size]
            val cross = (b.x - a.x) * (c.y - b.y) - (b.y - a.y) * (c.x - b.x)
            if (cross > 1e-6f) pos++
            if (cross < -1e-6f) neg++
        }
        return pos == 4 || neg == 4
    }

    fun lerpTo(target: CropQuad, alpha: Float): CropQuad {
        val t = alpha.coerceIn(0f, 1f)
        fun lp(a: NormPoint, b: NormPoint) = NormPoint(a.x + (b.x - a.x) * t, a.y + (b.y - a.y) * t)
        return CropQuad(
            lp(topLeft, target.topLeft),
            lp(topRight, target.topRight),
            lp(bottomRight, target.bottomRight),
            lp(bottomLeft, target.bottomLeft)
        )
    }

    fun computeOutputSize(srcWidth: Int, srcHeight: Int, maxDimension: Int = 1800): Pair<Int, Int> {
        val tlx = topLeft.x * srcWidth; val tly = topLeft.y * srcHeight
        val trx = topRight.x * srcWidth; val tryY = topRight.y * srcHeight
        val brx = bottomRight.x * srcWidth; val bry = bottomRight.y * srcHeight
        val blx = bottomLeft.x * srcWidth; val bly = bottomLeft.y * srcHeight

        var outW = max(hypot(trx - tlx, tryY - tly), hypot(brx - blx, bry - bly)).coerceAtLeast(120f)
        var outH = max(hypot(blx - tlx, bly - tly), hypot(brx - trx, bry - tryY)).coerceAtLeast(120f)
        val longest = max(outW, outH)
        if (longest > maxDimension) {
            val scale = maxDimension / longest
            outW *= scale
            outH *= scale
        }
        return outW.toInt().coerceAtLeast(120) to outH.toInt().coerceAtLeast(120)
    }

    companion object {
        fun full(): CropQuad = CropQuad(
            NormPoint(0f, 0f), NormPoint(1f, 0f), NormPoint(1f, 1f), NormPoint(0f, 1f)
        )

        fun defaultInset(margin: Float = 0.08f): CropQuad {
            val m = margin.coerceIn(0f, 0.35f)
            return CropQuad(
                NormPoint(m, m), NormPoint(1f - m, m), NormPoint(1f - m, 1f - m), NormPoint(m, 1f - m)
            )
        }

        fun orderPoints(points: List<NormPoint>): CropQuad {
            require(points.size == 4) { "CropQuad requires exactly 4 points" }
            val bySum = points.sortedBy { it.x + it.y }
            val tl = bySum.first()
            val br = bySum.last()
            val remaining = points.filterNot { it === tl || it === br }
            val (tr, bl) = if (remaining.size == 2) {
                val p0 = remaining[0]; val p1 = remaining[1]
                if ((p0.x - p0.y) >= (p1.x - p1.y)) p0 to p1 else p1 to p0
            } else {
                val s = points.sortedBy { it.x - it.y }
                s.last() to s.first()
            }
            return CropQuad(tl.clamped(), tr.clamped(), br.clamped(), bl.clamped())
        }
    }
}

enum class ScanFilter(val displayLabel: String) {
    ORIGINAL("Original"),
    GRAYSCALE("Grayscale"),
    BLACK_AND_WHITE("B&W"),
    ENHANCED_TEXT("Enhanced Text"),
    COLOR_DOCUMENT("Color Doc"),
    BACKGROUND_CLEANUP("BG Cleanup");

    companion object {
        fun fromStored(name: String): ScanFilter = when (name) {
            "BW_CRISP" -> ENHANCED_TEXT
            "COLOR_BOOST" -> COLOR_DOCUMENT
            else -> entries.firstOrNull { it.name == name } ?: ENHANCED_TEXT
        }
    }
}

enum class DocType(val label: String) {
    DOCUMENT("Document"),
    ID_CARD("ID Card"),
    BOOK("Book"),
    PDF_IMPORT("PDF")
    ;
    companion object {
        fun fromStored(raw: String): DocType =
            entries.firstOrNull { it.name == raw } ?: DOCUMENT
    }
}

enum class ScanMode(val label: String) {
    DOCUMENT("Document"),
    QUICK_SCAN("Quick Scan"),
    ID_CARD("ID Card"),
    BOOK("Book Spread")
}

enum class IdCardType(val label: String, val aspectRatio: Float = 1.586f) {
    VOTER_ID("Voter ID Card", 1.586f),
    AADHAAR("Aadhaar Card", 1.586f),
    DRIVING_LICENCE("Driving Licence", 1.586f),
    PAN_CARD("PAN Card", 1.586f),
    STUDENT_ID("Student ID", 1.586f),
    BUSINESS_CARD("Business Card", 1.75f),
    CUSTOM("Custom ID", 1.586f)
}

enum class IdCardLayout(val label: String, val description: String) {
    SINGLE_A4("Front & Back on A4", "Both sides stacked neatly with white margins"),
    SEPARATE_PAGES("Two Separate Pages", "Front as page 1 and Back as page 2"),
    ORIGINAL_SIZE("Original Card Size", "True card proportions with clean border"),
    CUSTOM("Custom Spacing", "Side-by-side compact layout on white sheet")
}

enum class ExportFormat(val label: String, val extension: String, val mimeType: String) {
    PDF("PDF Document", "pdf", "application/pdf"),
    JPG("JPG Images", "jpg", "image/jpeg"),
    PNG("PNG Images", "png", "image/png"),
    ZIP("ZIP Archive", "zip", "application/zip")
}

enum class PdfPageSize(val label: String, val widthPt: Int, val heightPt: Int) {
    A4("A4", 595, 842),
    LETTER("Letter", 612, 792),
    ORIGINAL("Original", 0, 0),
    CUSTOM("Custom", 595, 760)
}

enum class PageOrientation(val label: String) {
    PORTRAIT("Portrait"),
    LANDSCAPE("Landscape")
}

enum class ExportResolution(val label: String, val maxDim: Int) {
    STANDARD("Standard", 1200),
    HIGH("High", 1800),
    PRINT("Print", 2400)
}

enum class SortOption(val label: String) {
    DATE_DESC("Newest"),
    NAME_ASC("Name A-Z"),
    SIZE_DESC("Largest")
}

enum class ThemePreference(val label: String) {
    SYSTEM("System"),
    LIGHT("Light"),
    DARK("Dark")
}

enum class LibraryTab(val label: String) {
    ALL("All"),
    RECENT("Recent"),
    FAVORITES("Favorites"),
    FOLDERS("Folders")
}

data class ExportOptions(
    val format: ExportFormat = ExportFormat.PDF,
    val pageSize: PdfPageSize = PdfPageSize.A4,
    val orientation: PageOrientation = PageOrientation.PORTRAIT,
    val resolution: ExportResolution = ExportResolution.HIGH,
    val quality: Int = 85,
    val fileName: String = "Docify_Scan",
    val password: String = ""
)

data class ScanFolder(
    val id: Long,
    val name: String,
    val createdAt: Long,
    val updatedAt: Long,
    val documentCount: Int = 0
)

data class ScanPage(
    val id: Long,
    val documentId: Long,
    val orderIndex: Int,
    val rawImagePath: String,
    val processedImagePath: String,
    val quad: CropQuad,
    val filter: ScanFilter,
    val clarity: Float,
    val brightness: Float = 0f,
    val contrast: Float = 1f,
    val sharpness: Float = 0.2f,
    val rotationDegrees: Int = 0,
    val sideLabel: String = "NONE",
    val ocrText: String = "",
    val createdAt: Long = System.currentTimeMillis()
)

data class ScanDocument(
    val id: Long,
    val title: String,
    val folderId: Long? = null,
    val isFavorite: Boolean = false,
    val isSensitive: Boolean = false,
    val docType: DocType = DocType.DOCUMENT,
    val ocrText: String = "",
    val cloudDocId: String? = null,
    val lastBackedUpAt: Long? = null,
    val backupHash: String? = null,
    val createdAt: Long,
    val updatedAt: Long,
    val pages: List<ScanPage>
) {
    val coverPath: String? get() = pages.firstOrNull()?.processedImagePath
    val pageCount: Int get() = pages.size
    val totalByteSize: Long
        get() = pages.sumOf { runCatching { java.io.File(it.processedImagePath).length() }.getOrDefault(0L) }
    val isBackedUp: Boolean get() = cloudDocId != null && lastBackedUpAt != null
}

data class PendingPageEdit(
    val documentId: Long?,
    val existingPageId: Long?,
    val rawImagePath: String,
    val imageWidth: Int,
    val imageHeight: Int,
    val quad: CropQuad,
    val filter: ScanFilter = ScanFilter.ENHANCED_TEXT,
    val clarity: Float = 0.58f,
    val brightness: Float = 0f,
    val contrast: Float = 1.0f,
    val sharpness: Float = 0.2f,
    val rotationDegrees: Int = 0,
    val sideLabel: String = "NONE",
    val docType: DocType = DocType.DOCUMENT,
    val isSensitive: Boolean = false,
    val processedPreviewPath: String? = null
)

data class DraftState(
    val rawImagePath: String,
    val documentId: Long?,
    val docType: DocType,
    val sideLabel: String,
    val quad: CropQuad,
    val filter: ScanFilter,
    val updatedAt: Long
)

data class IdCardSession(
    val cardType: IdCardType = IdCardType.AADHAAR,
    val frontRawPath: String? = null,
    val frontProcessedPath: String? = null,
    val frontQuad: CropQuad = CropQuad.defaultInset(0.08f),
    val frontFilter: ScanFilter = ScanFilter.COLOR_DOCUMENT,
    val backRawPath: String? = null,
    val backProcessedPath: String? = null,
    val backQuad: CropQuad = CropQuad.defaultInset(0.08f),
    val backFilter: ScanFilter = ScanFilter.COLOR_DOCUMENT,
    val layout: IdCardLayout = IdCardLayout.SINGLE_A4,
    val marginDp: Int = 40,
    val capturingBack: Boolean = false
)

fun formatByteSize(bytes: Long): String {
    if (bytes <= 0L) return "0 KB"
    val kb = bytes / 1024.0
    return if (kb < 1024.0) "${kb.toInt().coerceAtLeast(1)} KB"
    else String.format(java.util.Locale.US, "%.1f MB", kb / 1024.0)
}

fun sanitizePdfFileName(title: String): String =
    sanitizeFileStem(title) + ".pdf"

fun sanitizeFileStem(title: String): String =
    title.trim()
        .replace(Regex("\\.(pdf|jpg|jpeg|png|zip)$", RegexOption.IGNORE_CASE), "")
        .replace(Regex("[\\\\/:*?\"<>|]"), "_")
        .replace(Regex("\\s+"), "_")
        .take(60)
        .ifEmpty { "Docify_Scan" }

fun clamp01(v: Float): Float = min(1f, max(0f, v))
