package com.example

import android.content.Intent
import android.os.Bundle
import androidx.activity.SystemBarStyle
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import android.app.Activity
import android.content.Context
import android.net.Uri
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContract
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Build
import androidx.compose.material.icons.outlined.DocumentScanner
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.rounded.Build
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.FloatingActionButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.cloud.AuthManager
import com.example.model.ScanMode
import com.example.model.ThemePreference
import com.example.security.AppLockHelper
import com.example.ui.FolioViewModel
import com.example.ui.ScreenRoute
import com.example.ui.UiEvent
import com.example.ui.screens.AboutScreen
import com.example.ui.screens.AudioEditorScreen
import com.example.ui.screens.CameraScreen
import com.example.ui.screens.CloudBackupScreen
import com.example.ui.screens.CropScreen
import com.example.ui.screens.DocumentScreen
import com.example.ui.screens.EnhanceScreen
import com.example.ui.screens.ExportSheet
import com.example.imaging.MlKitDocumentScannerHelper
import com.example.ui.screens.FileCompressorScreen
import com.example.ui.screens.FileConverterScreen
import com.example.ui.screens.GalleryComposerScreen
import com.example.ui.screens.HomeScreen
import com.example.ui.screens.IdCardPreviewScreen
import com.example.ui.screens.IdCardSetupScreen
import com.example.ui.screens.ImageToolsScreen
import com.example.ui.screens.LibraryScreen
import com.example.ui.screens.MarkupScreen
import com.example.ui.screens.OcrEditorScreen
import com.example.ui.screens.PagePreviewScreen
import com.example.ui.screens.PdfPreviewScreen
import com.example.ui.screens.SettingsScreen
import com.example.ui.screens.SignatureScreen
import com.example.ui.screens.ToolsScreen
import com.example.ui.screens.WatermarkScreen
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.navigationBarsPadding
import com.example.ui.theme.FloatingLiquidNavBar
import com.example.ui.theme.FolioTheme
import com.example.ui.theme.GlassNavItem
import com.example.ui.theme.LiquidGlassBackdrop
import com.example.ui.theme.LiquidGlassFab
import com.example.ui.theme.LiquidProcessingOverlay
import com.example.ui.theme.rememberReducedMotion
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch

class MainActivity : FragmentActivity() {

    private val viewModel: FolioViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        if (savedInstanceState == null) {
            handleIncomingPdfIntent(intent)
        }

        setContent {
            val settings by viewModel.settings.collectAsStateWithLifecycle()
            val darkTheme = when (settings.themePreference) {
                ThemePreference.SYSTEM -> isSystemInDarkTheme()
                ThemePreference.LIGHT -> false
                ThemePreference.DARK -> true
            }

            DisposableEffect(darkTheme) {
                enableEdgeToEdge(
                    statusBarStyle = if (darkTheme) {
                        SystemBarStyle.dark(android.graphics.Color.TRANSPARENT)
                    } else {
                        SystemBarStyle.light(android.graphics.Color.TRANSPARENT, android.graphics.Color.TRANSPARENT)
                    },
                    navigationBarStyle = if (darkTheme) {
                        SystemBarStyle.dark(android.graphics.Color.TRANSPARENT)
                    } else {
                        SystemBarStyle.light(android.graphics.Color.TRANSPARENT, android.graphics.Color.TRANSPARENT)
                    }
                )
                onDispose { }
            }

            // Silent Google check if previously authorized (non-blocking)
            LaunchedEffect(Unit) {
                AuthManager.attemptAutoSignIn(this@MainActivity)
            }

            // Optional App Lock gate
            val deviceAuthAvailable = remember { AppLockHelper.isDeviceAuthAvailable(this@MainActivity) }
            var unlocked by rememberSaveable { mutableStateOf(!settings.appLockEnabled || !deviceAuthAvailable) }
            var lockError by remember { mutableStateOf<String?>(null) }

            LaunchedEffect(settings.appLockEnabled) {
                if (!settings.appLockEnabled) unlocked = true
            }

            FolioTheme(darkTheme = darkTheme) {
                if (!unlocked && settings.appLockEnabled && deviceAuthAvailable) {
                    AppLockGateScreen(
                        errorMessage = lockError,
                        onUnlockClick = {
                            lockError = null
                            AppLockHelper.authenticate(
                                activity = this@MainActivity,
                                onSuccess = { unlocked = true },
                                onError = { msg -> lockError = msg }
                            )
                        }
                    )
                } else {
                    DocifyAppRoot(
                        viewModel = viewModel,
                        deviceAuthAvailable = deviceAuthAvailable,
                        onShareFile = { file, mime, title ->
                            runCatching {
                                val uri = FileProvider.getUriForFile(
                                    this@MainActivity,
                                    "${packageName}.fileprovider",
                                    file
                                )
                                val intent = Intent(Intent.ACTION_SEND).apply {
                                    type = mime
                                    putExtra(Intent.EXTRA_STREAM, uri)
                                    putExtra(Intent.EXTRA_SUBJECT, title)
                                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                                }
                                startActivity(Intent.createChooser(intent, "Share $title"))
                            }.onFailure {
                                android.widget.Toast.makeText(
                                    this@MainActivity,
                                    "Could not share this file. Try saving a copy first.",
                                    android.widget.Toast.LENGTH_SHORT
                                ).show()
                            }
                        }
                    )
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleIncomingPdfIntent(intent)
    }

    private fun handleIncomingPdfIntent(intent: Intent?) {
        if (intent?.action == Intent.ACTION_VIEW) {
            val uri = intent.data ?: return
            val mime = intent.type ?: runCatching { contentResolver.getType(uri) }.getOrNull()
            if (mime.equals("application/pdf", ignoreCase = true) ||
                uri.toString().lowercase().contains(".pdf")
            ) {
                viewModel.openPdfInViewer(uri)
            }
        }
    }
}

@Composable
private fun AppLockGateScreen(
    errorMessage: String?,
    onUnlockClick: () -> Unit
) {
    LaunchedEffect(Unit) { onUnlockClick() }
    Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        Column(
            modifier = Modifier.fillMaxSize().padding(32.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Image(
                painter = painterResource(id = R.drawable.ic_docify_logo),
                contentDescription = "Docify logo",
                contentScale = ContentScale.Fit,
                modifier = Modifier.size(76.dp)
            )
            Spacer(modifier = Modifier.height(16.dp))
            Text("Docify is locked", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                errorMessage ?: "Verify your identity to access your documents.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(modifier = Modifier.height(24.dp))
            Button(onClick = onUnlockClick, shape = RoundedCornerShape(14.dp)) {
                Text("Unlock Docify")
            }
        }
    }
}

@Composable
private fun DocifyAppRoot(
    viewModel: FolioViewModel,
    deviceAuthAvailable: Boolean,
    onShareFile: (java.io.File, String, String) -> Unit
) {
    val route by viewModel.route.collectAsStateWithLifecycle()
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val allDocs by viewModel.allDocuments.collectAsStateWithLifecycle()
    val filteredDocs by viewModel.filteredDocuments.collectAsStateWithLifecycle()
    val folders by viewModel.folders.collectAsStateWithLifecycle()
    val draft by viewModel.draft.collectAsStateWithLifecycle()
    val searchQuery by viewModel.searchQuery.collectAsStateWithLifecycle()
    val libraryTab by viewModel.libraryTab.collectAsStateWithLifecycle()
    val selectedFolderId by viewModel.selectedFolderId.collectAsStateWithLifecycle()
    val sortOption by viewModel.sortOption.collectAsStateWithLifecycle()
    val isGridView by viewModel.isGridView.collectAsStateWithLifecycle()
    val pendingEdit by viewModel.pendingEdit.collectAsStateWithLifecycle()
    val idCardSession by viewModel.idCardSession.collectAsStateWithLifecycle()
    val gallerySession by viewModel.gallerySession.collectAsStateWithLifecycle()
    val pdfPreviewState by viewModel.pdfPreviewState.collectAsStateWithLifecycle()
    val isProcessing by viewModel.isProcessing.collectAsStateWithLifecycle()
    val processingLabel by viewModel.processingLabel.collectAsStateWithLifecycle()
    val ocrRunning by viewModel.ocrRunning.collectAsStateWithLifecycle()
    val exportDocId by viewModel.showExportSheetForDocId.collectAsStateWithLifecycle()
    val exportOptions by viewModel.pendingExportOptions.collectAsStateWithLifecycle()
    val authState by AuthManager.state.collectAsStateWithLifecycle()
    val cloudDocs by viewModel.cloudDocuments.collectAsStateWithLifecycle()
    val backupProgress by viewModel.backupProgress.collectAsStateWithLifecycle()
    val backupStats by viewModel.backupStats.collectAsStateWithLifecycle()
    val isCloudLoading by viewModel.isCloudLoading.collectAsStateWithLifecycle()
    val toolsResult by viewModel.toolsResult.collectAsStateWithLifecycle()
    val canUndo by viewModel.canUndo.collectAsStateWithLifecycle()
    val canRedo by viewModel.canRedo.collectAsStateWithLifecycle()

    val documentsLoaded by viewModel.documentsLoaded.collectAsStateWithLifecycle()
    val storageBreakdown by viewModel.storageBreakdown.collectAsStateWithLifecycle()
    val canUndoEnhance by viewModel.canUndoEnhance.collectAsStateWithLifecycle()
    val canRedoEnhance by viewModel.canRedoEnhance.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    val context = androidx.compose.ui.platform.LocalContext.current
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    var pendingRawSaveFile by remember { mutableStateOf<java.io.File?>(null) }

    val galleryLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickMultipleVisualMedia(maxItems = 25)
    ) { uris ->
        val targetDocId = viewModel.pendingGalleryDocId
        viewModel.pendingGalleryDocId = null
        if (uris.isNotEmpty()) viewModel.onGalleryImagesPicked(uris, targetDocumentId = targetDocId)
    }

    val imagesToPdfLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickMultipleVisualMedia(maxItems = 40)
    ) { uris ->
        if (uris.isNotEmpty()) viewModel.onGalleryImagesPicked(uris, asDirectPdfDoc = true)
    }

    val pdfImportLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) viewModel.onPdfPickedForImport(uri)
    }

    val pdfViewerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) viewModel.openPdfInViewer(uri)
    }

    val mlKitScannerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartIntentSenderForResult()
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            val uris = MlKitDocumentScannerHelper.extractScannedImageUris(result.data)
            if (uris.isNotEmpty()) {
                viewModel.onMlKitPagesScanned(
                    uris = uris,
                    forIdCard = viewModel.pendingMlKitForIdCard,
                    targetDocumentId = viewModel.pendingMlKitTargetDocId
                )
            }
        }
    }

    val saveFileLauncher = rememberLauncherForActivityResult(
        contract = CreateDocumentWithMimeContract()
    ) { uri ->
        val rawFile = pendingRawSaveFile
        pendingRawSaveFile = null
        val targetDocId = viewModel.pendingSaveDocId
        viewModel.pendingSaveDocId = -1L
        if (uri != null && rawFile != null && rawFile.exists()) {
            scope.launch(kotlinx.coroutines.Dispatchers.IO) {
                val ok = runCatching {
                    context.contentResolver.openOutputStream(uri)?.use { out ->
                        rawFile.inputStream().use { input -> input.copyTo(out) }
                    } != null
                }.getOrDefault(false)
                snackbarHostState.showSnackbar(if (ok) "Saved ${rawFile.name}" else "Could not save file")
            }
        } else if (uri != null && targetDocId > 0L) {
            viewModel.writeExportToUri(targetDocId, uri)
        }
    }

    val onSaveRawFile: (java.io.File, String, String) -> Unit = { file, suggestedName, mime ->
        pendingRawSaveFile = file
        saveFileLauncher.launch(suggestedName to mime)
    }
    val onShowToast: (String) -> Unit = { msg ->
        scope.launch { snackbarHostState.showSnackbar(msg) }
    }

    LaunchedEffect(Unit) {
        viewModel.events.collectLatest { event ->
            when (event) {
                is UiEvent.ShowMessage -> snackbarHostState.showSnackbar(event.message)
                is UiEvent.ShareFile -> onShareFile(event.file, event.mimeType, event.title)
                is UiEvent.ShareText -> {
                    runCatching {
                        val intent = Intent(Intent.ACTION_SEND).apply {
                            type = "text/plain"
                            putExtra(Intent.EXTRA_SUBJECT, event.title)
                            putExtra(Intent.EXTRA_TEXT, event.text)
                        }
                        context.startActivity(Intent.createChooser(intent, "Share ${event.title}"))
                    }
                }
                is UiEvent.RequestSaveFile -> {
                    viewModel.pendingSaveDocId = event.docId
                    saveFileLauncher.launch(event.suggestedName to event.mimeType)
                }
                is UiEvent.RequestSaveRawFile -> {
                    pendingRawSaveFile = event.file
                    saveFileLauncher.launch(event.suggestedName to event.mimeType)
                }
                is UiEvent.LaunchGalleryPicker -> {
                    galleryLauncher.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                }
                is UiEvent.LaunchImagesToPdfPicker -> {
                    imagesToPdfLauncher.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                }
                is UiEvent.LaunchPdfImportPicker -> {
                    pdfImportLauncher.launch(arrayOf("application/pdf"))
                }
                is UiEvent.LaunchPdfViewerPicker -> {
                    pdfViewerLauncher.launch(arrayOf("application/pdf"))
                }
                is UiEvent.LaunchMlKitScanner -> {
                    val hostActivity = context as? Activity
                    if (hostActivity == null) {
                        viewModel.startCameraScan(
                            mode = if (event.forIdCard) ScanMode.ID_CARD else ScanMode.DOCUMENT,
                            targetDocumentId = event.targetDocumentId
                        )
                    } else {
                        MlKitDocumentScannerHelper.requestScannerIntent(
                            activity = hostActivity,
                            pageLimit = event.pageLimit,
                            galleryImportAllowed = true,
                            onReady = { sender ->
                                runCatching {
                                    mlKitScannerLauncher.launch(IntentSenderRequest.Builder(sender).build())
                                }.onFailure {
                                    viewModel.startCameraScan(
                                        mode = if (event.forIdCard) ScanMode.ID_CARD else ScanMode.DOCUMENT,
                                        targetDocumentId = event.targetDocumentId
                                    )
                                }
                            },
                            onUnavailable = {
                                viewModel.startCameraScan(
                                    mode = if (event.forIdCard) ScanMode.ID_CARD else ScanMode.DOCUMENT,
                                    targetDocumentId = event.targetDocumentId
                                )
                            }
                        )
                    }
                }
            }
        }
    }

    val showBottomBar = route is ScreenRoute.Home || route is ScreenRoute.Library ||
        route is ScreenRoute.Tools || route is ScreenRoute.Settings

    val showScanFab = route is ScreenRoute.Home || route is ScreenRoute.Library
    val reducedMotion = rememberReducedMotion()

    fun routeRank(r: ScreenRoute): Int = when (r) {
        is ScreenRoute.Home -> 0
        is ScreenRoute.Library -> 1
        is ScreenRoute.Tools -> 2
        is ScreenRoute.Settings -> 3
        is ScreenRoute.Backup -> 10
        is ScreenRoute.About -> 10
        is ScreenRoute.ImageTools, is ScreenRoute.AudioEditor, is ScreenRoute.Converter, is ScreenRoute.Compressor -> 11
        is ScreenRoute.IdCardSetup -> 12
        is ScreenRoute.IdCardPreview -> 13
        is ScreenRoute.GalleryCompose -> 13
        is ScreenRoute.PdfPreview -> 19
        is ScreenRoute.Document -> 14
        is ScreenRoute.PagePreview -> 15
        is ScreenRoute.OcrEditor -> 16
        is ScreenRoute.Watermark -> 17
        is ScreenRoute.SignatureStudio, is ScreenRoute.Markup -> 18
        is ScreenRoute.Camera -> 20
        is ScreenRoute.Crop -> 21
        is ScreenRoute.Enhance -> 22
    }

    LiquidGlassBackdrop(animate = showBottomBar) {
        Box(modifier = Modifier.fillMaxSize()) {
            Scaffold(
                containerColor = Color.Transparent,
                snackbarHost = {
                    SnackbarHost(
                        hostState = snackbarHostState,
                        modifier = Modifier.padding(bottom = if (showBottomBar) 96.dp else 12.dp)
                    )
                }
            ) { innerPadding ->
                val isImmersive = route is ScreenRoute.Camera || route is ScreenRoute.Crop || route is ScreenRoute.Enhance
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(
                            top = if (isImmersive) 0.dp else innerPadding.calculateTopPadding(),
                            bottom = if (showBottomBar || isImmersive) 0.dp else innerPadding.calculateBottomPadding()
                        )
                ) {
                    AnimatedContent(
                        targetState = route,
                        transitionSpec = {
                            if (reducedMotion) {
                                fadeIn(tween(0)) togetherWith fadeOut(tween(0))
                            } else {
                                fadeIn(tween(140)) togetherWith fadeOut(tween(110))
                            }
                        },
                        label = "docify_route_transition"
                    ) { current ->
                        when (current) {
                    is ScreenRoute.Home -> HomeScreen(
                        recentDocuments = allDocs,
                        searchQuery = searchQuery,
                        isGridView = isGridView,
                        draft = draft,
                        isSignedIn = authState.user != null,
                        lastBackupAt = settings.lastBackupAt,
                        onSearchChange = viewModel::onSearchQueryChange,
                        onToggleGridView = viewModel::toggleGridView,
                        onScanDocument = { viewModel.startSmartScanner(ScanMode.DOCUMENT) },
                        onQuickScan = { viewModel.startCameraScan(ScanMode.QUICK_SCAN) },
                        onIdCardScan = viewModel::startIdCardWorkflow,
                        onBookScan = { viewModel.startCameraScan(ScanMode.BOOK) },
                        onImportGallery = { viewModel.pendingGalleryDocId = null; viewModel.requestGalleryImport() },
                        onImportPdf = viewModel::requestPdfImport,
                        onOpenImageTools = viewModel::openImageTools,
                        onOpenAudioEditor = viewModel::openAudioEditor,
                        onOpenConverter = viewModel::openConverter,
                        onOpenCompressor = viewModel::openCompressor,
                        onOpenSignatureStudio = { viewModel.openSignatureStudio() },
                        userDisplayName = authState.user?.displayName,
                        totalStorageBytes = storageBreakdown.totalBytes,
                        onOpenDocument = viewModel::openDocument,
                        onToggleFavorite = viewModel::toggleFavorite,
                        onOpenSettings = { viewModel.navigateToTab(ScreenRoute.Settings) },
                        onOpenBackup = viewModel::openBackupScreen,
                        onSeeAllLibrary = { viewModel.navigateToTab(ScreenRoute.Library) },
                        onResumeDraft = viewModel::resumeDraft,
                        onDiscardDraft = viewModel::discardDraft
                    )

                    is ScreenRoute.Library -> LibraryScreen(
                        documents = filteredDocs,
                        folders = folders,
                        activeTab = libraryTab,
                        selectedFolderId = selectedFolderId,
                        searchQuery = searchQuery,
                        sortOption = sortOption,
                        isGridView = isGridView,
                        onTabSelected = viewModel::setLibraryTab,
                        onSelectFolder = viewModel::selectFolder,
                        onSearchChange = viewModel::onSearchQueryChange,
                        onSortChange = viewModel::setSortOption,
                        onToggleGridView = viewModel::toggleGridView,
                        onOpenDocument = viewModel::openDocument,
                        onToggleFavorite = viewModel::toggleFavorite,
                        onRenameDocument = viewModel::renameDocument,
                        onDuplicateDocument = viewModel::duplicateDocument,
                        onDeleteDocument = viewModel::deleteDocument,
                        onMoveDocumentToFolder = viewModel::moveDocumentToFolder,
                        onCreateFolder = viewModel::createFolder,
                        onDeleteFolder = viewModel::deleteFolder,
                        onRenameFolder = viewModel::renameFolder,
                        onBulkDelete = viewModel::bulkDeleteDocuments,
                        onBulkMerge = { ids -> viewModel.mergeDocuments(ids, "Merged PDF") },
                        onExportDocument = viewModel::openExportSheet
                    )

                    is ScreenRoute.Tools -> ToolsScreen(
                        documents = allDocs,
                        toolsResult = toolsResult,
                        onClearResult = viewModel::clearToolsResult,
                        onCopyText = { viewModel.copyTextToClipboard(it) },
                        onImagesToPdf = viewModel::requestImagesToPdf,
                        onImportPdf = viewModel::requestPdfImport,
                        onOpenPdfViewer = viewModel::requestPdfViewer,
                        onMerge = viewModel::mergeDocuments,
                        onSplit = viewModel::splitDocument,
                        onCompress = viewModel::compressAndSharePdf,
                        onExtract = viewModel::extractPages,
                        onPdfToImages = viewModel::exportPdfPagesToImagesZip,
                        onRename = viewModel::renameDocument,
                        onProtect = viewModel::exportPasswordPdf,
                        onRunOcr = { id -> viewModel.runOcrOnDocument(id, openResultCard = true) },
                        onOpenImageTools = viewModel::openImageTools,
                        onOpenAudioEditor = viewModel::openAudioEditor,
                        onOpenConverter = viewModel::openConverter,
                        onOpenCompressor = viewModel::openCompressor,
                        onOpenSignatureStudio = { viewModel.openSignatureStudio() },
                        onOpenOcrEditor = viewModel::openOcrEditor,
                        onOpenWatermark = viewModel::openWatermark,
                        onPrintDocument = { docId -> viewModel.printDocumentPdf(context, docId) },
                        onSplitRanges = viewModel::splitDocumentByRanges,
                        onSplitIndividual = viewModel::splitDocumentIndividual,
                        onSplitInterval = viewModel::splitDocumentByInterval
                    )

                    is ScreenRoute.ImageTools -> ImageToolsScreen(
                        outputDir = viewModel.repository.exportsDir,
                        onShareFile = onShareFile,
                        onSaveFile = onSaveRawFile,
                        onShowMessage = onShowToast,
                        onBack = viewModel::goBackFromSubScreen
                    )

                    is ScreenRoute.AudioEditor -> AudioEditorScreen(
                        outputDir = viewModel.repository.exportsDir,
                        onShareFile = onShareFile,
                        onSaveFile = onSaveRawFile,
                        onShowMessage = onShowToast,
                        onBack = viewModel::goBackFromSubScreen
                    )

                    is ScreenRoute.Converter -> FileConverterScreen(
                        outputDir = viewModel.repository.exportsDir,
                        onShareFile = onShareFile,
                        onSaveFile = onSaveRawFile,
                        onShowMessage = onShowToast,
                        onBack = viewModel::goBackFromSubScreen
                    )

                    is ScreenRoute.Compressor -> FileCompressorScreen(
                        documents = allDocs,
                        outputDir = viewModel.repository.exportsDir,
                        onShareFile = onShareFile,
                        onSaveFile = onSaveRawFile,
                        onShowMessage = onShowToast,
                        onBack = viewModel::goBackFromSubScreen
                    )

                    is ScreenRoute.Settings -> SettingsScreen(
                        settings = settings,
                        currentUser = authState.user,
                        deviceAuthAvailable = deviceAuthAvailable,
                        onThemeChange = viewModel::setThemePreference,
                        onAutoCaptureChange = viewModel::setAutoCapture,
                        onDefaultFilterChange = viewModel::setDefaultFilter,
                        onAppLockChange = viewModel::setAppLock,
                        onOpenBackup = viewModel::openBackupScreen,
                        onClearLocalData = viewModel::clearAllLocalData,
                        storageBreakdown = storageBreakdown,
                        onClearTempCache = viewModel::clearTemporaryCache,
                        onDefaultScanQualityChange = viewModel::setDefaultScanQuality,
                        onDefaultImageFormatChange = viewModel::setDefaultImageFormat,
                        onDefaultPdfQualityChange = viewModel::setDefaultPdfQuality,
                        onSearchableOcrChange = viewModel::setSearchableOcrPdf,
                        onOpenAbout = viewModel::openAboutScreen
                    )

                    is ScreenRoute.About -> AboutScreen(
                        onBack = viewModel::goBackFromSubScreen,
                        onShowMessage = onShowToast
                    )

                    is ScreenRoute.Backup -> CloudBackupScreen(
                        currentUser = authState.user,
                        isSigningIn = authState.isSigningIn,
                        authError = authState.errorMessage,
                        settings = settings,
                        localDocuments = allDocs,
                        cloudDocuments = cloudDocs,
                        backupProgress = backupProgress,
                        stats = backupStats,
                        isCloudLoading = isCloudLoading,
                        onSignedIn = viewModel::refreshCloudBackupInfo,
                        onSignOut = { viewModel.signOutCloud(context) },
                        onConsentChange = viewModel::setBackupConsent,
                        onAutoBackupChange = viewModel::setAutoBackup,
                        onRefresh = viewModel::refreshCloudBackupInfo,
                        onBackupSelected = viewModel::backupSelectedDocuments,
                        onRetryFailed = viewModel::retryFailedBackups,
                        onRestoreSelected = viewModel::restoreCloudDocuments,
                        onClearCloud = viewModel::clearAllCloudBackups,
                        onBack = viewModel::goBackFromSubScreen
                    )

                    is ScreenRoute.Camera -> {
                        val doc = current.targetDocumentId?.let { id -> allDocs.firstOrNull { it.id == id } }
                        CameraScreen(
                            scanMode = current.mode,
                            idSide = current.idSide,
                            autoCaptureDefault = settings.autoCaptureEnabled,
                            existingPageCount = doc?.pageCount ?: 0,
                            lastPageThumbnailPath = doc?.pages?.lastOrNull()?.processedImagePath,
                            createCaptureFile = { viewModel.repository.newStagingRawFile() },
                            onCaptured = { file, _ ->
                                viewModel.onCameraPhotoCaptured(file, current.targetDocumentId, current.mode, current.idSide)
                            },
                            onImportClick = {
                                viewModel.pendingGalleryDocId = current.targetDocumentId
                                viewModel.requestGalleryImport(current.targetDocumentId)
                            },
                            onOpenDocumentPages = {
                                current.targetDocumentId?.let { viewModel.openDocument(it) }
                            },
                            onClose = viewModel::goBackFromSubScreen
                        )
                    }

                    is ScreenRoute.Crop -> pendingEdit?.let { edit ->
                        CropScreen(
                            edit = edit,
                            pendingImportCount = 0,
                            isProcessing = isProcessing,
                            onQuadChange = viewModel::updateQuad,
                            onAutoDetect = viewModel::autoDetectCropEdges,
                            onFullPage = viewModel::setFullPageCrop,
                            onRotateClockwise = { viewModel.rotatePendingPage(90) },
                            onConfirm = viewModel::proceedToEnhance,
                            onBack = viewModel::goBackFromSubScreen
                        )
                    }

                    is ScreenRoute.Enhance -> pendingEdit?.let { edit ->
                        EnhanceScreen(
                            edit = edit,
                            isProcessing = isProcessing,
                            canUndo = canUndoEnhance,
                            canRedo = canRedoEnhance,
                            canApplyToAll = edit.documentId != null,
                            onSelectFilter = viewModel::setPendingFilter,
                            onClarityChange = viewModel::setPendingClarity,
                            onAdjustmentsChange = viewModel::setPendingAdjustments,
                            onUndo = viewModel::undoEnhanceChange,
                            onRedo = viewModel::redoEnhanceChange,
                            onApplyToAllPages = viewModel::applyCurrentEnhanceToAllPages,
                            onRotateLeft = { viewModel.rotatePendingPage(-90) },
                            onRotateRight = { viewModel.rotatePendingPage(90) },
                            onOpenCrop = viewModel::returnToCropFromEnhance,
                            onResetToOriginal = viewModel::resetEnhancementsToOriginal,
                            onSavePage = viewModel::commitPendingPage,
                            onBack = viewModel::goBackFromSubScreen
                        )
                    }

                    is ScreenRoute.IdCardSetup -> IdCardSetupScreen(
                        session = idCardSession,
                        onSelectCardType = viewModel::selectIdCardType,
                        onCaptureFront = { viewModel.captureIdCardSide(isBack = false) },
                        onCaptureBack = { viewModel.captureIdCardSide(isBack = true) },
                        onCropFront = { viewModel.editIdCardSide(isBack = false) },
                        onCropBack = { viewModel.editIdCardSide(isBack = true) },
                        onRotateFront = { viewModel.rotateIdCardSide(isBack = false, deltaDegrees = 90) },
                        onRotateBack = { viewModel.rotateIdCardSide(isBack = true, deltaDegrees = 90) },
                        onImportFromGallery = viewModel::requestIdCardGalleryImport,
                        onPreviewCombined = viewModel::openIdCardPreview,
                        onBack = viewModel::goBackFromSubScreen
                    )

                    is ScreenRoute.IdCardPreview -> IdCardPreviewScreen(
                        session = idCardSession,
                        onSelectLayout = viewModel::updateIdCardLayout,
                        onMarginChange = viewModel::updateIdCardMargin,
                        onSpacingChange = viewModel::updateIdCardSpacing,
                        onScaleChange = viewModel::updateIdCardScale,
                        onBorderToggle = viewModel::toggleIdCardBorder,
                        onExportFormatChange = viewModel::updateIdCardExportFormat,
                        onRetakeFront = { viewModel.captureIdCardSide(isBack = false) },
                        onRetakeBack = { viewModel.captureIdCardSide(isBack = true) },
                        onCropFront = { viewModel.editIdCardSide(isBack = false) },
                        onCropBack = { viewModel.editIdCardSide(isBack = true) },
                        onRotateFront = { viewModel.rotateIdCardSide(isBack = false, deltaDegrees = 90) },
                        onRotateBack = { viewModel.rotateIdCardSide(isBack = true, deltaDegrees = 90) },
                        onPreviewPdf = { title -> viewModel.previewIdCardPdf(title) },
                        onSave = { title -> viewModel.saveIdCardDocument(title) },
                        onSaveCombinedImage = { title, asPng -> viewModel.saveIdCardCombinedImage(title, asPng) },
                        onSaveSeparately = { title -> viewModel.saveIdCardSeparateOriginals(title) },
                        onBack = viewModel::goBackFromSubScreen
                    )

                    is ScreenRoute.GalleryCompose -> GalleryComposerScreen(
                        session = gallerySession,
                        onTitleChange = viewModel::updateGalleryTitle,
                        onLayoutChange = viewModel::updateGalleryLayout,
                        onPageSizeChange = viewModel::updateGalleryPageSize,
                        onBorderToggle = viewModel::toggleGalleryBorder,
                        onMoveItem = viewModel::moveGalleryItem,
                        onRemoveItem = viewModel::removeGalleryItem,
                        onRotateItem = viewModel::rotateGalleryItem,
                        onCropItem = viewModel::editGalleryItemCrop,
                        onSetItemRole = viewModel::setGalleryItemRole,
                        onSwapFrontBack = viewModel::swapGalleryFrontBack,
                        onAddMore = viewModel::requestAddMoreGalleryImages,
                        onPreviewPdf = viewModel::previewGalleryPdf,
                        onSaveDocument = viewModel::saveGalleryComposedDocument,
                        onSaveCombinedImage = viewModel::saveGalleryCombinedImage,
                        onSaveSeparateOriginals = viewModel::saveGallerySeparateOriginals,
                        onBack = viewModel::goBackFromSubScreen
                    )

                    is ScreenRoute.PdfPreview -> {
                        val preview = pdfPreviewState
                        if (preview != null) {
                            PdfPreviewScreen(
                                pdfFile = preview.pdfFile,
                                title = preview.title,
                                layoutLabel = preview.layoutLabel,
                                onSavePdf = viewModel::saveCurrentPreviewPdf,
                                onSharePdf = viewModel::shareCurrentPreviewPdf,
                                onExportJpg = { viewModel.exportCurrentPreviewAsImage(asPng = false) },
                                onExportPng = { viewModel.exportCurrentPreviewAsImage(asPng = true) },
                                onShareLongImage = viewModel::shareCurrentPreviewAsLongImage,
                                isStandaloneViewer = preview.isStandaloneViewer,
                                previewKey = preview.previewId,
                                onBack = viewModel::goBackFromSubScreen
                            )
                        } else {
                            LaunchedEffect(Unit) { viewModel.goBackFromSubScreen() }
                        }
                    }

                    is ScreenRoute.Document -> {
                        val doc = allDocs.firstOrNull { it.id == current.documentId }
                        if (doc != null) {
                            DocumentScreen(
                                document = doc,
                                canUndo = canUndo,
                                canRedo = canRedo,
                                ocrRunning = ocrRunning,
                                onBack = viewModel::goBackFromSubScreen,
                                onUndo = viewModel::undoDocumentChange,
                                onRedo = viewModel::redoDocumentChange,
                                onRename = { viewModel.renameDocument(doc.id, it) },
                                onToggleFavorite = { viewModel.toggleFavorite(doc) },
                                onDuplicateDocument = { viewModel.duplicateDocument(doc) },
                                onDeleteDocument = { viewModel.deleteDocument(doc.id) },
                                onAddPageCamera = { viewModel.startCameraScan(ScanMode.DOCUMENT, doc.id) },
                                onAddPageGallery = {
                                    viewModel.pendingGalleryDocId = doc.id
                                    viewModel.requestGalleryImport(doc.id)
                                },
                                onOpenExportSheet = { viewModel.openExportSheet(doc.id) },
                                onRunOcr = { viewModel.runOcrOnDocument(doc.id) },
                                onCopyOcr = { viewModel.copyTextToClipboard(it) },
                                onPreviewPage = { idx -> viewModel.openPagePreview(doc.id, idx) },
                                onEditPage = viewModel::editExistingPage,
                                onRotatePage = { p -> viewModel.quickRotatePage(p, 90) },
                                onDuplicatePage = viewModel::duplicatePage,
                                onMovePage = { from, to -> viewModel.movePage(doc.id, from, to) },
                                onDeletePage = viewModel::deletePage,
                                onOpenOcrEditor = { viewModel.openOcrEditor(doc.id) },
                                onOpenWatermark = { viewModel.openWatermark(doc.id) },
                                onPrintPdf = { viewModel.printDocumentPdf(context, doc.id) },
                                onMarkupPage = { p -> viewModel.openMarkupPage(doc.id, p.id) },
                                onSignPage = { p -> viewModel.openSignatureStudio(doc.id, p.id) },
                                onSetCategory = { cat -> viewModel.setDocumentCategory(doc.id, cat) },
                                onShareLongImage = { viewModel.shareDocumentAsLongImage(doc.id) }
                            )
                        } else if (documentsLoaded) {
                            LaunchedEffect(current.documentId) { viewModel.navigateToTab(ScreenRoute.Home) }
                        } else {
                            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                CircularProgressIndicator()
                            }
                        }
                    }

                    is ScreenRoute.PagePreview -> {
                        val doc = allDocs.firstOrNull { it.id == current.documentId }
                        PagePreviewScreen(
                            pages = doc?.pages ?: emptyList(),
                            initialIndex = current.initialPageIndex,
                            onEditPage = viewModel::editExistingPage,
                            onRotatePage = { p -> viewModel.quickRotatePage(p, 90) },
                            onToggleBookmark = viewModel::togglePageBookmark,
                            onMarkupPage = { p -> doc?.let { viewModel.openMarkupPage(it.id, p.id) } },
                            onSignPage = { p -> doc?.let { viewModel.openSignatureStudio(it.id, p.id) } },
                            onCopyOcr = { viewModel.copyTextToClipboard(it) },
                            onSharePdf = { doc?.let { viewModel.openExportSheet(it.id) } },
                            onPrintPdf = { doc?.let { viewModel.printDocumentPdf(context, it.id) } },
                            onBack = viewModel::goBackFromSubScreen
                        )
                    }

                    is ScreenRoute.OcrEditor -> {
                        val doc = allDocs.firstOrNull { it.id == current.documentId }
                        if (doc != null) {
                            OcrEditorScreen(
                                document = doc,
                                ocrRunning = ocrRunning,
                                onRunOcr = { viewModel.runOcrOnDocument(doc.id) },
                                onSavePerPageOcr = { map -> viewModel.savePerPageOcr(doc.id, map) },
                                onCopyText = { viewModel.copyTextToClipboard(it) },
                                onShareText = viewModel::sharePlainText,
                                onExportTxt = viewModel::exportOcrTxt,
                                onBack = viewModel::goBackFromSubScreen
                            )
                        } else {
                            LaunchedEffect(current.documentId) { viewModel.goBackFromSubScreen() }
                        }
                    }

                    is ScreenRoute.SignatureStudio -> {
                        val targetPage = if (current.documentId != null && current.pageId != null) {
                            allDocs.firstOrNull { it.id == current.documentId }?.pages?.firstOrNull { it.id == current.pageId }
                        } else null
                        SignatureScreen(
                            targetPage = targetPage,
                            onApplySignatureToPage = viewModel::applySignatureToPage,
                            onShowMessage = onShowToast,
                            onBack = viewModel::goBackFromSubScreen
                        )
                    }

                    is ScreenRoute.Markup -> {
                        val page = allDocs.firstOrNull { it.id == current.documentId }?.pages?.firstOrNull { it.id == current.pageId }
                        if (page != null) {
                            MarkupScreen(
                                page = page,
                                onSaveMarkup = viewModel::saveMarkupToPage,
                                onBack = viewModel::goBackFromSubScreen
                            )
                        } else {
                            LaunchedEffect(current.pageId) { viewModel.goBackFromSubScreen() }
                        }
                    }

                    is ScreenRoute.Watermark -> {
                        val doc = allDocs.firstOrNull { it.id == current.documentId }
                        if (doc != null) {
                            WatermarkScreen(
                                document = doc,
                                onSaveWatermarkedCopy = viewModel::saveWatermarkedCopy,
                                onExportWatermarkedPdf = viewModel::exportWatermarkedPdf,
                                onBack = viewModel::goBackFromSubScreen
                            )
                        } else {
                            LaunchedEffect(current.documentId) { viewModel.goBackFromSubScreen() }
                        }
                    }
                        }
                    }
                }
            }

            // Floating Liquid Glass Scan FAB hovering cleanly above the capsule bar
            AnimatedVisibility(
                visible = showScanFab,
                enter = fadeIn(tween(200)) + scaleIn(initialScale = 0.8f, animationSpec = spring(dampingRatio = 0.7f)),
                exit = fadeOut(tween(150)) + scaleOut(targetScale = 0.82f),
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .navigationBarsPadding()
                    .padding(end = 16.dp, bottom = 96.dp)
            ) {
                LiquidGlassFab(
                    icon = Icons.Outlined.DocumentScanner,
                    contentDescription = "Scan Document",
                    onClick = { viewModel.startSmartScanner(ScanMode.DOCUMENT) }
                )
            }

            // Floating iOS-inspired Liquid Glass capsule bottom navigation bar
            AnimatedVisibility(
                visible = showBottomBar,
                enter = fadeIn(tween(200)) + slideInVertically(spring(dampingRatio = 0.82f)) { it / 2 },
                exit = fadeOut(tween(140)) + slideOutVertically(tween(160)) { it / 2 },
                modifier = Modifier.align(Alignment.BottomCenter)
            ) {
                FloatingLiquidNavBar(
                    items = listOf(
                        GlassNavItem(
                            label = "Home",
                            selected = route is ScreenRoute.Home,
                            selectedIcon = Icons.Rounded.Home,
                            unselectedIcon = Icons.Outlined.Home,
                            onClick = { viewModel.navigateToTab(ScreenRoute.Home) }
                        ),
                        GlassNavItem(
                            label = "Files",
                            selected = route is ScreenRoute.Library,
                            selectedIcon = Icons.Rounded.Folder,
                            unselectedIcon = Icons.Outlined.Folder,
                            onClick = { viewModel.navigateToTab(ScreenRoute.Library) }
                        ),
                        GlassNavItem(
                            label = "Tools",
                            selected = route is ScreenRoute.Tools,
                            selectedIcon = Icons.Rounded.Build,
                            unselectedIcon = Icons.Outlined.Build,
                            onClick = { viewModel.navigateToTab(ScreenRoute.Tools) }
                        ),
                        GlassNavItem(
                            label = "Settings",
                            selected = route is ScreenRoute.Settings,
                            selectedIcon = Icons.Rounded.Settings,
                            unselectedIcon = Icons.Outlined.Settings,
                            onClick = { viewModel.navigateToTab(ScreenRoute.Settings) }
                        )
                    )
                )
            }

            // Export Bottom Sheet
            exportDocId?.let { targetDocId ->
                ExportSheet(
                    options = exportOptions,
                    onOptionsChange = viewModel::updateExportOptions,
                    onPreviewPdf = { opts -> viewModel.previewExportPdf(targetDocId, opts) },
                    onSaveToDevice = { opts -> viewModel.requestSaveExportToDevice(targetDocId, opts) },
                    onShare = { opts -> viewModel.shareExport(targetDocId, opts) },
                    onDismiss = viewModel::dismissExportSheet
                )
            }

            // Global Liquid Glass processing overlay for heavy image/PDF/OCR jobs
            LiquidProcessingOverlay(
                visible = isProcessing && route !is ScreenRoute.Enhance && route !is ScreenRoute.Crop,
                label = processingLabel
            )
        }
    }
}

/**
 * Custom CreateDocument contract that applies the MIME type dynamically at launch time
 * so PDF, JPG, PNG, and ZIP exports all save with the correct file type.
 */
private class CreateDocumentWithMimeContract : ActivityResultContract<Pair<String, String>, Uri?>() {
    override fun createIntent(context: Context, input: Pair<String, String>): Intent {
        val (suggestedName, mimeType) = input
        return Intent(Intent.ACTION_CREATE_DOCUMENT).apply {
            addCategory(Intent.CATEGORY_OPENABLE)
            type = mimeType
            putExtra(Intent.EXTRA_TITLE, suggestedName)
        }
    }

    override fun parseResult(resultCode: Int, intent: Intent?): Uri? {
        return if (resultCode == Activity.RESULT_OK) intent?.data else null
    }
}
