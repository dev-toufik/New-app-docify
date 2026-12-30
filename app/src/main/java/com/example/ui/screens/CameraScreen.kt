package com.example.ui.screens

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.Settings
import android.util.Log
import android.util.Size
import android.view.Surface
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.Camera
import androidx.camera.core.CameraSelector
import androidx.camera.core.FocusMeteringAction
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageCapture
import androidx.camera.core.ImageCaptureException
import androidx.camera.core.ImageProxy
import androidx.camera.core.Preview
import androidx.camera.core.resolutionselector.ResolutionSelector
import androidx.camera.core.resolutionselector.ResolutionStrategy
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.FlashOff
import androidx.compose.material.icons.filled.FlashOn
import androidx.compose.material.icons.filled.GridOff
import androidx.compose.material.icons.filled.GridOn
import androidx.compose.material.icons.outlined.Cameraswitch
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.PhotoLibrary
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size as ComposeSize
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LocalLifecycleOwner
import coil.compose.AsyncImage
import com.example.R
import com.example.imaging.EdgeDetector
import com.example.imaging.QuadDetection
import com.example.model.CropQuad
import com.example.model.NormPoint
import com.example.model.ScanMode
import com.example.ui.components.rememberImageRequest
import com.example.ui.theme.BrandButtonMid
import com.example.ui.theme.ScannerAccentLight
import com.example.ui.theme.StudioGlass
import com.example.ui.theme.StudioGlassPill
import com.example.ui.theme.StudioVoid
import java.io.File
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import kotlinx.coroutines.delay
import kotlin.math.max
import kotlin.math.min

@Composable
fun CameraScreen(
    scanMode: ScanMode = ScanMode.DOCUMENT,
    idSide: String = "NONE",
    autoCaptureDefault: Boolean = true,
    existingPageCount: Int,
    lastPageThumbnailPath: String?,
    createCaptureFile: () -> File,
    onCaptured: (File, CropQuad?) -> Unit,
    onImportClick: () -> Unit,
    onOpenDocumentPages: () -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier
) {
    BackHandler(onBack = onClose)

    val context = LocalContext.current
    var hasPermission by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) ==
                PackageManager.PERMISSION_GRANTED
        )
    }
    var permissionRequested by remember { mutableStateOf(false) }

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        hasPermission = granted
        permissionRequested = true
    }

    LaunchedEffect(Unit) {
        if (!hasPermission && !permissionRequested) {
            permissionLauncher.launch(Manifest.permission.CAMERA)
        }
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(StudioVoid)
    ) {
        if (hasPermission) {
            CameraCaptureView(
                scanMode = scanMode,
                idSide = idSide,
                autoCaptureDefault = autoCaptureDefault,
                existingPageCount = existingPageCount,
                lastPageThumbnailPath = lastPageThumbnailPath,
                createCaptureFile = createCaptureFile,
                onCaptured = onCaptured,
                onImportClick = onImportClick,
                onOpenDocumentPages = onOpenDocumentPages,
                onClose = onClose
            )
        } else {
            CameraPermissionFallback(
                onRequestPermission = { permissionLauncher.launch(Manifest.permission.CAMERA) },
                onOpenSettings = {
                    val intent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                        data = Uri.fromParts("package", context.packageName, null)
                    }
                    runCatching { context.startActivity(intent) }
                },
                onImportClick = onImportClick,
                onClose = onClose
            )
        }
    }
}

@Composable
private fun CameraCaptureView(
    scanMode: ScanMode,
    idSide: String,
    autoCaptureDefault: Boolean,
    existingPageCount: Int,
    lastPageThumbnailPath: String?,
    createCaptureFile: () -> File,
    onCaptured: (File, CropQuad?) -> Unit,
    onImportClick: () -> Unit,
    onOpenDocumentPages: () -> Unit,
    onClose: () -> Unit
) {
    val context = LocalContext.current
    val view = LocalView.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val displayRotation = view.display?.rotation ?: Surface.ROTATION_0

    var flashEnabled by remember { mutableStateOf(false) }
    var hasFlash by remember { mutableStateOf(false) }
    var lensFacing by remember { mutableIntStateOf(CameraSelector.LENS_FACING_BACK) }
    var canSwitchCamera by remember { mutableStateOf(false) }
    var showGrid by remember { mutableStateOf(true) }
    var autoCapture by remember { mutableStateOf(autoCaptureDefault && scanMode != ScanMode.BOOK) }
    var zoomRatio by remember { mutableFloatStateOf(1f) }
    var maxZoomRatio by remember { mutableFloatStateOf(4f) }
    var minZoomRatio by remember { mutableFloatStateOf(1f) }
    var isCapturing by remember { mutableStateOf(false) }
    var cameraError by remember { mutableStateOf<String?>(null) }
    var focusPoint by remember { mutableStateOf<Offset?>(null) }
    var capturedPreviewFile by remember { mutableStateOf<File?>(null) }
    var capturedPreviewQuad by remember { mutableStateOf<CropQuad?>(null) }

    var smoothedQuad by remember { mutableStateOf<CropQuad?>(null) }
    var detectedConfidence by remember { mutableFloatStateOf(0f) }
    var uprightFrameSize by remember { mutableStateOf(Size(1, 1)) }
    var displayStableFrames by remember { mutableIntStateOf(0) }

    val captureInFlight = remember { AtomicBoolean(false) }
    val hasAutoCapturedRef = remember { AtomicBoolean(false) }
    val previewShowingRef = remember { AtomicBoolean(false) }
    val autoCaptureRef = remember { AtomicBoolean(autoCapture) }
    val disposedRef = remember { AtomicBoolean(false) }
    val mainExecutor = remember(context) { ContextCompat.getMainExecutor(context) }

    LaunchedEffect(autoCapture) {
        autoCaptureRef.set(autoCapture)
    }

    LaunchedEffect(capturedPreviewFile) {
        previewShowingRef.set(capturedPreviewFile != null)
    }

    // Clear focus ring shortly after tap-to-focus completes
    LaunchedEffect(focusPoint) {
        if (focusPoint != null) {
            delay(1100L)
            focusPoint = null
        }
    }

    val captureResolutionSelector = remember {
        ResolutionSelector.Builder()
            .setResolutionStrategy(
                ResolutionStrategy(
                    Size(2560, 1920),
                    ResolutionStrategy.FALLBACK_RULE_CLOSEST_HIGHER_THEN_LOWER
                )
            )
            .build()
    }

    val imageCapture = remember {
        ImageCapture.Builder()
            .setCaptureMode(ImageCapture.CAPTURE_MODE_MAXIMIZE_QUALITY)
            .setJpegQuality(95)
            .setResolutionSelector(captureResolutionSelector)
            .setTargetRotation(displayRotation)
            .build()
    }

    LaunchedEffect(displayRotation) {
        runCatching { imageCapture.targetRotation = displayRotation }
    }

    var cameraRef by remember { mutableStateOf<Camera?>(null) }
    var providerRef by remember { mutableStateOf<ProcessCameraProvider?>(null) }
    val previewView = remember {
        PreviewView(context).apply {
            scaleType = PreviewView.ScaleType.FILL_CENTER
            implementationMode = PreviewView.ImplementationMode.PERFORMANCE
        }
    }
    val analysisExecutor = remember { Executors.newSingleThreadExecutor() }

    DisposableEffect(lifecycleOwner) {
        disposedRef.set(false)
        onDispose {
            disposedRef.set(true)
            runCatching { cameraRef?.cameraControl?.enableTorch(false) }
            runCatching { providerRef?.unbindAll() }
            providerRef = null
            cameraRef = null
            analysisExecutor.shutdown()
            // Clean up uncommitted capture file on exit
            capturedPreviewFile?.let { f -> runCatching { f.delete() } }
        }
    }

    LaunchedEffect(flashEnabled, cameraRef, hasFlash) {
        if (hasFlash) {
            runCatching { cameraRef?.cameraControl?.enableTorch(flashEnabled) }
        }
    }

    LaunchedEffect(zoomRatio, cameraRef) {
        val clamped = zoomRatio.coerceIn(minZoomRatio, maxZoomRatio)
        runCatching { cameraRef?.cameraControl?.setZoomRatio(clamped) }
    }

    fun focusAtPoint(x: Float, y: Float) {
        val cam = cameraRef ?: return
        val point = previewView.meteringPointFactory.createPoint(x, y)
        val action = FocusMeteringAction.Builder(point, FocusMeteringAction.FLAG_AF or FocusMeteringAction.FLAG_AE)
            .setAutoCancelDuration(3, TimeUnit.SECONDS)
            .build()
        runCatching { cam.cameraControl.startFocusAndMetering(action) }
        focusPoint = Offset(x, y)
    }

    fun triggerCapture() {
        if (disposedRef.get() || cameraError != null || previewShowingRef.get()) return
        if (!captureInFlight.compareAndSet(false, true)) return
        isCapturing = true
        displayStableFrames = 0
        val file = try {
            createCaptureFile()
        } catch (e: Exception) {
            captureInFlight.set(false)
            isCapturing = false
            cameraError = "Unable to create file for capture. Check available storage."
            Log.e("DocifyCamera", "Failed to create capture file", e)
            return
        }
        val snapshotQuad = smoothedQuad
        runCatching { imageCapture.targetRotation = view.display?.rotation ?: Surface.ROTATION_0 }
        val outputOptions = ImageCapture.OutputFileOptions.Builder(file).build()
        imageCapture.takePicture(
            outputOptions,
            mainExecutor,
            object : ImageCapture.OnImageSavedCallback {
                override fun onImageSaved(output: ImageCapture.OutputFileResults) {
                    captureInFlight.set(false)
                    if (!disposedRef.get() && file.exists() && file.length() > 0L) {
                        isCapturing = false
                        capturedPreviewQuad = snapshotQuad
                        capturedPreviewFile = file
                    } else {
                        isCapturing = false
                        runCatching { file.delete() }
                        cameraError = "Captured image was empty. Please try again."
                    }
                }

                override fun onError(exception: ImageCaptureException) {
                    captureInFlight.set(false)
                    runCatching { file.delete() }
                    Log.e("DocifyCamera", "Image capture error", exception)
                    if (!disposedRef.get()) {
                        isCapturing = false
                        cameraError = exception.localizedMessage ?: "Capture failed — please try again"
                    }
                }
            }
        )
    }

    LaunchedEffect(lifecycleOwner, lensFacing) {
        val future = ProcessCameraProvider.getInstance(context)
        future.addListener({
            if (disposedRef.get()) return@addListener
            runCatching {
                val provider = future.get()
                providerRef = provider
                val preview = Preview.Builder().build().also {
                    it.surfaceProvider = previewView.surfaceProvider
                }
                val resolutionSelector = ResolutionSelector.Builder()
                    .setResolutionStrategy(
                        ResolutionStrategy(
                            Size(480, 640),
                            ResolutionStrategy.FALLBACK_RULE_CLOSEST_HIGHER_THEN_LOWER
                        )
                    )
                    .build()

                // Executor-local state avoids concurrent access to Compose Snapshot state & reduces GC churn
                val cameraBindMs = System.currentTimeMillis()
                var bgLastDetectionMs = 0L
                var bgStableFrames = 0
                var bgSmoothedQuad: CropQuad? = null
                val reusableGray = GrayBufferHolder()

                val analyzer = ImageAnalysis.Builder()
                    .setResolutionSelector(resolutionSelector)
                    .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                    .build()
                    .also { analysis ->
                        analysis.setAnalyzer(analysisExecutor) { proxy ->
                            try {
                                if (disposedRef.get() || previewShowingRef.get()) return@setAnalyzer
                                val now = System.currentTimeMillis()
                                if (now - bgLastDetectionMs >= 180L) {
                                    bgLastDetectionMs = now
                                    val result = analyzeProxyForQuad(proxy, reusableGray)
                                    val detected = result?.detection?.quad
                                    val confidence = result?.detection?.confidence ?: 0f
                                    val frameSize = result?.uprightSize
                                    val prev = bgSmoothedQuad
                                    val next = when {
                                        detected == null -> null
                                        prev == null -> detected
                                        else -> prev.lerpTo(detected, 0.35f)
                                    }
                                    bgSmoothedQuad = next
                                    var shouldTrigger = false
                                    val warmedUp = (now - cameraBindMs) >= 1200L
                                    val autoAllowed = autoCaptureRef.get() &&
                                        scanMode != ScanMode.BOOK &&
                                        !hasAutoCapturedRef.get() &&
                                        !captureInFlight.get() &&
                                        warmedUp

                                    if (autoAllowed && next != null && prev != null && confidence >= 0.50f) {
                                        val area = next.area()
                                        val insideBounds = next.asList().all { p ->
                                            p.x in 0.01f..0.99f && p.y in 0.01f..0.99f
                                        }
                                        val maxCornerMove = max(
                                            max(next.topLeft.distanceTo(prev.topLeft), next.topRight.distanceTo(prev.topRight)),
                                            max(next.bottomRight.distanceTo(prev.bottomRight), next.bottomLeft.distanceTo(prev.bottomLeft))
                                        )
                                        if (area in 0.10f..0.92f && insideBounds && maxCornerMove < 0.025f) {
                                            bgStableFrames++
                                            if (bgStableFrames >= 5) {
                                                bgStableFrames = 0
                                                hasAutoCapturedRef.set(true)
                                                shouldTrigger = true
                                            }
                                        } else {
                                            bgStableFrames = 0
                                        }
                                    } else {
                                        bgStableFrames = 0
                                    }
                                    val framesSnapshot = bgStableFrames
                                    mainExecutor.execute {
                                        if (!disposedRef.get() && !previewShowingRef.get()) {
                                            smoothedQuad = next
                                            detectedConfidence = confidence
                                            if (frameSize != null) uprightFrameSize = frameSize
                                            displayStableFrames = framesSnapshot
                                            if (shouldTrigger) {
                                                triggerCapture()
                                            }
                                        }
                                    }
                                }
                            } catch (t: Throwable) {
                                Log.w("DocifyCamera", "Frame analysis error", t)
                            } finally {
                                proxy.close()
                            }
                        }
                    }

                val hasBack = runCatching { provider.hasCamera(CameraSelector.DEFAULT_BACK_CAMERA) }.getOrDefault(false)
                val hasFront = runCatching { provider.hasCamera(CameraSelector.DEFAULT_FRONT_CAMERA) }.getOrDefault(false)
                canSwitchCamera = hasBack && hasFront
                val selector = CameraSelector.Builder()
                    .requireLensFacing(
                        if (lensFacing == CameraSelector.LENS_FACING_FRONT && hasFront) CameraSelector.LENS_FACING_FRONT
                        else if (hasBack) CameraSelector.LENS_FACING_BACK
                        else CameraSelector.LENS_FACING_FRONT
                    )
                    .build()

                provider.unbindAll()
                val boundCamera = provider.bindToLifecycle(
                    lifecycleOwner,
                    selector,
                    preview,
                    imageCapture,
                    analyzer
                )
                cameraRef = boundCamera
                hasFlash = boundCamera.cameraInfo.hasFlashUnit()
                if (!hasFlash && flashEnabled) flashEnabled = false
                boundCamera.cameraInfo.zoomState.value?.let { zs ->
                    minZoomRatio = zs.minZoomRatio
                    maxZoomRatio = zs.maxZoomRatio.coerceAtMost(6f)
                }
                // Kick off initial center AF/AE so text is sharp right away
                previewView.post {
                    if (!disposedRef.get()) {
                        val cx = previewView.width * 0.5f
                        val cy = previewView.height * 0.45f
                        if (cx > 0f && cy > 0f) focusAtPoint(cx, cy)
                    }
                }
            }.onFailure { err ->
                Log.e("DocifyCamera", "Failed to bind camera", err)
                if (!disposedRef.get()) {
                    cameraError = err.localizedMessage ?: "Camera unavailable on this device"
                }
            }
        }, mainExecutor)
    }

    Box(modifier = Modifier.fillMaxSize()) {
        if (cameraError == null) {
            AndroidView(
                factory = { previewView },
                modifier = Modifier
                    .fillMaxSize()
                    .pointerInput(Unit) {
                        detectTapGestures { offset -> focusAtPoint(offset.x, offset.y) }
                    }
                    .pointerInput(minZoomRatio, maxZoomRatio) {
                        detectTransformGestures { _, _, zoom, _ ->
                            if (zoom != 1f) {
                                zoomRatio = (zoomRatio * zoom).coerceIn(minZoomRatio, maxZoomRatio)
                            }
                        }
                    }
            )
        } else {
            Column(
                modifier = Modifier
                    .align(Alignment.Center)
                    .padding(32.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Icon(
                    imageVector = Icons.Filled.CameraAlt,
                    contentDescription = null,
                    tint = Color.White.copy(alpha = 0.6f),
                    modifier = Modifier.size(48.dp)
                )
                Spacer(Modifier.height(14.dp))
                Text(
                    text = cameraError ?: "Camera unavailable",
                    style = MaterialTheme.typography.titleMedium,
                    color = Color.White,
                    textAlign = TextAlign.Center
                )
                Spacer(Modifier.height(8.dp))
                Text(
                    text = "You can still import any document photo from your gallery to detect edges, crop, straighten, and export as PDF.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = Color.White.copy(alpha = 0.72f),
                    textAlign = TextAlign.Center
                )
                Spacer(Modifier.height(20.dp))
                Button(
                    onClick = onImportClick,
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.testTag("camera_error_import_button")
                ) {
                    Icon(Icons.Outlined.PhotoLibrary, null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("Import Photo")
                }
            }
        }

        // Live alignment grid + real-time detected quad overlay (FILL_CENTER mapped) + mode guides + focus ring
        if (cameraError == null && capturedPreviewFile == null) {
            LiveScannerOverlay(
                detectedQuad = smoothedQuad,
                confidence = detectedConfidence,
                uprightFrameWidth = uprightFrameSize.width,
                uprightFrameHeight = uprightFrameSize.height,
                showGrid = showGrid,
                scanMode = scanMode,
                focusPoint = focusPoint,
                modifier = Modifier.fillMaxSize()
            )
        }

        // Top controls bar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .align(Alignment.TopCenter)
                .windowInsetsPadding(WindowInsets.statusBars)
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            StudioGlassPill(shape = CircleShape) {
                IconButton(
                    onClick = onClose,
                    modifier = Modifier.testTag("camera_close_button")
                ) {
                    Icon(
                        imageVector = Icons.Filled.Close,
                        contentDescription = stringResource(R.string.cd_close),
                        tint = Color.White
                    )
                }
            }

            // Live detection status pill
            AnimatedVisibility(
                visible = cameraError == null,
                enter = fadeIn(),
                exit = fadeOut()
            ) {
                val detected = smoothedQuad != null
                val autoTag = if (scanMode != ScanMode.BOOK) {
                    if (autoCapture) " · Auto ON" else " · Manual"
                } else ""
                val modeText = when {
                    scanMode == ScanMode.BOOK -> "Book Spread — align spine"
                    detected && autoCapture && displayStableFrames > 0 -> "Hold steady (${displayStableFrames}/5)..."
                    scanMode == ScanMode.ID_CARD && detected -> {
                        if (idSide == "BACK") "Back detected$autoTag" else "Front detected$autoTag"
                    }
                    scanMode == ScanMode.ID_CARD -> {
                        if (idSide == "BACK") "Align Back Side$autoTag" else "Align Front Side$autoTag"
                    }
                    detected -> "${stringResource(R.string.camera_page_detected)}$autoTag"
                    else -> "${stringResource(R.string.camera_align_hint)}$autoTag"
                }
                Surface(
                    color = if (detected && detectedConfidence >= 0.50f) BrandButtonMid else StudioGlass,
                    shape = RoundedCornerShape(100.dp)
                ) {
                    Text(
                        text = modeText,
                        style = MaterialTheme.typography.labelMedium,
                        color = Color.White,
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 7.dp)
                    )
                }
            }

            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                StudioGlassPill(shape = CircleShape) {
                    IconButton(
                        onClick = { autoCapture = !autoCapture },
                        modifier = Modifier.testTag("camera_autocapture_button")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.AutoAwesome,
                            contentDescription = "Toggle auto capture",
                            tint = if (autoCapture) ScannerAccentLight else Color.White.copy(alpha = 0.55f),
                            modifier = Modifier.size(19.dp)
                        )
                    }
                }
                StudioGlassPill(shape = CircleShape) {
                    IconButton(
                        onClick = { showGrid = !showGrid },
                        modifier = Modifier.testTag("camera_grid_button")
                    ) {
                        Icon(
                            imageVector = if (showGrid) Icons.Filled.GridOn else Icons.Filled.GridOff,
                            contentDescription = stringResource(R.string.cd_grid),
                            tint = Color.White,
                            modifier = Modifier.size(19.dp)
                        )
                    }
                }
                if (hasFlash) {
                    StudioGlassPill(shape = CircleShape) {
                        IconButton(
                            onClick = { flashEnabled = !flashEnabled },
                            modifier = Modifier.testTag("camera_flash_button")
                        ) {
                            Icon(
                                imageVector = if (flashEnabled) Icons.Filled.FlashOn else Icons.Filled.FlashOff,
                                contentDescription = stringResource(R.string.cd_flash),
                                tint = if (flashEnabled) ScannerAccentLight else Color.White,
                                modifier = Modifier.size(19.dp)
                            )
                        }
                    }
                }
            }
        }

        // Zoom preset chips right above shutter deck
        if (cameraError == null) {
            Row(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(bottom = 138.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                listOf(1f to "1×", 1.5f to "1.5×", 2f to "2×").forEach { (ratio, label) ->
                    val active = zoomRatio == ratio
                    Surface(
                        onClick = { zoomRatio = ratio },
                        shape = RoundedCornerShape(999.dp),
                        color = if (active) BrandButtonMid else StudioGlass
                    ) {
                        Box(
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = label,
                                style = MaterialTheme.typography.labelSmall,
                                color = Color.White
                            )
                        }
                    }
                }
            }
        }

        // Bottom shutter control deck
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .align(Alignment.BottomCenter)
                .background(StudioVoid.copy(alpha = 0.72f))
                .windowInsetsPadding(WindowInsets.navigationBars)
                .padding(horizontal = 28.dp, vertical = 22.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            // Import from Photo Picker (zero-permission)
            StudioGlassPill(
                shape = RoundedCornerShape(16.dp),
                onClick = onImportClick,
                modifier = Modifier
                    .size(54.dp)
                    .testTag("camera_import_button")
            ) {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = Icons.Outlined.PhotoLibrary,
                        contentDescription = stringResource(R.string.cd_import_photo),
                        tint = Color.White,
                        modifier = Modifier.size(24.dp)
                    )
                }
            }

            // Shutter button (clean solid white with crisp ring)
            val shutterInteraction = remember { MutableInteractionSource() }
            val flashAlpha by animateFloatAsState(
                targetValue = if (isCapturing) 0.42f else 0f,
                animationSpec = tween(120),
                label = "shutter_flash"
            )
            Box(
                modifier = Modifier
                    .size(76.dp)
                    .clip(CircleShape)
                    .border(3.dp, Color.White.copy(alpha = 0.9f), CircleShape)
                    .padding(6.dp)
                    .clip(CircleShape)
                    .background(if (cameraError != null || isCapturing) Color.Gray else Color.White)
                    .clickable(
                        interactionSource = shutterInteraction,
                        indication = null,
                        enabled = cameraError == null && !isCapturing
                    ) {
                        triggerCapture()
                    }
                    .testTag("camera_shutter_button"),
                contentAlignment = Alignment.Center
            ) {
                if (flashAlpha > 0.01f) {
                    Box(modifier = Modifier.fillMaxSize().background(Color.White.copy(alpha = flashAlpha)))
                }
                if (isCapturing) {
                    CircularProgressIndicator(
                        color = StudioVoid,
                        strokeWidth = 2.5.dp,
                        modifier = Modifier.size(26.dp)
                    )
                }
            }

            // Right slot: Camera switch when supported, or page stack thumbnail
            if (canSwitchCamera && existingPageCount == 0) {
                StudioGlassPill(
                    shape = CircleShape,
                    onClick = {
                        lensFacing = if (lensFacing == CameraSelector.LENS_FACING_BACK) {
                            CameraSelector.LENS_FACING_FRONT
                        } else {
                            CameraSelector.LENS_FACING_BACK
                        }
                    },
                    modifier = Modifier
                        .size(54.dp)
                        .testTag("camera_switch_button")
                ) {
                    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Outlined.Cameraswitch,
                            contentDescription = "Switch camera",
                            tint = Color.White,
                            modifier = Modifier.size(24.dp)
                        )
                    }
                }
            } else if (existingPageCount > 0) {
                val stackReq = rememberImageRequest(lastPageThumbnailPath, 54.dp, 54.dp)
                Box(
                    modifier = Modifier
                        .size(54.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .border(1.5.dp, ScannerAccentLight, RoundedCornerShape(12.dp))
                        .clickable(onClick = onOpenDocumentPages)
                        .testTag("camera_pages_thumbnail")
                ) {
                    if (stackReq != null) {
                        AsyncImage(
                            model = stackReq,
                            contentDescription = "$existingPageCount pages scanned",
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize()
                        )
                    } else {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .background(StudioGlass)
                        )
                    }
                    Box(
                        modifier = Modifier
                            .align(Alignment.BottomEnd)
                            .padding(3.dp)
                            .clip(CircleShape)
                            .background(BrandButtonMid)
                            .padding(horizontal = 6.dp, vertical = 1.dp)
                    ) {
                        Text(
                            text = "$existingPageCount",
                            style = MaterialTheme.typography.labelSmall,
                            color = Color.White
                        )
                    }
                }
            } else {
                Spacer(Modifier.size(54.dp))
            }
        }

        // Immediate Capture Confirmation Preview Overlay (Retake / Confirm)
        capturedPreviewFile?.let { file ->
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(StudioVoid)
            ) {
                AsyncImage(
                    model = file,
                    contentDescription = "Captured photo preview",
                    contentScale = ContentScale.Fit,
                    modifier = Modifier
                        .fillMaxSize()
                        .windowInsetsPadding(WindowInsets.statusBars)
                        .padding(top = 64.dp, bottom = 116.dp, start = 12.dp, end = 12.dp)
                )
                StudioGlassPill(
                    shape = RoundedCornerShape(999.dp),
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .windowInsetsPadding(WindowInsets.statusBars)
                        .padding(top = 14.dp)
                ) {
                    Text(
                        text = if (scanMode == ScanMode.ID_CARD) {
                            if (idSide == "BACK") "Preview Back Side" else "Preview Front Side"
                        } else "Preview Capture",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.SemiBold,
                        color = Color.White,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
                    )
                }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .align(Alignment.BottomCenter)
                        .background(StudioVoid.copy(alpha = 0.88f))
                        .windowInsetsPadding(WindowInsets.navigationBars)
                        .padding(horizontal = 20.dp, vertical = 18.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    OutlinedButton(
                        onClick = {
                            val toDelete = capturedPreviewFile
                            capturedPreviewFile = null
                            capturedPreviewQuad = null
                            hasAutoCapturedRef.set(false)
                            displayStableFrames = 0
                            if (toDelete != null) runCatching { toDelete.delete() }
                        },
                        shape = RoundedCornerShape(14.dp),
                        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.4f)),
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = Color.White),
                        modifier = Modifier.weight(1f).height(52.dp).testTag("camera_retake_button")
                    ) {
                        Icon(Icons.Outlined.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("Retake")
                    }
                    Button(
                        onClick = {
                            val confirmed = capturedPreviewFile ?: return@Button
                            val q = capturedPreviewQuad
                            capturedPreviewFile = null
                            capturedPreviewQuad = null
                            onCaptured(confirmed, q)
                        },
                        shape = RoundedCornerShape(14.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = com.example.ui.theme.BrandButtonMid,
                            contentColor = Color.White
                        ),
                        modifier = Modifier.weight(1.3f).height(52.dp).testTag("camera_confirm_button")
                    ) {
                        Icon(Icons.Outlined.Check, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("Confirm & Crop", fontWeight = FontWeight.SemiBold)
                    }
                }
            }
        }
    }
}

@Composable
private fun LiveScannerOverlay(
    detectedQuad: CropQuad?,
    confidence: Float,
    uprightFrameWidth: Int,
    uprightFrameHeight: Int,
    showGrid: Boolean,
    scanMode: ScanMode,
    focusPoint: Offset? = null,
    modifier: Modifier = Modifier
) {
    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height

        if (showGrid) {
            val gridColor = Color.White.copy(alpha = 0.16f)
            drawLine(gridColor, Offset(w / 3f, 0f), Offset(w / 3f, h), strokeWidth = 1f)
            drawLine(gridColor, Offset(w * 2f / 3f, 0f), Offset(w * 2f / 3f, h), strokeWidth = 1f)
            drawLine(gridColor, Offset(0f, h / 3f), Offset(w, h / 3f), strokeWidth = 1f)
            drawLine(gridColor, Offset(0f, h * 2f / 3f), Offset(w, h * 2f / 3f), strokeWidth = 1f)
        }

        if (scanMode == ScanMode.BOOK) {
            drawLine(
                color = ScannerAccentLight.copy(alpha = 0.9f),
                start = Offset(w * 0.5f, h * 0.12f),
                end = Offset(w * 0.5f, h * 0.84f),
                strokeWidth = 2.5.dp.toPx(),
                pathEffect = PathEffect.dashPathEffect(floatArrayOf(18f, 12f), 0f)
            )
        } else if (scanMode == ScanMode.ID_CARD && detectedQuad == null) {
            val cardW = w * 0.82f
            val cardH = cardW / 1.586f
            val left = (w - cardW) * 0.5f
            val top = (h - cardH) * 0.45f
            drawRoundRect(
                color = Color.White.copy(alpha = 0.65f),
                topLeft = Offset(left, top),
                size = ComposeSize(cardW, cardH),
                cornerRadius = CornerRadius(14.dp.toPx(), 14.dp.toPx()),
                style = Stroke(width = 2.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(14f, 10f), 0f))
            )
        }

        if (detectedQuad != null) {
            val mapped = mapNormalizedFrameQuadToView(
                quad = detectedQuad,
                frameW = uprightFrameWidth,
                frameH = uprightFrameHeight,
                viewW = w,
                viewH = h
            )
            val tl = mapped[0]
            val tr = mapped[1]
            val br = mapped[2]
            val bl = mapped[3]
            val outlineColor = if (confidence >= 0.50f) Color(0xFF73B798) else ScannerAccentLight

            val path = Path().apply {
                moveTo(tl.x, tl.y)
                lineTo(tr.x, tr.y)
                lineTo(br.x, br.y)
                lineTo(bl.x, bl.y)
                close()
            }
            drawPath(path, color = outlineColor.copy(alpha = 0.18f))
            drawPath(
                path,
                color = outlineColor,
                style = Stroke(width = 3.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
            )
            listOf(tl, tr, br, bl).forEach { corner ->
                drawCircle(color = Color.White, radius = 6.dp.toPx(), center = corner)
                drawCircle(
                    color = outlineColor,
                    radius = 6.dp.toPx(),
                    center = corner,
                    style = Stroke(width = 2.dp.toPx())
                )
            }
        } else {
            // Subtle framing corner brackets
            val padX = w * 0.11f
            val padY = h * 0.18f
            val len = 28.dp.toPx()
            val bracketColor = Color.White.copy(alpha = 0.6f)
            val sw = 2.5.dp.toPx()

            drawLine(bracketColor, Offset(padX, padY), Offset(padX + len, padY), sw, StrokeCap.Round)
            drawLine(bracketColor, Offset(padX, padY), Offset(padX, padY + len), sw, StrokeCap.Round)
            drawLine(bracketColor, Offset(w - padX, padY), Offset(w - padX - len, padY), sw, StrokeCap.Round)
            drawLine(bracketColor, Offset(w - padX, padY), Offset(w - padX, padY + len), sw, StrokeCap.Round)
            drawLine(bracketColor, Offset(padX, h - padY), Offset(padX + len, h - padY), sw, StrokeCap.Round)
            drawLine(bracketColor, Offset(padX, h - padY), Offset(padX, h - padY - len), sw, StrokeCap.Round)
            drawLine(bracketColor, Offset(w - padX, h - padY), Offset(w - padX - len, h - padY), sw, StrokeCap.Round)
            drawLine(bracketColor, Offset(w - padX, h - padY), Offset(w - padX, h - padY - len), sw, StrokeCap.Round)
        }

        // Tap-to-focus metering ring feedback
        focusPoint?.let { fp ->
            drawCircle(
                color = ScannerAccentLight,
                radius = 28.dp.toPx(),
                center = fp,
                style = Stroke(width = 2.dp.toPx())
            )
            drawCircle(
                color = Color.White.copy(alpha = 0.7f),
                radius = 3.dp.toPx(),
                center = fp
            )
        }
    }
}

@Composable
private fun CameraPermissionFallback(
    onRequestPermission: () -> Unit,
    onOpenSettings: () -> Unit,
    onImportClick: () -> Unit,
    onClose: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .windowInsetsPadding(WindowInsets.statusBars)
            .windowInsetsPadding(WindowInsets.navigationBars)
            .padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Row(modifier = Modifier.fillMaxWidth()) {
            IconButton(
                onClick = onClose,
                modifier = Modifier.testTag("permission_close_button")
            ) {
                Icon(
                    imageVector = Icons.Filled.Close,
                    contentDescription = stringResource(R.string.cd_close),
                    tint = Color.White
                )
            }
        }
        Spacer(Modifier.weight(1f))
        Surface(
            color = StudioGlass,
            shape = CircleShape,
            modifier = Modifier.size(80.dp)
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = Icons.Filled.CameraAlt,
                    contentDescription = null,
                    tint = ScannerAccentLight,
                    modifier = Modifier.size(36.dp)
                )
            }
        }
        Spacer(Modifier.height(22.dp))
        Text(
            text = stringResource(R.string.camera_permission_title),
            style = MaterialTheme.typography.headlineSmall,
            color = Color.White,
            textAlign = TextAlign.Center
        )
        Spacer(Modifier.height(10.dp))
        Text(
            text = stringResource(R.string.camera_permission_body),
            style = MaterialTheme.typography.bodyLarge,
            color = Color.White.copy(alpha = 0.72f),
            textAlign = TextAlign.Center
        )
        Spacer(Modifier.height(28.dp))
        Button(
            onClick = onRequestPermission,
            shape = RoundedCornerShape(16.dp),
            colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary),
            modifier = Modifier
                .fillMaxWidth()
                .testTag("grant_camera_button")
        ) {
            Text(stringResource(R.string.action_grant_camera))
        }
        Spacer(Modifier.height(10.dp))
        OutlinedButton(
            onClick = onImportClick,
            shape = RoundedCornerShape(16.dp),
            border = BorderStroke(1.dp, Color.White.copy(alpha = 0.28f)),
            modifier = Modifier
                .fillMaxWidth()
                .testTag("permission_import_button")
        ) {
            Icon(Icons.Outlined.PhotoLibrary, null, tint = Color.White, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(8.dp))
            Text("Import from Photos", color = Color.White)
        }
        Spacer(Modifier.height(6.dp))
        androidx.compose.material3.TextButton(onClick = onOpenSettings) {
            Text(
                stringResource(R.string.action_open_settings),
                color = Color.White.copy(alpha = 0.7f)
            )
        }
        Spacer(Modifier.weight(1f))
    }
}

private class GrayBufferHolder {
    var array: IntArray = IntArray(0)
    fun obtain(size: Int): IntArray {
        if (array.size < size) array = IntArray(size)
        return array
    }
}

private data class FrameAnalysisResult(
    val detection: QuadDetection,
    val uprightSize: Size
)

/**
 * Extracts a downsampled upright grayscale luminance array from CameraX Y-plane
 * reusing a single buffer to eliminate per-frame GC pauses during live scanning.
 */
private fun analyzeProxyForQuad(proxy: ImageProxy, holder: GrayBufferHolder): FrameAnalysisResult? {
    val plane = proxy.planes.firstOrNull() ?: return null
    val buffer = plane.buffer
    val srcW = proxy.width
    val srcH = proxy.height
    if (srcW <= 0 || srcH <= 0) return null
    val rowStride = plane.rowStride
    val pixelStride = plane.pixelStride
    val rotation = ((proxy.imageInfo.rotationDegrees % 360) + 360) % 360

    val maxSide = 220
    val scale = maxSide.toFloat() / max(srcW, srcH).toFloat()
    val dw = (srcW * scale).toInt().coerceAtLeast(36)
    val dh = (srcH * scale).toInt().coerceAtLeast(36)

    val gray = holder.obtain(dw * dh)
    val limit = buffer.limit()
    for (y in 0 until dh) {
        val sy = (y / scale).toInt().coerceAtMost(srcH - 1)
        val rowOff = sy * rowStride
        for (x in 0 until dw) {
            val sx = (x / scale).toInt().coerceAtMost(srcW - 1)
            val idx = rowOff + sx * pixelStride
            gray[y * dw + x] = if (idx in 0 until limit) buffer.get(idx).toInt() and 0xFF else 0
        }
    }

    val raw = EdgeDetector.detectFromGrayscaleWithConfidence(gray, dw, dh) ?: return null
    val rotatedQuad = rotateQuadToDisplay(raw.quad, rotation)
    val uprightSize = if (rotation == 90 || rotation == 270) Size(srcH, srcW) else Size(srcW, srcH)
    return FrameAnalysisResult(
        detection = QuadDetection(rotatedQuad, raw.confidence),
        uprightSize = uprightSize
    )
}

/**
 * Maps a normalized [0..1] quad in upright analysis-frame coordinates onto PreviewView
 * coordinates accounting for ScaleType.FILL_CENTER center-cropping.
 */
private fun mapNormalizedFrameQuadToView(
    quad: CropQuad,
    frameW: Int,
    frameH: Int,
    viewW: Float,
    viewH: Float
): List<Offset> {
    if (frameW <= 0 || frameH <= 0 || viewW <= 0f || viewH <= 0f) {
        return quad.asList().map { Offset(it.x * viewW, it.y * viewH) }
    }
    val scale = max(viewW / frameW.toFloat(), viewH / frameH.toFloat())
    val scaledW = frameW * scale
    val scaledH = frameH * scale
    val offsetX = (viewW - scaledW) * 0.5f
    val offsetY = (viewH - scaledH) * 0.5f
    return quad.asList().map { p ->
        Offset(
            x = (p.x * scaledW + offsetX).coerceIn(0f, viewW),
            y = (p.y * scaledH + offsetY).coerceIn(0f, viewH)
        )
    }
}

private fun rotateQuadToDisplay(quad: CropQuad, rotationDegrees: Int): CropQuad {
    fun rot(p: NormPoint): NormPoint = when (((rotationDegrees % 360) + 360) % 360) {
        90 -> NormPoint(1f - p.y, p.x)
        180 -> NormPoint(1f - p.x, 1f - p.y)
        270 -> NormPoint(p.y, 1f - p.x)
        else -> p
    }
    return CropQuad.orderPoints(quad.asList().map(::rot))
}
