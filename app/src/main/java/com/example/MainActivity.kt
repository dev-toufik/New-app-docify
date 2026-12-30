package com.example

import android.content.Intent
import android.os.Bundle
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import android.app.Activity
import android.content.Context
import android.net.Uri
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContract
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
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
import com.example.ui.screens.CameraScreen
import com.example.ui.screens.CloudBackupScreen
import com.example.ui.screens.CropScreen
import com.example.ui.screens.DocumentScreen
import com.example.ui.screens.EnhanceScreen
import com.example.ui.screens.ExportSheet
import com.example.ui.screens.HomeScreen
import com.example.ui.screens.IdCardPreviewScreen
import com.example.ui.screens.IdCardSetupScreen
import com.example.ui.screens.LibraryScreen
import com.example.ui.screens.PagePreviewScreen
import com.example.ui.screens.SettingsScreen
import com.example.ui.screens.ToolsScreen
import com.example.ui.theme.FolioTheme
import kotlinx.coroutines.flow.collectLatest

class MainActivity : FragmentActivity() {

    private val viewModel: FolioViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        setContent {
            val settings by viewModel.settings.collectAsStateWithLifecycle()
            val darkTheme = when (settings.themePreference) {
                ThemePreference.SYSTEM -> isSystemInDarkTheme()
                ThemePreference.LIGHT -> false
                ThemePreference.DARK -> true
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
                            }
                        }
                    )
                }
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
            Icon(
                imageVector = Icons.Outlined.Lock,
                contentDescription = "App locked",
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(56.dp)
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
    val snackbarHostState = remember { SnackbarHostState() }
    val context = androidx.compose.ui.platform.LocalContext.current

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

    val saveFileLauncher = rememberLauncherForActivityResult(
        contract = CreateDocumentWithMimeContract()
    ) { uri ->
        val targetDocId = viewModel.pendingSaveDocId
        viewModel.pendingSaveDocId = -1L
        if (uri != null && targetDocId > 0L) {
            viewModel.writeExportToUri(targetDocId, uri)
        }
    }

    LaunchedEffect(Unit) {
        viewModel.events.collectLatest { event ->
            when (event) {
                is UiEvent.ShowMessage -> snackbarHostState.showSnackbar(event.message)
                is UiEvent.ShareFile -> onShareFile(event.file, event.mimeType, event.title)
                is UiEvent.RequestSaveFile -> {
                    viewModel.pendingSaveDocId = event.docId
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
            }
        }
    }

    val showBottomBar = route is ScreenRoute.Home || route is ScreenRoute.Library ||
        route is ScreenRoute.Tools || route is ScreenRoute.Settings

    val showScanFab = route is ScreenRoute.Home || route is ScreenRoute.Library

    Box(modifier = Modifier.fillMaxSize()) {
        Scaffold(
            snackbarHost = { SnackbarHost(snackbarHostState) },
            floatingActionButton = {
                if (showScanFab) {
                    FloatingActionButton(
                        onClick = { viewModel.startCameraScan(ScanMode.DOCUMENT) },
                        shape = CircleShape,
                        containerColor = MaterialTheme.colorScheme.primary,
                        contentColor = MaterialTheme.colorScheme.onPrimary,
                        elevation = FloatingActionButtonDefaults.elevation(
                            defaultElevation = 3.dp,
                            pressedElevation = 6.dp
                        ),
                        modifier = Modifier.size(60.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.DocumentScanner,
                            contentDescription = "Scan Document",
                            modifier = Modifier.size(26.dp)
                        )
                    }
                }
            },
            bottomBar = {
                if (showBottomBar) {
                    Column {
                        HorizontalDivider(
                            thickness = 0.75.dp,
                            color = MaterialTheme.colorScheme.outlineVariant
                        )
                        NavigationBar(
                            containerColor = MaterialTheme.colorScheme.surface,
                            tonalElevation = 0.dp
                        ) {
                            val navColors = NavigationBarItemDefaults.colors(
                                selectedIconColor = MaterialTheme.colorScheme.primary,
                                selectedTextColor = MaterialTheme.colorScheme.primary,
                                indicatorColor = MaterialTheme.colorScheme.primaryContainer,
                                unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            NavigationBarItem(
                                selected = route is ScreenRoute.Home,
                                onClick = { viewModel.navigateToTab(ScreenRoute.Home) },
                                colors = navColors,
                                icon = { Icon(if (route is ScreenRoute.Home) Icons.Rounded.Home else Icons.Outlined.Home, contentDescription = "Home") },
                                label = { Text("Home") }
                            )
                            NavigationBarItem(
                                selected = route is ScreenRoute.Library,
                                onClick = { viewModel.navigateToTab(ScreenRoute.Library) },
                                colors = navColors,
                                icon = { Icon(if (route is ScreenRoute.Library) Icons.Rounded.Folder else Icons.Outlined.Folder, contentDescription = "Files") },
                                label = { Text("Files") }
                            )
                            NavigationBarItem(
                                selected = route is ScreenRoute.Tools,
                                onClick = { viewModel.navigateToTab(ScreenRoute.Tools) },
                                colors = navColors,
                                icon = { Icon(if (route is ScreenRoute.Tools) Icons.Rounded.Build else Icons.Outlined.Build, contentDescription = "Tools") },
                                label = { Text("Tools") }
                            )
                            NavigationBarItem(
                                selected = route is ScreenRoute.Settings,
                                onClick = { viewModel.navigateToTab(ScreenRoute.Settings) },
                                colors = navColors,
                                icon = { Icon(if (route is ScreenRoute.Settings) Icons.Rounded.Settings else Icons.Outlined.Settings, contentDescription = "Settings") },
                                label = { Text("Settings") }
                            )
                        }
                    }
                }
            }
        ) { innerPadding ->
            Box(modifier = Modifier.fillMaxSize().padding(innerPadding)) {
                when (val current = route) {
                    is ScreenRoute.Home -> HomeScreen(
                        recentDocuments = allDocs,
                        searchQuery = searchQuery,
                        isGridView = isGridView,
                        draft = draft,
                        isSignedIn = authState.user != null,
                        lastBackupAt = settings.lastBackupAt,
                        onSearchChange = viewModel::onSearchQueryChange,
                        onToggleGridView = viewModel::toggleGridView,
                        onScanDocument = { viewModel.startCameraScan(ScanMode.DOCUMENT) },
                        onQuickScan = { viewModel.startCameraScan(ScanMode.QUICK_SCAN) },
                        onIdCardScan = viewModel::startIdCardWorkflow,
                        onBookScan = { viewModel.startCameraScan(ScanMode.BOOK) },
                        onImportGallery = { viewModel.pendingGalleryDocId = null; viewModel.requestGalleryImport() },
                        onImportPdf = viewModel::requestPdfImport,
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
                        onDeleteFolder = viewModel::deleteFolder
                    )

                    is ScreenRoute.Tools -> ToolsScreen(
                        documents = allDocs,
                        toolsResult = toolsResult,
                        onClearResult = viewModel::clearToolsResult,
                        onCopyText = { viewModel.copyTextToClipboard(it) },
                        onImagesToPdf = viewModel::requestImagesToPdf,
                        onImportPdf = viewModel::requestPdfImport,
                        onMerge = viewModel::mergeDocuments,
                        onSplit = viewModel::splitDocument,
                        onCompress = viewModel::compressAndSharePdf,
                        onExtract = viewModel::extractPages,
                        onPdfToImages = viewModel::exportPdfPagesToImagesZip,
                        onRename = viewModel::renameDocument,
                        onProtect = viewModel::exportPasswordPdf,
                        onRunOcr = { id -> viewModel.runOcrOnDocument(id, openResultCard = true) }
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
                        onClearLocalData = viewModel::clearAllLocalData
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
                            onSelectFilter = viewModel::setPendingFilter,
                            onClarityChange = viewModel::setPendingClarity,
                            onBrightnessChange = viewModel::setPendingBrightness,
                            onContrastChange = viewModel::setPendingContrast,
                            onSharpnessChange = viewModel::setPendingSharpness,
                            onRotateRight = { viewModel.rotatePendingPage(90) },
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
                        onPreviewCombined = viewModel::openIdCardPreview,
                        onBack = viewModel::goBackFromSubScreen
                    )

                    is ScreenRoute.IdCardPreview -> IdCardPreviewScreen(
                        session = idCardSession,
                        onSelectLayout = viewModel::updateIdCardLayout,
                        onSave = { title -> viewModel.saveIdCardDocument(title) },
                        onBack = viewModel::goBackFromSubScreen
                    )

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
                                onDeletePage = viewModel::deletePage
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
                            onBack = viewModel::goBackFromSubScreen
                        )
                    }
                }
            }
        }

        // Export Bottom Sheet
        exportDocId?.let { targetDocId ->
            ExportSheet(
                options = exportOptions,
                onOptionsChange = viewModel::updateExportOptions,
                onSaveToDevice = { opts -> viewModel.requestSaveExportToDevice(targetDocId, opts) },
                onShare = { opts -> viewModel.shareExport(targetDocId, opts) },
                onDismiss = viewModel::dismissExportSheet
            )
        }

        // Global processing overlay for heavy image/PDF/OCR jobs
        if (isProcessing && route !is ScreenRoute.Enhance && route !is ScreenRoute.Crop) {
            Box(
                modifier = Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.45f)),
                contentAlignment = Alignment.Center
            ) {
                Surface(shape = RoundedCornerShape(18.dp), color = MaterialTheme.colorScheme.surface) {
                    Column(
                        modifier = Modifier.padding(24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        CircularProgressIndicator()
                        Text(processingLabel.ifEmpty { "Working..." }, style = MaterialTheme.typography.titleSmall)
                    }
                }
            }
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
