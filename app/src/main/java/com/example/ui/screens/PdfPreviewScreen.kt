package com.example.ui.screens

import android.graphics.Bitmap
import android.graphics.Color as AndroidColor
import android.graphics.pdf.PdfRenderer
import android.os.ParcelFileDescriptor
import android.util.LruCache
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.rememberTransformableState
import androidx.compose.foundation.gestures.transformable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.outlined.BrokenImage
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.Image
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.outlined.ZoomIn
import androidx.compose.material.icons.outlined.ZoomOut
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CenterAlignedTopAppBar
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.imaging.PdfOpenValidation
import com.example.imaging.PdfValidator
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.Closeable
import java.io.File
import java.util.concurrent.atomic.AtomicLong

private data class PdfPageMetrics(
    val widthPt: Int,
    val heightPt: Int
) {
    val aspectRatio: Float
        get() = (widthPt.toFloat() / heightPt.coerceAtLeast(1)).coerceIn(0.35f, 2.8f)
}

private val NEXT_PDF_SESSION_ID = AtomicLong(1L)
private val PDF_CLOSE_SCOPE = CoroutineScope(SupervisorJob() + Dispatchers.IO)

/**
 * Thread-safe native PdfRenderer session with mutex-serialized rendering AND closing,
 * lazy page dimension probing, and a bounded LRU bitmap cache so large or malformed PDFs
 * never trigger native SIGSEGV or OutOfMemoryError crashes.
 */
private class SafePdfSession(
    private val pfd: ParcelFileDescriptor,
    private val renderer: PdfRenderer,
    val pageCount: Int,
    initialMetrics: Map<Int, PdfPageMetrics>
) : Closeable {
    val sessionId: Long = NEXT_PDF_SESSION_ID.getAndIncrement()
    private val mutex = Mutex()
    @Volatile
    private var closed = false
    @Volatile
    private var nativeClosed = false

    private val metricsLock = Any()
    private val metricsMap = HashMap<Int, PdfPageMetrics>(initialMetrics)

    fun metricsFor(index: Int): PdfPageMetrics = synchronized(metricsLock) {
        metricsMap[index] ?: PdfPageMetrics(595, 842)
    }

    private fun storeMetrics(index: Int, metrics: PdfPageMetrics) = synchronized(metricsLock) {
        metricsMap[index] = metrics
    }

    private val cacheBytes: Int = run {
        val maxKb = (Runtime.getRuntime().maxMemory() / 1024L).toInt()
        (maxKb / 10).coerceIn(6 * 1024, 18 * 1024)
    }

    private val bitmapCache = object : LruCache<Int, Bitmap>(cacheBytes) {
        override fun sizeOf(key: Int, value: Bitmap): Int = (value.byteCount / 1024).coerceAtLeast(1)
    }

    fun getCachedPage(index: Int): Bitmap? {
        val bmp = bitmapCache.get(index)
        return if (bmp != null && !bmp.isRecycled) bmp else null
    }

    suspend fun renderPage(index: Int, maxRenderDim: Int = 1280): Result<Pair<Bitmap, PdfPageMetrics>> =
        withContext(Dispatchers.IO) {
            mutex.withLock {
                if (closed || nativeClosed) {
                    return@withContext Result.failure(IllegalStateException("PDF viewer closed"))
                }
                if (index !in 0 until pageCount) {
                    return@withContext Result.failure(IndexOutOfBoundsException("Page $index out of range"))
                }
                getCachedPage(index)?.let {
                    return@withContext Result.success(it to metricsFor(index))
                }

                var targetMax = maxRenderDim.coerceIn(600, 1600)
                var lastErr: Throwable? = null
                val attempts = intArrayOf(targetMax, (targetMax * 0.7f).toInt().coerceAtLeast(720), 560)
                for (dim in attempts) {
                    if (closed || nativeClosed) {
                        return@withContext Result.failure(IllegalStateException("PDF viewer closed"))
                    }
                    try {
                        val renderedPair = renderer.openPage(index).use { page ->
                            val pw = page.width.coerceAtLeast(1)
                            val ph = page.height.coerceAtLeast(1)
                            val m = PdfPageMetrics(pw, ph)
                            storeMetrics(index, m)
                            val scale = dim.toFloat() / maxOf(pw, ph)
                            val w = (pw * scale).toInt().coerceIn(180, 1800)
                            val h = (ph * scale).toInt().coerceIn(180, 2200)
                            val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
                            bmp.eraseColor(AndroidColor.WHITE)
                            page.render(bmp, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                            bmp to m
                        }
                        bitmapCache.put(index, renderedPair.first)
                        return@withContext Result.success(renderedPair)
                    } catch (oom: OutOfMemoryError) {
                        lastErr = oom
                        bitmapCache.evictAll()
                    } catch (t: Throwable) {
                        lastErr = t
                        return@withContext Result.failure(t)
                    }
                }
                Result.failure(lastErr ?: IllegalStateException("Could not render page ${index + 1}"))
            }
        }

    /**
     * Marks the session closed immediately and releases native PdfRenderer/PFD handles
     * ONLY after acquiring [mutex] off the main thread so an in-flight render can never SIGSEGV.
     */
    override fun close() {
        if (closed) return
        closed = true
        PDF_CLOSE_SCOPE.launch {
            mutex.withLock {
                if (nativeClosed) return@withLock
                nativeClosed = true
                runCatching { bitmapCache.evictAll() }
                runCatching { renderer.close() }
                runCatching { pfd.close() }
            }
        }
    }

    companion object {
        suspend fun open(file: File): Result<SafePdfSession> = withContext(Dispatchers.IO) {
            when (val validation = PdfValidator.validateFile(file)) {
                is PdfOpenValidation.Invalid ->
                    return@withContext Result.failure(IllegalArgumentException(validation.userMessage))
                is PdfOpenValidation.Valid -> Unit
            }

            var pfd: ParcelFileDescriptor? = null
            var renderer: PdfRenderer? = null
            try {
                pfd = ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY)
                renderer = PdfRenderer(pfd)
                val count = renderer.pageCount
                if (count <= 0) {
                    runCatching { renderer.close() }
                    runCatching { pfd.close() }
                    return@withContext Result.failure(
                        IllegalArgumentException("This PDF contains no readable pages.")
                    )
                }
                // Probe only the first few pages eagerly so huge PDFs open instantaneously
                // and malformed later pages never stall or crash initial loading.
                val initialMetrics = HashMap<Int, PdfPageMetrics>()
                val probeCount = count.coerceAtMost(6)
                for (i in 0 until probeCount) {
                    val m = try {
                        renderer.openPage(i).use { p ->
                            PdfPageMetrics(p.width.coerceAtLeast(1), p.height.coerceAtLeast(1))
                        }
                    } catch (_: Throwable) {
                        PdfPageMetrics(595, 842)
                    }
                    initialMetrics[i] = m
                }
                Result.success(SafePdfSession(pfd, renderer, count, initialMetrics))
            } catch (_: SecurityException) {
                runCatching { renderer?.close() }
                runCatching { pfd?.close() }
                Result.failure(
                    SecurityException("This PDF is password-protected or restricted. Use Save or Share to open it in a password-capable viewer.")
                )
            } catch (_: Throwable) {
                runCatching { renderer?.close() }
                runCatching { pfd?.close() }
                Result.failure(
                    IllegalArgumentException("This PDF appears corrupted or uses an unsupported format.")
                )
            }
        }
    }
}

/**
 * Stable native Android PDF viewer using on-demand PdfRenderer rendering, bounded LRU caching,
 * pinch/double-tap zoom, pan, page navigation bar, jump-to-page dialog, and graceful error states.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PdfPreviewScreen(
    pdfFile: File,
    title: String,
    layoutLabel: String,
    onSavePdf: () -> Unit,
    onSharePdf: () -> Unit,
    onExportJpg: () -> Unit,
    onExportPng: () -> Unit,
    onBack: () -> Unit,
    onShareLongImage: (() -> Unit)? = null,
    isStandaloneViewer: Boolean = false,
    previewKey: Long = 0L,
    modifier: Modifier = Modifier
) {
    BackHandler(onBack = onBack)

    val scope = rememberCoroutineScope()
    val listState = rememberLazyListState()

    var reloadToken by remember { mutableIntStateOf(0) }
    var session by remember(pdfFile.absolutePath, previewKey, reloadToken) {
        mutableStateOf<SafePdfSession?>(null)
    }
    var isLoading by remember(pdfFile.absolutePath, previewKey, reloadToken) {
        mutableStateOf(true)
    }
    var errorMsg by remember(pdfFile.absolutePath, previewKey, reloadToken) {
        mutableStateOf<String?>(null)
    }
    var isPasswordProtected by remember(pdfFile.absolutePath, previewKey, reloadToken) {
        mutableStateOf(false)
    }

    // Pinch-to-zoom & pan state
    var zoomScale by remember { mutableFloatStateOf(1f) }
    var panOffset by remember { mutableStateOf(Offset.Zero) }
    var showJumpDialog by remember { mutableStateOf(false) }
    var jumpInput by remember { mutableStateOf("") }

    val transformableState = rememberTransformableState { zoomChange, offsetChange, _ ->
        if (!zoomChange.isFinite() || zoomChange <= 0f) return@rememberTransformableState
        val nextScale = (zoomScale * zoomChange).coerceIn(1f, 4f)
        zoomScale = nextScale
        panOffset = if (nextScale <= 1.01f || !offsetChange.x.isFinite() || !offsetChange.y.isFinite()) {
            Offset.Zero
        } else {
            Offset(
                x = (panOffset.x + offsetChange.x).coerceIn(-900f * (nextScale - 1f), 900f * (nextScale - 1f)),
                y = (panOffset.y + offsetChange.y).coerceIn(-700f * (nextScale - 1f), 700f * (nextScale - 1f))
            )
        }
    }

    LaunchedEffect(pdfFile.absolutePath, previewKey, reloadToken) {
        isLoading = true
        errorMsg = null
        isPasswordProtected = false
        zoomScale = 1f
        panOffset = Offset.Zero
        val opened = SafePdfSession.open(pdfFile)
        opened.onSuccess { s ->
            if (isActive) {
                session = s
            } else {
                s.close()
            }
        }.onFailure { err ->
            isPasswordProtected = err is SecurityException
            errorMsg = err.localizedMessage ?: "Unable to open this PDF file."
        }
        isLoading = false
    }

    DisposableEffect(session) {
        val active = session
        onDispose {
            active?.close()
        }
    }

    val pageCount = session?.pageCount ?: 0
    val currentPageIndex by remember {
        derivedStateOf {
            listState.firstVisibleItemIndex.coerceIn(0, (pageCount - 1).coerceAtLeast(0))
        }
    }

    fun jumpToPage(targetZeroBased: Int) {
        if (pageCount <= 0) return
        val clamped = targetZeroBased.coerceIn(0, pageCount - 1)
        scope.launch {
            listState.animateScrollToItem(clamped)
        }
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            CenterAlignedTopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background
                ),
                title = {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(
                            text = title.ifBlank { "PDF Viewer" },
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        val countText = if (pageCount == 0) layoutLabel else {
                            "Page ${currentPageIndex + 1} of $pageCount · $layoutLabel"
                        }
                        Text(
                            text = countText,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                },
                navigationIcon = {
                    IconButton(onClick = onBack, modifier = Modifier.testTag("pdf_preview_back")) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back")
                    }
                },
                actions = {
                    if (pageCount > 0) {
                        IconButton(
                            onClick = {
                                val next = (zoomScale - 0.5f).coerceAtLeast(1f)
                                zoomScale = next
                                if (next <= 1.01f) panOffset = Offset.Zero
                            },
                            enabled = zoomScale > 1.05f,
                            modifier = Modifier.testTag("pdf_zoom_out")
                        ) {
                            Icon(Icons.Outlined.ZoomOut, contentDescription = "Zoom out")
                        }
                        IconButton(
                            onClick = {
                                zoomScale = (zoomScale + 0.5f).coerceAtMost(4f)
                            },
                            enabled = zoomScale < 3.95f,
                            modifier = Modifier.testTag("pdf_zoom_in")
                        ) {
                            Icon(Icons.Outlined.ZoomIn, contentDescription = "Zoom in")
                        }
                    }
                }
            )
        },
        bottomBar = {
            Surface(
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Button(
                            onClick = onSavePdf,
                            enabled = pageCount > 0 || isPasswordProtected,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("pdf_preview_save")
                        ) {
                            Icon(Icons.Outlined.Download, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(if (isStandaloneViewer) "Save Copy" else "Save PDF")
                        }
                        OutlinedButton(
                            onClick = onSharePdf,
                            enabled = pageCount > 0 || isPasswordProtected,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("pdf_preview_share")
                        ) {
                            Icon(Icons.Outlined.Share, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Share PDF")
                        }
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedButton(
                            onClick = onExportJpg,
                            enabled = pageCount > 0,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("pdf_preview_export_jpg")
                        ) {
                            Icon(Icons.Outlined.Image, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("JPG", maxLines = 1)
                        }
                        OutlinedButton(
                            onClick = onExportPng,
                            enabled = pageCount > 0,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("pdf_preview_export_png")
                        ) {
                            Icon(Icons.Outlined.Image, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("PNG", maxLines = 1)
                        }
                        if (onShareLongImage != null) {
                            OutlinedButton(
                                onClick = onShareLongImage,
                                enabled = pageCount > 0,
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier.weight(1.2f).heightIn(min = 48.dp).testTag("pdf_preview_long_image")
                            ) {
                                Text("Long Img", maxLines = 1)
                            }
                        }
                    }
                }
            }
        },
        modifier = modifier
    ) { padding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .background(MaterialTheme.colorScheme.background)
                .clipToBounds()
        ) {
            when {
                isLoading -> Column(
                    modifier = Modifier.align(Alignment.Center),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    CircularProgressIndicator(color = MaterialTheme.colorScheme.primary)
                    Text(
                        "Opening PDF document...",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                errorMsg != null -> Column(
                    modifier = Modifier
                        .align(Alignment.Center)
                        .padding(28.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Surface(
                        shape = CircleShape,
                        color = MaterialTheme.colorScheme.errorContainer,
                        modifier = Modifier.size(64.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Outlined.BrokenImage,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.error,
                                modifier = Modifier.size(30.dp)
                            )
                        }
                    }
                    Text(
                        text = "Unable to Open PDF",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = errorMsg ?: "This PDF could not be displayed.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        OutlinedButton(
                            onClick = { reloadToken++ },
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.heightIn(min = 48.dp)
                        ) {
                            Icon(Icons.Outlined.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Retry")
                        }
                        Button(
                            onClick = onBack,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.heightIn(min = 48.dp)
                        ) {
                            Text("Go Back")
                        }
                    }
                }

                session != null -> {
                    val activeSession = session!!
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .pointerInput(Unit) {
                                detectTapGestures(
                                    onDoubleTap = {
                                        if (zoomScale > 1.05f) {
                                            zoomScale = 1f
                                            panOffset = Offset.Zero
                                        } else {
                                            zoomScale = 2.2f
                                        }
                                    }
                                )
                            }
                            .transformable(
                                state = transformableState,
                                enabled = zoomScale > 1.02f
                            )
                    ) {
                        LazyColumn(
                            state = listState,
                            userScrollEnabled = zoomScale <= 1.05f,
                            modifier = Modifier
                                .fillMaxSize()
                                .graphicsLayer {
                                    scaleX = zoomScale
                                    scaleY = zoomScale
                                    translationX = panOffset.x
                                    translationY = panOffset.y
                                },
                            contentPadding = PaddingValues(
                                start = 14.dp,
                                end = 14.dp,
                                top = 12.dp,
                                bottom = if (pageCount > 1) 76.dp else 20.dp
                            ),
                            verticalArrangement = Arrangement.spacedBy(16.dp)
                        ) {
                            items(
                                count = activeSession.pageCount,
                                key = { index -> "${activeSession.sessionId}_p$index" }
                            ) { index ->
                                PdfLazyPageCard(
                                    session = activeSession,
                                    pageIndex = index,
                                    totalPages = activeSession.pageCount
                                )
                            }
                        }

                        // Floating page navigation pill for multi-page PDFs
                        AnimatedVisibility(
                            visible = pageCount > 1,
                            enter = fadeIn(),
                            exit = fadeOut(),
                            modifier = Modifier
                                .align(Alignment.BottomCenter)
                                .padding(bottom = 14.dp)
                        ) {
                            Surface(
                                shape = RoundedCornerShape(50),
                                color = MaterialTheme.colorScheme.surface.copy(alpha = 0.94f),
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                                shadowElevation = 6.dp
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                ) {
                                    IconButton(
                                        onClick = { jumpToPage(currentPageIndex - 1) },
                                        enabled = currentPageIndex > 0,
                                        modifier = Modifier.testTag("pdf_prev_page")
                                    ) {
                                        Icon(
                                            Icons.AutoMirrored.Rounded.KeyboardArrowLeft,
                                            contentDescription = "Previous page"
                                        )
                                    }
                                    Box(
                                        modifier = Modifier
                                            .heightIn(min = 48.dp)
                                            .clickable {
                                                jumpInput = (currentPageIndex + 1).toString()
                                                showJumpDialog = true
                                            }
                                            .padding(horizontal = 10.dp)
                                            .testTag("pdf_page_jump_button"),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Text(
                                            text = "${currentPageIndex + 1} / $pageCount",
                                            style = MaterialTheme.typography.labelLarge,
                                            fontWeight = FontWeight.SemiBold,
                                            color = MaterialTheme.colorScheme.onSurface
                                        )
                                    }
                                    IconButton(
                                        onClick = { jumpToPage(currentPageIndex + 1) },
                                        enabled = currentPageIndex < pageCount - 1,
                                        modifier = Modifier.testTag("pdf_next_page")
                                    ) {
                                        Icon(
                                            Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                                            contentDescription = "Next page"
                                        )
                                    }
                                }
                            }
                        }

                        // Subtle zoom reset chip when zoomed in
                        AnimatedVisibility(
                            visible = zoomScale > 1.05f,
                            enter = fadeIn(),
                            exit = fadeOut(),
                            modifier = Modifier
                                .align(Alignment.TopEnd)
                                .padding(top = 10.dp, end = 14.dp)
                        ) {
                            Surface(
                                onClick = {
                                    zoomScale = 1f
                                    panOffset = Offset.Zero
                                },
                                shape = RoundedCornerShape(50),
                                color = MaterialTheme.colorScheme.primary,
                                shadowElevation = 4.dp,
                                modifier = Modifier.heightIn(min = 48.dp)
                            ) {
                                Box(
                                    modifier = Modifier.padding(horizontal = 14.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = "${(zoomScale * 100).toInt()}% · Reset",
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = FontWeight.SemiBold,
                                        color = MaterialTheme.colorScheme.onPrimary
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showJumpDialog && pageCount > 0) {
        AlertDialog(
            onDismissRequest = { showJumpDialog = false },
            title = { Text("Jump to Page") },
            text = {
                OutlinedTextField(
                    value = jumpInput,
                    onValueChange = { raw -> jumpInput = raw.filter { it.isDigit() } },
                    label = { Text("Page number (1–$pageCount)") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        val target = jumpInput.toIntOrNull()
                        if (target != null && target in 1..pageCount) {
                            jumpToPage(target - 1)
                            showJumpDialog = false
                        }
                    }
                ) { Text("Go") }
            },
            dismissButton = {
                TextButton(onClick = { showJumpDialog = false }) { Text("Cancel") }
            }
        )
    }
}

@Composable
private fun PdfLazyPageCard(
    session: SafePdfSession,
    pageIndex: Int,
    totalPages: Int
) {
    var bitmap by remember(session.sessionId, pageIndex) { mutableStateOf(session.getCachedPage(pageIndex)) }
    var metrics by remember(session.sessionId, pageIndex) { mutableStateOf(session.metricsFor(pageIndex)) }
    var pageError by remember(session.sessionId, pageIndex) { mutableStateOf<String?>(null) }

    LaunchedEffect(session.sessionId, pageIndex) {
        if (bitmap == null) {
            pageError = null
            val res = session.renderPage(pageIndex)
            res.onSuccess { (bmp, measured) ->
                metrics = measured
                bitmap = bmp
            }.onFailure { err ->
                pageError = err.localizedMessage ?: "Failed to render page"
            }
        }
    }

    val currentBmp = bitmap
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Surface(
                color = MaterialTheme.colorScheme.primaryContainer,
                shape = RoundedCornerShape(8.dp)
            ) {
                Text(
                    text = "Page ${pageIndex + 1} of $totalPages",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                )
            }
            val orientation = if (metrics.widthPt > metrics.heightPt) "Landscape" else "Portrait"
            Text(
                text = "${metrics.widthPt} × ${metrics.heightPt} pt ($orientation)",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        Surface(
            color = Color.White,
            shape = RoundedCornerShape(10.dp),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(metrics.aspectRatio)
                .shadow(4.dp, RoundedCornerShape(10.dp))
        ) {
            when {
                currentBmp != null && !currentBmp.isRecycled -> Image(
                    bitmap = currentBmp.asImageBitmap(),
                    contentDescription = "PDF page ${pageIndex + 1}",
                    contentScale = ContentScale.Fit,
                    modifier = Modifier.fillMaxSize()
                )
                pageError != null -> Box(
                    modifier = Modifier.fillMaxSize().padding(20.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "Page ${pageIndex + 1} could not be rendered.\n$pageError",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error,
                        textAlign = TextAlign.Center
                    )
                }
                else -> Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.Center
                ) {
                    CircularProgressIndicator(
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(28.dp),
                        strokeWidth = 2.5.dp
                    )
                }
            }
        }
    }
}
