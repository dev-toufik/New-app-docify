package com.example.ui

import android.app.Application
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.cloud.AuthManager
import com.example.cloud.BackupProgress
import com.example.cloud.BackupSummaryStats
import com.example.cloud.CloudBackupRepository
import com.example.cloud.CloudDocumentSummary
import com.example.data.AppPrefs
import com.example.data.DocifySettings
import com.example.data.FolioDatabase
import com.example.data.ScanRepository
import com.example.imaging.DocumentProcessor
import com.example.imaging.EdgeDetector
import com.example.imaging.MarkupItem
import com.example.imaging.MarkupRenderer
import com.example.imaging.OcrEngine
import com.example.imaging.PdfExporter
import com.example.imaging.SignatureStore
import com.example.model.CornerHandle
import com.example.model.CropQuad
import com.example.model.DocType
import com.example.model.DocumentCategory
import com.example.model.DraftState
import com.example.model.ExportFormat
import com.example.model.ExportOptions
import com.example.model.ExportResolution
import com.example.model.GalleryComposeSession
import com.example.model.GalleryItemRole
import com.example.model.GalleryPickedItem
import com.example.model.IdCardLayout
import com.example.model.IdCardSession
import com.example.model.IdCardType
import com.example.model.ImageAdjustments
import com.example.model.LibraryTab
import com.example.model.NormPoint
import com.example.model.PageOrientation
import com.example.model.PdfPageLayout
import com.example.model.PdfPageSize
import com.example.model.PendingPageEdit
import com.example.model.ScanDocument
import com.example.model.ScanFilter
import com.example.model.ScanFolder
import com.example.model.ScanMode
import com.example.model.ScanPage
import com.example.model.SortOption
import com.example.model.ThemePreference
import java.util.UUID
import com.example.model.formatByteSize
import com.example.model.sanitizeFileStem
import com.example.ui.screens.DocumentWatermarkRequest
import com.example.ui.screens.WatermarkRenderer
import com.example.util.PdfPrintHelper
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

sealed interface ScreenRoute {
    data object Home : ScreenRoute
    data object Library : ScreenRoute
    data object Tools : ScreenRoute
    data object Settings : ScreenRoute
    data object Backup : ScreenRoute
    data object About : ScreenRoute
    data object ImageTools : ScreenRoute
    data object AudioEditor : ScreenRoute
    data object Converter : ScreenRoute
    data object Compressor : ScreenRoute
    data class Camera(
        val targetDocumentId: Long? = null,
        val mode: ScanMode = ScanMode.DOCUMENT,
        val idSide: String = "NONE"
    ) : ScreenRoute
    data object Crop : ScreenRoute
    data object Enhance : ScreenRoute
    data object IdCardSetup : ScreenRoute
    data object IdCardPreview : ScreenRoute
    data object GalleryCompose : ScreenRoute
    data object PdfPreview : ScreenRoute
    data class Document(val documentId: Long) : ScreenRoute
    data class PagePreview(val documentId: Long, val initialPageIndex: Int) : ScreenRoute
    data class OcrEditor(val documentId: Long) : ScreenRoute
    data class SignatureStudio(val documentId: Long? = null, val pageId: Long? = null) : ScreenRoute
    data class Markup(val documentId: Long, val pageId: Long) : ScreenRoute
    data class Watermark(val documentId: Long) : ScreenRoute
}

data class PdfPreviewState(
    val pdfFile: File,
    val title: String,
    val layoutLabel: String,
    val returnRoute: ScreenRoute,
    val pageLayout: PdfPageLayout = PdfPageLayout.ONE_PER_PAGE,
    val isStandaloneViewer: Boolean = false,
    val previewId: Long = System.nanoTime()
)

sealed interface UiEvent {
    data class ShowMessage(val message: String) : UiEvent
    data class ShareFile(val file: File, val mimeType: String, val title: String) : UiEvent
    data class ShareText(val title: String, val text: String) : UiEvent
    data class RequestSaveFile(val suggestedName: String, val mimeType: String, val docId: Long) : UiEvent
    data class RequestSaveRawFile(val file: File, val suggestedName: String, val mimeType: String) : UiEvent
    data object LaunchGalleryPicker : UiEvent
    data object LaunchImagesToPdfPicker : UiEvent
    data object LaunchPdfImportPicker : UiEvent
    data object LaunchPdfViewerPicker : UiEvent
    data class LaunchMlKitScanner(val pageLimit: Int, val forIdCard: Boolean, val targetDocumentId: Long?) : UiEvent
}

data class DocumentUndoSnapshot(
    val documentId: Long,
    val title: String,
    val orderedPageIds: List<Long>
)

data class ToolsResult(
    val title: String,
    val text: String,
    val outputFile: File? = null,
    val mimeType: String = "application/pdf"
)

class FolioViewModel(application: Application) : AndroidViewModel(application) {

    private val database = FolioDatabase.getInstance(application)
    val repository = ScanRepository(application, database.scanDao())
    val prefs = AppPrefs(application)
    private val cloudRepo = CloudBackupRepository(application)

    val settings: StateFlow<DocifySettings> = prefs.settings
    private val _documentsLoaded = MutableStateFlow(false)
    val documentsLoaded: StateFlow<Boolean> = _documentsLoaded.asStateFlow()

    val allDocuments: StateFlow<List<ScanDocument>> = repository.documentsFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())
    val folders: StateFlow<List<ScanFolder>> = repository.foldersFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())
    val draft: StateFlow<DraftState?> = repository.draftFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    private val _storageBreakdown = MutableStateFlow(ScanRepository.StorageBreakdown(0, 0, 0, 0))
    val storageBreakdown: StateFlow<ScanRepository.StorageBreakdown> = _storageBreakdown.asStateFlow()

    var pendingGalleryDocId: Long? = null
    var pendingGalleryItemId: String? = null
    var pendingGalleryAppend: Boolean = false
    var pendingGalleryForIdCard: Boolean = false
    var pendingMlKitForIdCard: Boolean = false
    var pendingMlKitTargetDocId: Long? = null
    var pendingSaveDocId: Long = -1L

    init {
        refreshStorageBreakdown()
        viewModelScope.launch {
            repository.documentsFlow.collect {
                if (!_documentsLoaded.value) _documentsLoaded.value = true
                refreshStorageBreakdown()
            }
        }
    }

    fun refreshStorageBreakdown() {
        viewModelScope.launch {
            _storageBreakdown.value = repository.getStorageBreakdown()
        }
    }

    private val _searchQuery = MutableStateFlow("")
    val searchQuery: StateFlow<String> = _searchQuery.asStateFlow()

    private val _libraryTab = MutableStateFlow(LibraryTab.ALL)
    val libraryTab: StateFlow<LibraryTab> = _libraryTab.asStateFlow()

    private val _selectedFolderId = MutableStateFlow<Long?>(null)
    val selectedFolderId: StateFlow<Long?> = _selectedFolderId.asStateFlow()

    private val _sortOption = MutableStateFlow(SortOption.DATE_DESC)
    val sortOption: StateFlow<SortOption> = _sortOption.asStateFlow()

    private val _isGridView = MutableStateFlow(true)
    val isGridView: StateFlow<Boolean> = _isGridView.asStateFlow()

    private val _route = MutableStateFlow<ScreenRoute>(ScreenRoute.Home)
    val route: StateFlow<ScreenRoute> = _route.asStateFlow()

    private val _activeScanMode = MutableStateFlow(ScanMode.DOCUMENT)
    val activeScanMode: StateFlow<ScanMode> = _activeScanMode.asStateFlow()

    private val _pendingEdit = MutableStateFlow<PendingPageEdit?>(null)
    val pendingEdit: StateFlow<PendingPageEdit?> = _pendingEdit.asStateFlow()

    private val _idCardSession = MutableStateFlow(IdCardSession())
    val idCardSession: StateFlow<IdCardSession> = _idCardSession.asStateFlow()

    private val _gallerySession = MutableStateFlow(GalleryComposeSession())
    val gallerySession: StateFlow<GalleryComposeSession> = _gallerySession.asStateFlow()

    private val _pdfPreviewState = MutableStateFlow<PdfPreviewState?>(null)
    val pdfPreviewState: StateFlow<PdfPreviewState?> = _pdfPreviewState.asStateFlow()

    private val _isProcessing = MutableStateFlow(false)
    val isProcessing: StateFlow<Boolean> = _isProcessing.asStateFlow()

    private val _processingLabel = MutableStateFlow("")
    val processingLabel: StateFlow<String> = _processingLabel.asStateFlow()

    private val _ocrRunning = MutableStateFlow(false)
    val ocrRunning: StateFlow<Boolean> = _ocrRunning.asStateFlow()

    private val _showExportSheetForDocId = MutableStateFlow<Long?>(null)
    val showExportSheetForDocId: StateFlow<Long?> = _showExportSheetForDocId.asStateFlow()

    private val _pendingExportOptions = MutableStateFlow(ExportOptions())
    val pendingExportOptions: StateFlow<ExportOptions> = _pendingExportOptions.asStateFlow()

    private val _cloudDocuments = MutableStateFlow<List<CloudDocumentSummary>>(emptyList())
    val cloudDocuments: StateFlow<List<CloudDocumentSummary>> = _cloudDocuments.asStateFlow()

    private val _backupProgress = MutableStateFlow(BackupProgress())
    val backupProgress: StateFlow<BackupProgress> = _backupProgress.asStateFlow()

    private val _backupStats = MutableStateFlow(BackupSummaryStats())
    val backupStats: StateFlow<BackupSummaryStats> = _backupStats.asStateFlow()

    private val _isCloudLoading = MutableStateFlow(false)
    val isCloudLoading: StateFlow<Boolean> = _isCloudLoading.asStateFlow()

    private val _toolsResult = MutableStateFlow<ToolsResult?>(null)
    val toolsResult: StateFlow<ToolsResult?> = _toolsResult.asStateFlow()

    private val _canUndo = MutableStateFlow(false)
    val canUndo: StateFlow<Boolean> = _canUndo.asStateFlow()

    private val _canRedo = MutableStateFlow(false)
    val canRedo: StateFlow<Boolean> = _canRedo.asStateFlow()

    private val _canUndoEnhance = MutableStateFlow(false)
    val canUndoEnhance: StateFlow<Boolean> = _canUndoEnhance.asStateFlow()

    private val _canRedoEnhance = MutableStateFlow(false)
    val canRedoEnhance: StateFlow<Boolean> = _canRedoEnhance.asStateFlow()

    private val undoStack = ArrayDeque<DocumentUndoSnapshot>()
    private val redoStack = ArrayDeque<DocumentUndoSnapshot>()
    private val enhanceUndoStack = ArrayDeque<Pair<ScanFilter, ImageAdjustments>>()
    private val enhanceRedoStack = ArrayDeque<Pair<ScanFilter, ImageAdjustments>>()

    private val _events = MutableSharedFlow<UiEvent>(extraBufferCapacity = 10)
    val events: SharedFlow<UiEvent> = _events.asSharedFlow()

    private var previewJob: Job? = null
    private var lastReturnTab: ScreenRoute = ScreenRoute.Home

    val filteredDocuments: StateFlow<List<ScanDocument>> = combine(
        allDocuments,
        _searchQuery,
        _libraryTab,
        _selectedFolderId,
        _sortOption
    ) { docs, query, tab, folderId, sort ->
        val q = query.trim().lowercase()
        val byTab = when (tab) {
            LibraryTab.ALL -> docs
            LibraryTab.RECENT -> docs.sortedByDescending { it.updatedAt }.take(20)
            LibraryTab.FAVORITES -> docs.filter { it.isFavorite }
            LibraryTab.FOLDERS -> if (folderId != null) docs.filter { it.folderId == folderId } else docs
        }
        val byQuery = if (q.isEmpty()) byTab else byTab.filter {
            it.title.lowercase().contains(q) || it.ocrText.lowercase().contains(q)
        }
        when (sort) {
            SortOption.DATE_DESC -> byQuery.sortedByDescending { it.updatedAt }
            SortOption.NAME_ASC -> byQuery.sortedBy { it.title.lowercase() }
            SortOption.SIZE_DESC -> byQuery.sortedByDescending { it.totalByteSize }
            SortOption.TYPE -> byQuery.sortedWith(compareBy({ it.docType.label }, { it.title.lowercase() }))
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    // --- Navigation ---
    fun navigateToTab(tab: ScreenRoute) {
        if (tab is ScreenRoute.Home || tab is ScreenRoute.Library || tab is ScreenRoute.Tools || tab is ScreenRoute.Settings) {
            lastReturnTab = tab
            _route.value = tab
        }
    }

    fun openBackupScreen() {
        _route.value = ScreenRoute.Backup
        if (AuthManager.state.value.user != null) {
            refreshCloudBackupInfo()
        }
    }

    fun openAboutScreen() { _route.value = ScreenRoute.About }

    fun openImageTools() { _route.value = ScreenRoute.ImageTools }
    fun openAudioEditor() { _route.value = ScreenRoute.AudioEditor }
    fun openConverter() { _route.value = ScreenRoute.Converter }
    fun openCompressor() { _route.value = ScreenRoute.Compressor }
    fun openOcrEditor(docId: Long) { _route.value = ScreenRoute.OcrEditor(docId) }
    fun openSignatureStudio(docId: Long? = null, pageId: Long? = null) {
        _route.value = ScreenRoute.SignatureStudio(documentId = docId, pageId = pageId)
    }
    fun openMarkupPage(docId: Long, pageId: Long) {
        _route.value = ScreenRoute.Markup(documentId = docId, pageId = pageId)
    }
    fun openWatermark(docId: Long) { _route.value = ScreenRoute.Watermark(docId) }

    fun goBackFromSubScreen() {
        _route.value = when (val current = _route.value) {
            is ScreenRoute.Backup -> ScreenRoute.Settings
            is ScreenRoute.About -> ScreenRoute.Settings
            is ScreenRoute.ImageTools, is ScreenRoute.AudioEditor, is ScreenRoute.Converter, is ScreenRoute.Compressor -> lastReturnTab
            is ScreenRoute.OcrEditor -> ScreenRoute.Document(current.documentId)
            is ScreenRoute.Watermark -> ScreenRoute.Document(current.documentId)
            is ScreenRoute.Markup -> ScreenRoute.Document(current.documentId)
            is ScreenRoute.SignatureStudio -> current.documentId?.let { ScreenRoute.Document(it) } ?: lastReturnTab
            is ScreenRoute.IdCardPreview -> ScreenRoute.IdCardSetup
            is ScreenRoute.IdCardSetup -> lastReturnTab
            is ScreenRoute.GalleryCompose -> _gallerySession.value.targetDocumentId?.let { ScreenRoute.Document(it) } ?: lastReturnTab
            is ScreenRoute.PdfPreview -> _pdfPreviewState.value?.returnRoute ?: lastReturnTab
            is ScreenRoute.Document -> {
                if (lastReturnTab is ScreenRoute.Library) ScreenRoute.Library else ScreenRoute.Home
            }
            is ScreenRoute.PagePreview -> ScreenRoute.Document(current.documentId)
            is ScreenRoute.Camera -> {
                val target = current.targetDocumentId
                when {
                    current.mode == ScanMode.ID_CARD -> ScreenRoute.IdCardSetup
                    target != null -> ScreenRoute.Document(target)
                    else -> lastReturnTab
                }
            }
            is ScreenRoute.Crop -> {
                val edit = _pendingEdit.value
                when {
                    pendingGalleryItemId != null -> {
                        pendingGalleryItemId = null
                        ScreenRoute.GalleryCompose
                    }
                    edit?.existingPageId != null && edit.documentId != null -> ScreenRoute.Document(edit.documentId)
                    edit?.docType == DocType.ID_CARD -> ScreenRoute.IdCardSetup
                    edit?.documentId != null -> ScreenRoute.Document(edit.documentId)
                    else -> lastReturnTab
                }
            }
            is ScreenRoute.Enhance -> ScreenRoute.Crop
            else -> ScreenRoute.Home
        }
    }

    // --- Search & Library Controls ---
    fun onSearchQueryChange(query: String) { _searchQuery.value = query }
    fun setLibraryTab(tab: LibraryTab) {
        _libraryTab.value = tab
        if (tab != LibraryTab.FOLDERS) _selectedFolderId.value = null
    }
    fun selectFolder(folderId: Long?) {
        _selectedFolderId.value = folderId
        _libraryTab.value = LibraryTab.FOLDERS
    }
    fun setSortOption(sort: SortOption) { _sortOption.value = sort }
    fun toggleGridView() { _isGridView.value = !_isGridView.value }

    // --- Settings ---
    fun setThemePreference(pref: ThemePreference) = prefs.setTheme(pref)
    fun setAutoCapture(enabled: Boolean) = prefs.setAutoCapture(enabled)
    fun setDefaultFilter(filter: ScanFilter) = prefs.setDefaultFilter(filter)
    fun setDefaultScanQuality(resolution: ExportResolution) = prefs.setDefaultScanQuality(resolution)
    fun setDefaultImageFormat(format: ExportFormat) = prefs.setDefaultImageFormat(format)
    fun setDefaultPdfQuality(quality: Int) = prefs.setDefaultPdfQuality(quality)
    fun setSearchableOcrPdf(enabled: Boolean) = prefs.setSearchableOcrPdf(enabled)
    fun setAppLock(enabled: Boolean) = prefs.setAppLock(enabled)
    fun setAutoBackup(enabled: Boolean) {
        prefs.setAutoBackup(enabled)
        if (AuthManager.state.value.user != null) {
            viewModelScope.launch {
                cloudRepo.saveBackupSettings(enabled, _backupStats.value)
            }
        }
    }
    fun setBackupConsent(given: Boolean) = prefs.setBackupConsent(given)

    // --- Scanning Entry Points ---
    fun startSmartScanner(mode: ScanMode = ScanMode.DOCUMENT, targetDocumentId: Long? = null) {
        if (mode == ScanMode.BOOK) {
            startCameraScan(mode = mode, targetDocumentId = targetDocumentId)
            return
        }
        val forId = mode == ScanMode.ID_CARD
        pendingMlKitForIdCard = forId
        pendingMlKitTargetDocId = targetDocumentId
        _events.tryEmit(
            UiEvent.LaunchMlKitScanner(
                pageLimit = if (forId) 2 else 20,
                forIdCard = forId,
                targetDocumentId = targetDocumentId
            )
        )
    }

    fun startCameraScan(mode: ScanMode = ScanMode.DOCUMENT, targetDocumentId: Long? = null, idSide: String = "NONE") {
        _activeScanMode.value = mode
        _route.value = ScreenRoute.Camera(targetDocumentId = targetDocumentId, mode = mode, idSide = idSide)
    }

    fun startIdCardWorkflow() {
        _idCardSession.value = IdCardSession()
        _route.value = ScreenRoute.IdCardSetup
    }

    fun selectIdCardType(type: IdCardType) {
        _idCardSession.value = _idCardSession.value.copy(cardType = type)
    }

    fun captureIdCardSide(isBack: Boolean) {
        _idCardSession.value = _idCardSession.value.copy(capturingBack = isBack)
        startCameraScan(mode = ScanMode.ID_CARD, idSide = if (isBack) "BACK" else "FRONT")
    }

    fun updateIdCardLayout(layout: IdCardLayout) {
        _idCardSession.value = _idCardSession.value.copy(layout = layout)
    }

    fun updateIdCardMargin(marginDp: Int) {
        _idCardSession.value = _idCardSession.value.copy(marginDp = marginDp.coerceIn(8, 80))
    }

    fun updateIdCardSpacing(spacingDp: Int) {
        _idCardSession.value = _idCardSession.value.copy(spacingDp = spacingDp.coerceIn(4, 72))
    }

    fun updateIdCardScale(scale: Float) {
        _idCardSession.value = _idCardSession.value.copy(cardScale = scale.coerceIn(0.65f, 1.0f))
    }

    fun toggleIdCardBorder(show: Boolean) {
        _idCardSession.value = _idCardSession.value.copy(showBorder = show)
    }

    fun updateIdCardExportFormat(format: ExportFormat) {
        _idCardSession.value = _idCardSession.value.copy(exportFormat = format)
    }

    fun updateIdCardCustomSize(widthPx: Int, heightPx: Int) {
        _idCardSession.value = _idCardSession.value.copy(
            customWidthPx = widthPx.coerceIn(600, 2400),
            customHeightPx = heightPx.coerceIn(600, 2600)
        )
    }

    fun openIdCardPreview() {
        _route.value = ScreenRoute.IdCardPreview
    }

    fun editIdCardSide(isBack: Boolean) {
        val session = _idCardSession.value
        val rawPath = if (isBack) session.backRawPath ?: session.backProcessedPath else session.frontRawPath ?: session.frontProcessedPath
        if (rawPath == null || !File(rawPath).exists()) {
            _events.tryEmit(UiEvent.ShowMessage("Capture the ${if (isBack) "back" else "front"} side first"))
            return
        }
        val usingProcessedFallback = if (isBack) session.backRawPath == null else session.frontRawPath == null
        viewModelScope.launch {
            setBusy(true, "Opening ${if (isBack) "back" else "front"} side...")
            val bmp = withContext(Dispatchers.IO) { DocumentProcessor.decodeBitmap(rawPath, maxDimension = 1800) }
            setBusy(false)
            if (bmp == null) {
                _events.tryEmit(UiEvent.ShowMessage("Could not open ${if (isBack) "back" else "front"} side image"))
                return@launch
            }
            val w = bmp.width
            val h = bmp.height
            bmp.recycle()
            _idCardSession.value = session.copy(capturingBack = isBack)
            _pendingEdit.value = PendingPageEdit(
                documentId = null,
                existingPageId = null,
                rawImagePath = rawPath,
                imageWidth = w,
                imageHeight = h,
                quad = if (isBack) session.backQuad else session.frontQuad,
                filter = if (isBack) session.backFilter else session.frontFilter,
                rotationDegrees = if (usingProcessedFallback) 0 else if (isBack) session.backRotation else session.frontRotation,
                sideLabel = if (isBack) "BACK" else "FRONT",
                docType = DocType.ID_CARD,
                isSensitive = true
            )
            _route.value = ScreenRoute.Crop
        }
    }

    fun rotateIdCardSide(isBack: Boolean, deltaDegrees: Int = 90) {
        val session = _idCardSession.value
        val currentProcessed = (if (isBack) session.backProcessedPath else session.frontProcessedPath) ?: return
        viewModelScope.launch {
            setBusy(true, "Rotating ${if (isBack) "back" else "front"} side...")
            val sideTag = if (isBack) "BACK" else "FRONT"
            val rotatedFile = File(repository.stagingDir, "id_${sideTag}_rot_${System.currentTimeMillis()}.jpg")
            val ok = DocumentProcessor.rotateSavedImage(currentProcessed, deltaDegrees, rotatedFile)
            setBusy(false)
            if (!ok) {
                runCatching { rotatedFile.delete() }
                _events.tryEmit(UiEvent.ShowMessage("Could not rotate ${sideTag.lowercase()} side"))
                return@launch
            }
            val newRot = (((if (isBack) session.backRotation else session.frontRotation) + deltaDegrees) % 360 + 360) % 360
            _idCardSession.value = if (isBack) {
                session.copy(backProcessedPath = rotatedFile.absolutePath, backRotation = newRot)
            } else {
                session.copy(frontProcessedPath = rotatedFile.absolutePath, frontRotation = newRot)
            }
            if (currentProcessed != rotatedFile.absolutePath && currentProcessed.startsWith(repository.stagingDir.absolutePath)) {
                runCatching { File(currentProcessed).delete() }
            }
        }
    }

    fun requestGalleryImport(targetDocumentId: Long? = null) {
        _activeScanMode.value = ScanMode.DOCUMENT
        _pendingEdit.value = null
        pendingGalleryDocId = targetDocumentId
        pendingGalleryAppend = false
        pendingGalleryForIdCard = false
        _route.value = if (targetDocumentId != null) ScreenRoute.Document(targetDocumentId) else _route.value
        _events.tryEmit(UiEvent.LaunchGalleryPicker)
    }

    fun requestIdCardGalleryImport() {
        pendingGalleryDocId = null
        pendingGalleryAppend = false
        pendingGalleryForIdCard = true
        _events.tryEmit(UiEvent.LaunchGalleryPicker)
    }

    fun requestAddMoreGalleryImages() {
        pendingGalleryAppend = true
        pendingGalleryForIdCard = false
        _events.tryEmit(UiEvent.LaunchGalleryPicker)
    }

    fun requestImagesToPdf() {
        pendingGalleryDocId = null
        pendingGalleryAppend = false
        pendingGalleryForIdCard = false
        _events.tryEmit(UiEvent.LaunchImagesToPdfPicker)
    }

    fun requestPdfImport() {
        _events.tryEmit(UiEvent.LaunchPdfImportPicker)
    }

    fun openDocument(documentId: Long) {
        undoStack.clear()
        redoStack.clear()
        _canUndo.value = false
        _canRedo.value = false
        _route.value = ScreenRoute.Document(documentId)
    }

    fun openPagePreview(documentId: Long, index: Int) {
        _route.value = ScreenRoute.PagePreview(documentId, index)
    }

    // --- Draft Recovery ---
    fun resumeDraft() {
        val d = draft.value ?: return
        viewModelScope.launch {
            val bmp = withContext(Dispatchers.IO) { DocumentProcessor.decodeBitmap(d.rawImagePath, maxDimension = 1800) }
            if (bmp == null) {
                repository.clearDraft()
                _events.tryEmit(UiEvent.ShowMessage("Draft image is no longer available"))
                return@launch
            }
            val w = bmp.width
            val h = bmp.height
            bmp.recycle()
            _pendingEdit.value = PendingPageEdit(
                documentId = d.documentId,
                existingPageId = null,
                rawImagePath = d.rawImagePath,
                imageWidth = w,
                imageHeight = h,
                quad = d.quad,
                filter = d.filter,
                docType = d.docType,
                sideLabel = d.sideLabel,
                isSensitive = d.docType == DocType.ID_CARD
            )
            _route.value = ScreenRoute.Crop
        }
    }

    fun discardDraft() {
        viewModelScope.launch { repository.clearDraft() }
    }

    // --- Capture & Import Handlers ---
    fun onCameraPhotoCaptured(rawFile: File, targetDocumentId: Long?, mode: ScanMode, idSide: String) {
        viewModelScope.launch {
            setBusy(true, if (mode == ScanMode.BOOK) "Splitting book spread..." else "Detecting page edges...")
            val dims = DocumentProcessor.normalizeCapturedFile(rawFile, maxDimension = 2200)
            if (dims == null) {
                setBusy(false)
                _events.tryEmit(UiEvent.ShowMessage("Could not read captured photo"))
                return@launch
            }

            // Book spread mode: split left & right halves into two pages directly!
            if (mode == ScanMode.BOOK) {
                val leftFile = repository.newStagingRawFile()
                val rightFile = repository.newStagingRawFile()
                val splitOk = DocumentProcessor.splitBookSpread(rawFile, leftFile, rightFile)
                if (splitOk) {
                    val leftProc = repository.newStagingPreviewFile()
                    val rightProc = repository.newStagingPreviewFile()
                    val filter = prefs.settings.value.defaultFilter
                    DocumentProcessor.processPage(leftFile.absolutePath, CropQuad.full(), filter, 0.56f, 0, leftProc)
                    DocumentProcessor.processPage(rightFile.absolutePath, CropQuad.full(), filter, 0.56f, 0, rightProc)
                    val docId = if (targetDocumentId != null) {
                        repository.saveNewOrUpdatedPage(targetDocumentId, null, leftFile.absolutePath, leftProc.absolutePath, CropQuad.full(), filter, 0.56f, docType = DocType.BOOK)
                        repository.saveNewOrUpdatedPage(targetDocumentId, null, rightFile.absolutePath, rightProc.absolutePath, CropQuad.full(), filter, 0.56f, docType = DocType.BOOK)
                    } else {
                        repository.createDocumentFromPagePairs(
                            title = "Book Spread",
                            pages = listOf(
                                Triple(leftFile, leftProc, "NONE"),
                                Triple(rightFile, rightProc, "NONE")
                            ),
                            docType = DocType.BOOK,
                            filter = filter
                        )
                    }
                    runCatching { rawFile.delete() }
                    runCatching { leftFile.delete() }
                    runCatching { rightFile.delete() }
                    runCatching { leftProc.delete() }
                    runCatching { rightProc.delete() }
                    setBusy(false)
                    openDocument(docId)
                    _events.tryEmit(UiEvent.ShowMessage("Book spread split into 2 pages"))
                    return@launch
                } else {
                    runCatching { leftFile.delete() }
                    runCatching { rightFile.delete() }
                    _events.tryEmit(UiEvent.ShowMessage("Could not split spread — adjust corners manually"))
                }
            }

            // Quick Scan skips crop editor when edges are clear and saves immediately
            val detected = withContext(Dispatchers.Default) {
                val bmp = DocumentProcessor.decodeBitmap(rawFile.absolutePath, maxDimension = 420)
                try { bmp?.let { EdgeDetector.detectFromBitmap(it, maxSide = 220) } } finally { bmp?.recycle() }
            }
            val initialQuad = detected ?: CropQuad.defaultInset(0.08f)

            if (mode == ScanMode.QUICK_SCAN && targetDocumentId == null) {
                val proc = repository.newStagingPreviewFile()
                val filter = prefs.settings.value.defaultFilter
                val ok = DocumentProcessor.processPage(rawFile.absolutePath, initialQuad, filter, 0.58f, 0, proc)
                setBusy(false)
                if (ok) {
                    val docId = repository.saveNewOrUpdatedPage(
                        documentId = null, existingPageId = null,
                        rawSourcePath = rawFile.absolutePath, processedSourcePath = proc.absolutePath,
                        quad = initialQuad, filter = filter, clarity = 0.58f, docType = DocType.DOCUMENT
                    )
                    openDocument(docId)
                    _events.tryEmit(UiEvent.ShowMessage("Quick scan saved"))
                } else {
                    runCatching { rawFile.delete() }
                    runCatching { proc.delete() }
                    _events.tryEmit(UiEvent.ShowMessage("Could not process page"))
                }
                return@launch
            }

            val isId = mode == ScanMode.ID_CARD
            val defaultFilter = if (isId) ScanFilter.ORIGINAL else prefs.settings.value.defaultFilter
            val edit = PendingPageEdit(
                documentId = targetDocumentId,
                existingPageId = null,
                rawImagePath = rawFile.absolutePath,
                imageWidth = dims.first,
                imageHeight = dims.second,
                quad = initialQuad,
                filter = defaultFilter,
                sideLabel = idSide,
                docType = if (isId) DocType.ID_CARD else DocType.DOCUMENT,
                isSensitive = isId
            )
            _pendingEdit.value = edit
            repository.saveDraft(rawFile.absolutePath, targetDocumentId, edit.docType, idSide, initialQuad, defaultFilter)
            setBusy(false)
            _route.value = ScreenRoute.Crop
        }
    }

    fun onMlKitPagesScanned(uris: List<Uri>, forIdCard: Boolean, targetDocumentId: Long?) {
        if (uris.isEmpty()) return
        viewModelScope.launch {
            setBusy(true, "Importing ${uris.size} scanned page(s)...")
            val ctx = getApplication<Application>()
            val imported = mutableListOf<GalleryPickedItem>()
            for (uri in uris) {
                val rawFile = repository.newStagingRawFile()
                val dims = DocumentProcessor.copyUriToNormalizedJpeg(ctx, uri, rawFile, maxDimension = 2200)
                if (dims != null) {
                    imported.add(
                        GalleryPickedItem(
                            id = UUID.randomUUID().toString(),
                            rawPath = rawFile.absolutePath,
                            displayPath = rawFile.absolutePath
                        )
                    )
                } else {
                    runCatching { rawFile.delete() }
                }
            }
            if (imported.isEmpty()) {
                setBusy(false)
                _events.tryEmit(UiEvent.ShowMessage("No scanned images could be imported"))
                return@launch
            }
            if (forIdCard) {
                val first = imported.first()
                val second = imported.getOrNull(1)
                val session = _idCardSession.value
                _idCardSession.value = session.copy(
                    frontRawPath = first.rawPath,
                    frontProcessedPath = first.displayPath,
                    frontQuad = CropQuad.full(),
                    frontFilter = ScanFilter.ORIGINAL,
                    backRawPath = second?.rawPath ?: session.backRawPath,
                    backProcessedPath = second?.displayPath ?: session.backProcessedPath,
                    backQuad = if (second != null) CropQuad.full() else session.backQuad,
                    backFilter = ScanFilter.ORIGINAL,
                    capturingBack = false
                )
                setBusy(false)
                _route.value = if (second != null) ScreenRoute.IdCardPreview else ScreenRoute.IdCardSetup
                return@launch
            }
            val prepared = if (imported.size == 2) {
                listOf(
                    imported[0].copy(role = GalleryItemRole.FRONT),
                    imported[1].copy(role = GalleryItemRole.BACK)
                )
            } else imported
            _gallerySession.value = GalleryComposeSession(
                items = prepared,
                title = if (imported.size == 2) "ID Card Scan" else "Scanned Document",
                layout = if (imported.size == 2) PdfPageLayout.TWO_SIDE_BY_SIDE else PdfPageLayout.ONE_PER_PAGE,
                targetDocumentId = targetDocumentId
            )
            setBusy(false)
            _route.value = ScreenRoute.GalleryCompose
        }
    }

    fun onGalleryImagesPicked(uris: List<Uri>, targetDocumentId: Long? = null, asDirectPdfDoc: Boolean = false) {
        if (uris.isEmpty()) return
        val append = pendingGalleryAppend
        val forIdCard = pendingGalleryForIdCard
        pendingGalleryAppend = false
        pendingGalleryForIdCard = false

        viewModelScope.launch {
            setBusy(true, "Loading ${uris.size} image(s)...")
            val ctx = getApplication<Application>()
            val imported = mutableListOf<GalleryPickedItem>()
            for (uri in uris) {
                val rawFile = repository.newStagingRawFile()
                val dims = DocumentProcessor.copyUriToNormalizedJpeg(ctx, uri, rawFile, maxDimension = 2200)
                if (dims != null) {
                    imported.add(
                        GalleryPickedItem(
                            id = UUID.randomUUID().toString(),
                            rawPath = rawFile.absolutePath,
                            displayPath = rawFile.absolutePath
                        )
                    )
                } else {
                    runCatching { rawFile.delete() }
                }
            }
            if (imported.isEmpty()) {
                setBusy(false)
                _events.tryEmit(UiEvent.ShowMessage("No readable images selected"))
                return@launch
            }

            if (forIdCard) {
                val first = imported.first()
                val second = imported.getOrNull(1)
                val session = _idCardSession.value
                _idCardSession.value = session.copy(
                    frontRawPath = first.rawPath,
                    frontProcessedPath = first.displayPath,
                    frontQuad = CropQuad.full(),
                    frontFilter = ScanFilter.ORIGINAL,
                    backRawPath = second?.rawPath ?: session.backRawPath,
                    backProcessedPath = second?.displayPath ?: session.backProcessedPath,
                    backQuad = if (second != null) CropQuad.full() else session.backQuad,
                    backFilter = ScanFilter.ORIGINAL,
                    capturingBack = false
                )
                setBusy(false)
                _route.value = if (second != null) ScreenRoute.IdCardPreview else ScreenRoute.IdCardSetup
                return@launch
            }

            if (append) {
                val current = _gallerySession.value
                _gallerySession.value = current.copy(items = current.items + imported)
                setBusy(false)
                _route.value = ScreenRoute.GalleryCompose
                return@launch
            }

            // Smart defaults: 2 picked images default to Front + Back side-by-side on 1 A4 Landscape page
            // so users never accidentally export two ID sides on separate pages without choosing!
            val prepared = if (imported.size == 2) {
                listOf(
                    imported[0].copy(role = GalleryItemRole.FRONT),
                    imported[1].copy(role = GalleryItemRole.BACK)
                )
            } else imported
            val defaultLayout = if (imported.size == 2) PdfPageLayout.TWO_SIDE_BY_SIDE else PdfPageLayout.ONE_PER_PAGE
            val defaultTitle = when {
                imported.size == 2 -> "ID Card Document"
                asDirectPdfDoc -> "Images PDF (${imported.size}p)"
                else -> "Scanned Document"
            }
            _gallerySession.value = GalleryComposeSession(
                items = prepared,
                title = defaultTitle,
                layout = defaultLayout,
                pageSize = PdfPageSize.A4,
                targetDocumentId = targetDocumentId
            )
            setBusy(false)
            _route.value = ScreenRoute.GalleryCompose
        }
    }

    fun requestPdfViewer() {
        _events.tryEmit(UiEvent.LaunchPdfViewerPicker)
    }

    fun openPdfInViewer(uri: Uri) {
        viewModelScope.launch {
            setBusy(true, "Opening PDF...")
            val ctx = getApplication<Application>()
            val staged = withContext(Dispatchers.IO) {
                runCatching {
                    val cutoff = System.currentTimeMillis() - 3_600_000L
                    repository.stagingDir.listFiles()?.forEach { f ->
                        if (f.name.startsWith("viewer_") && f.name.endsWith(".pdf") && f.lastModified() < cutoff) {
                            f.delete()
                        }
                    }
                }
                com.example.imaging.PdfValidator.stagePdfUri(ctx, uri, repository.stagingDir)
            }
            setBusy(false)
            when (staged) {
                is com.example.imaging.PdfOpenValidation.Invalid -> {
                    _events.tryEmit(UiEvent.ShowMessage(staged.userMessage))
                }
                is com.example.imaging.PdfOpenValidation.Valid -> {
                    _pdfPreviewState.value = PdfPreviewState(
                        pdfFile = staged.file,
                        title = staged.displayName.removeSuffix(".pdf").ifBlank { "PDF Document" },
                        layoutLabel = "PDF Viewer",
                        returnRoute = lastReturnTab,
                        isStandaloneViewer = true
                    )
                    _route.value = ScreenRoute.PdfPreview
                }
            }
        }
    }

    fun onPdfPickedForImport(uri: Uri) {
        viewModelScope.launch {
            setBusy(true, "Importing PDF pages...")
            val ctx = getApplication<Application>()
            val validation = withContext(Dispatchers.IO) {
                com.example.imaging.PdfValidator.stagePdfUri(ctx, uri, repository.stagingDir)
            }
            if (validation is com.example.imaging.PdfOpenValidation.Invalid) {
                setBusy(false)
                _events.tryEmit(UiEvent.ShowMessage(validation.userMessage))
                return@launch
            }
            val valid = validation as com.example.imaging.PdfOpenValidation.Valid
            val rendered = PdfExporter.renderPdfUriToImages(ctx, Uri.fromFile(valid.file), repository.stagingDir, maxDimension = 1750)
            runCatching { valid.file.delete() }
            if (rendered.isEmpty()) {
                setBusy(false)
                _events.tryEmit(UiEvent.ShowMessage("Could not import PDF pages (password-protected, corrupted, or unsupported format)."))
                return@launch
            }
            val title = valid.displayName.removeSuffix(".pdf").ifBlank { "Imported PDF" }
            val docId = repository.createDocumentFromImages(
                title = title,
                imageFiles = rendered.map { it to "NONE" },
                docType = DocType.PDF_IMPORT,
                filter = ScanFilter.ORIGINAL
            )
            rendered.forEach { runCatching { it.delete() } }
            setBusy(false)
            openDocument(docId)
            _events.tryEmit(UiEvent.ShowMessage("Imported ${rendered.size} PDF page(s)"))
        }
    }

    fun returnToCropFromEnhance() {
        if (_pendingEdit.value != null) {
            _route.value = ScreenRoute.Crop
        }
    }

    // --- Crop & Enhance ---
    fun updateCorner(handle: CornerHandle, point: NormPoint) {
        val current = _pendingEdit.value ?: return
        val updated = current.copy(quad = current.quad.withCorner(handle, point))
        _pendingEdit.value = updated
    }

    fun updateQuad(quad: CropQuad) {
        val current = _pendingEdit.value ?: return
        _pendingEdit.value = current.copy(quad = quad)
    }

    fun autoDetectCropEdges() {
        val current = _pendingEdit.value ?: return
        viewModelScope.launch {
            setBusy(true, "Finding page edges...")
            val detected = withContext(Dispatchers.Default) {
                val bmp = DocumentProcessor.decodeBitmap(current.rawImagePath, maxDimension = 460)
                try { bmp?.let { EdgeDetector.detectFromBitmap(it, maxSide = 220) } } finally { bmp?.recycle() }
            }
            setBusy(false)
            if (detected != null) {
                _pendingEdit.value = current.copy(quad = detected)
                _events.tryEmit(UiEvent.ShowMessage("Page edges updated"))
            } else {
                _events.tryEmit(UiEvent.ShowMessage("No clear edges found — drag corners manually"))
            }
        }
    }

    fun setFullPageCrop() {
        val current = _pendingEdit.value ?: return
        _pendingEdit.value = current.copy(quad = CropQuad.full())
    }

    fun rotatePendingPage(deltaDegrees: Int) {
        val current = _pendingEdit.value ?: return
        val newRot = ((current.rotationDegrees + deltaDegrees) % 360 + 360) % 360
        val updated = current.copy(rotationDegrees = newRot)
        _pendingEdit.value = updated
        if (_route.value is ScreenRoute.Enhance) {
            regenerateEnhancePreview(updated)
        }
    }

    fun proceedToEnhance() {
        val current = _pendingEdit.value ?: return
        if (!current.quad.isValidConvex(minArea = 0.01f)) {
            _events.tryEmit(UiEvent.ShowMessage("Adjust corners into a valid rectangle"))
            return
        }
        enhanceUndoStack.clear()
        enhanceRedoStack.clear()
        _canUndoEnhance.value = false
        _canRedoEnhance.value = false
        viewModelScope.launch {
            repository.saveDraft(current.rawImagePath, current.documentId, current.docType, current.sideLabel, current.quad, current.filter)
        }
        _route.value = ScreenRoute.Enhance
        regenerateEnhancePreview(current)
    }

    private fun pushEnhanceUndo(edit: PendingPageEdit) {
        enhanceUndoStack.addLast(edit.filter to edit.adjustments)
        if (enhanceUndoStack.size > 25) enhanceUndoStack.removeFirst()
        enhanceRedoStack.clear()
        _canUndoEnhance.value = enhanceUndoStack.isNotEmpty()
        _canRedoEnhance.value = false
    }

    fun undoEnhanceChange() {
        val current = _pendingEdit.value ?: return
        val prev = enhanceUndoStack.removeLastOrNull() ?: return
        enhanceRedoStack.addLast(current.filter to current.adjustments)
        val updated = current.copy(
            filter = prev.first,
            adjustments = prev.second,
            brightness = prev.second.brightness,
            contrast = prev.second.contrast,
            sharpness = prev.second.sharpness
        )
        _pendingEdit.value = updated
        _canUndoEnhance.value = enhanceUndoStack.isNotEmpty()
        _canRedoEnhance.value = enhanceRedoStack.isNotEmpty()
        regenerateEnhancePreview(updated)
    }

    fun redoEnhanceChange() {
        val current = _pendingEdit.value ?: return
        val next = enhanceRedoStack.removeLastOrNull() ?: return
        enhanceUndoStack.addLast(current.filter to current.adjustments)
        val updated = current.copy(
            filter = next.first,
            adjustments = next.second,
            brightness = next.second.brightness,
            contrast = next.second.contrast,
            sharpness = next.second.sharpness
        )
        _pendingEdit.value = updated
        _canUndoEnhance.value = enhanceUndoStack.isNotEmpty()
        _canRedoEnhance.value = enhanceRedoStack.isNotEmpty()
        regenerateEnhancePreview(updated)
    }

    fun setPendingFilter(filter: ScanFilter) {
        val current = _pendingEdit.value ?: return
        pushEnhanceUndo(current)
        val updated = current.copy(filter = filter)
        _pendingEdit.value = updated
        regenerateEnhancePreview(updated)
    }

    fun setPendingClarity(clarity: Float) {
        val current = _pendingEdit.value ?: return
        val updated = current.copy(clarity = clarity.coerceIn(0f, 1f))
        _pendingEdit.value = updated
        regenerateEnhancePreview(updated, debounceMs = 90L)
    }

    fun setPendingAdjustments(adjustments: ImageAdjustments, recordUndo: Boolean = false) {
        val current = _pendingEdit.value ?: return
        if (recordUndo) pushEnhanceUndo(current)
        val updated = current.copy(
            brightness = adjustments.brightness,
            contrast = adjustments.contrast,
            sharpness = adjustments.sharpness,
            adjustments = adjustments
        )
        _pendingEdit.value = updated
        regenerateEnhancePreview(updated, debounceMs = 85L)
    }

    fun setPendingBrightness(brightness: Float) {
        val current = _pendingEdit.value ?: return
        setPendingAdjustments(current.adjustments.copy(brightness = brightness.coerceIn(-1f, 1f)))
    }

    fun setPendingContrast(contrast: Float) {
        val current = _pendingEdit.value ?: return
        setPendingAdjustments(current.adjustments.copy(contrast = contrast.coerceIn(0.5f, 2f)))
    }

    fun setPendingSharpness(sharpness: Float) {
        val current = _pendingEdit.value ?: return
        setPendingAdjustments(current.adjustments.copy(sharpness = sharpness.coerceIn(0f, 1f)))
    }

    fun resetEnhancementsToOriginal() {
        val current = _pendingEdit.value ?: return
        pushEnhanceUndo(current)
        val neutral = ImageAdjustments(sharpness = 0f)
        val updated = current.copy(
            filter = ScanFilter.ORIGINAL,
            clarity = 0.55f,
            brightness = 0f,
            contrast = 1f,
            sharpness = 0f,
            adjustments = neutral
        )
        _pendingEdit.value = updated
        regenerateEnhancePreview(updated)
    }

    fun applyCurrentEnhanceToAllPages() {
        val current = _pendingEdit.value ?: return
        val docId = current.documentId ?: return
        previewJob?.cancel()
        viewModelScope.launch {
            val doc = repository.getDocument(docId) ?: return@launch
            setBusy(true, "Applying to all ${doc.pages.size} pages...")
            var count = 0
            for (page in doc.pages) {
                val out = repository.newStagingPreviewFile()
                val ok = DocumentProcessor.processPage(
                    rawImagePath = page.rawImagePath,
                    quad = page.quad,
                    filter = current.filter,
                    clarity = current.clarity,
                    rotationDegrees = page.rotationDegrees,
                    outputFile = out,
                    brightness = current.adjustments.brightness,
                    contrast = current.adjustments.contrast,
                    sharpness = current.adjustments.sharpness,
                    maxDimension = 1800,
                    adjustments = current.adjustments
                )
                if (ok) {
                    repository.updatePageImageOnly(page, out.absolutePath, current.filter, current.clarity, page.rotationDegrees)
                    count++
                } else {
                    runCatching { out.delete() }
                }
            }
            _pendingEdit.value = null
            setBusy(false)
            openDocument(docId)
            _events.tryEmit(UiEvent.ShowMessage("Applied ${current.filter.displayLabel} to $count page(s)"))
        }
    }

    private fun regenerateEnhancePreview(edit: PendingPageEdit, debounceMs: Long = 0L) {
        previewJob?.cancel()
        previewJob = viewModelScope.launch {
            if (debounceMs > 0L) delay(debounceMs)
            setBusy(true, "Applying ${edit.filter.displayLabel}...")
            val outFile = repository.newStagingPreviewFile()
            val ok = DocumentProcessor.processPage(
                rawImagePath = edit.rawImagePath,
                quad = edit.quad,
                filter = edit.filter,
                clarity = edit.clarity,
                rotationDegrees = edit.rotationDegrees,
                outputFile = outFile,
                brightness = edit.adjustments.brightness,
                contrast = edit.adjustments.contrast,
                sharpness = edit.adjustments.sharpness,
                maxDimension = 1400,
                adjustments = edit.adjustments
            )
            setBusy(false)
            if (ok) {
                val old = _pendingEdit.value?.processedPreviewPath
                _pendingEdit.value = _pendingEdit.value?.copy(processedPreviewPath = outFile.absolutePath)
                if (old != null && old != outFile.absolutePath && old.startsWith(repository.stagingDir.absolutePath)) {
                    runCatching { File(old).delete() }
                }
            }
        }
    }

    fun commitPendingPage() {
        val current = _pendingEdit.value ?: return
        previewJob?.cancel()
        viewModelScope.launch {
            setBusy(true, "Saving page...")
            val finalFile = repository.newStagingPreviewFile()
            val ok = DocumentProcessor.processPage(
                rawImagePath = current.rawImagePath,
                quad = current.quad,
                filter = current.filter,
                clarity = current.clarity,
                rotationDegrees = current.rotationDegrees,
                outputFile = finalFile,
                brightness = current.adjustments.brightness,
                contrast = current.adjustments.contrast,
                sharpness = current.adjustments.sharpness,
                maxDimension = 1850,
                adjustments = current.adjustments
            )
            if (!ok) {
                setBusy(false)
                _events.tryEmit(UiEvent.ShowMessage("Failed to save straightened page"))
                return@launch
            }

            // Route ID Card side back into the guided ID Card workflow (never overwrite the opposite side)
            if (current.docType == DocType.ID_CARD && current.existingPageId == null && current.documentId == null) {
                val isBack = current.sideLabel == "BACK"
                val sideKey = if (isBack) "BACK" else "FRONT"
                val stamp = System.currentTimeMillis()
                val dest = File(repository.stagingDir, "id_${sideKey}_$stamp.jpg")
                finalFile.copyTo(dest, overwrite = true)
                val rawDest = File(repository.stagingDir, "id_raw_${sideKey}_$stamp.jpg")
                File(current.rawImagePath).copyTo(rawDest, overwrite = true)
                runCatching { finalFile.delete() }
                if (current.rawImagePath.startsWith(repository.stagingDir.absolutePath) && current.rawImagePath != rawDest.absolutePath) {
                    runCatching { File(current.rawImagePath).delete() }
                }
                val session = _idCardSession.value
                val normalizedRot = ((current.rotationDegrees % 360) + 360) % 360
                val updatedSession = if (isBack) {
                    session.copy(
                        backRawPath = rawDest.absolutePath,
                        backProcessedPath = dest.absolutePath,
                        backQuad = current.quad,
                        backFilter = current.filter,
                        backRotation = normalizedRot,
                        capturingBack = false
                    )
                } else {
                    session.copy(
                        frontRawPath = rawDest.absolutePath,
                        frontProcessedPath = dest.absolutePath,
                        frontQuad = current.quad,
                        frontFilter = current.filter,
                        frontRotation = normalizedRot,
                        capturingBack = false
                    )
                }
                _idCardSession.value = updatedSession
                repository.clearDraft()
                _pendingEdit.value = null
                setBusy(false)
                _route.value = if (updatedSession.frontProcessedPath != null && updatedSession.backProcessedPath != null) {
                    ScreenRoute.IdCardPreview
                } else {
                    ScreenRoute.IdCardSetup
                }
                return@launch
            }

            // Route edited Gallery Composer item back to GalleryCompose in place
            val galleryItemId = pendingGalleryItemId
            if (galleryItemId != null) {
                pendingGalleryItemId = null
                val session = _gallerySession.value
                val updatedItems = session.items.map { item ->
                    if (item.id == galleryItemId) {
                        item.copy(
                            displayPath = finalFile.absolutePath,
                            quad = current.quad,
                            filter = current.filter,
                            rotationDegrees = ((current.rotationDegrees % 360) + 360) % 360
                        )
                    } else item
                }
                _gallerySession.value = session.copy(items = updatedItems)
                _pendingEdit.value = null
                setBusy(false)
                _route.value = ScreenRoute.GalleryCompose
                return@launch
            }

            val savedDocId = repository.saveNewOrUpdatedPage(
                documentId = current.documentId,
                existingPageId = current.existingPageId,
                rawSourcePath = current.rawImagePath,
                processedSourcePath = finalFile.absolutePath,
                quad = current.quad,
                filter = current.filter,
                clarity = current.clarity,
                brightness = current.brightness,
                contrast = current.contrast,
                sharpness = current.sharpness,
                rotationDegrees = current.rotationDegrees,
                sideLabel = current.sideLabel,
                docType = current.docType,
                isSensitive = current.isSensitive
            )
            _pendingEdit.value = null
            setBusy(false)
            openDocument(savedDocId)
            maybeAutoBackupSingleDoc(savedDocId)
        }
    }

    // --- Gallery Composer Actions ---
    fun updateGalleryTitle(title: String) {
        _gallerySession.value = _gallerySession.value.copy(title = title)
    }

    fun updateGalleryLayout(layout: PdfPageLayout) {
        _gallerySession.value = _gallerySession.value.copy(layout = layout)
    }

    fun updateGalleryPageSize(pageSize: PdfPageSize) {
        _gallerySession.value = _gallerySession.value.copy(pageSize = pageSize)
    }

    fun toggleGalleryBorder(show: Boolean) {
        _gallerySession.value = _gallerySession.value.copy(showBorder = show)
    }

    fun moveGalleryItem(fromIndex: Int, toIndex: Int) {
        val current = _gallerySession.value.items.toMutableList()
        if (fromIndex !in current.indices || toIndex !in current.indices || fromIndex == toIndex) return
        val moved = current.removeAt(fromIndex)
        current.add(toIndex, moved)
        _gallerySession.value = _gallerySession.value.copy(items = current)
    }

    fun removeGalleryItem(itemId: String) {
        val remaining = _gallerySession.value.items.filterNot { it.id == itemId }
        _gallerySession.value = _gallerySession.value.copy(items = remaining)
        if (remaining.isEmpty()) goBackFromSubScreen()
    }

    fun setGalleryItemRole(itemId: String, role: GalleryItemRole) {
        val updated = _gallerySession.value.items.map { item ->
            when {
                item.id == itemId -> item.copy(role = role)
                role != GalleryItemRole.NONE && item.role == role -> item.copy(role = GalleryItemRole.NONE)
                else -> item
            }
        }
        // Keep Front before Back cleanly when both roles are set
        val ordered = updated.sortedBy {
            when (it.role) {
                GalleryItemRole.FRONT -> 0
                GalleryItemRole.BACK -> 1
                GalleryItemRole.NONE -> 2
            }
        }
        _gallerySession.value = _gallerySession.value.copy(items = ordered)
    }

    fun swapGalleryFrontBack() {
        val current = _gallerySession.value.items
        if (current.size != 2) return
        val swapped = listOf(
            current[1].copy(role = GalleryItemRole.FRONT),
            current[0].copy(role = GalleryItemRole.BACK)
        )
        _gallerySession.value = _gallerySession.value.copy(items = swapped)
    }

    fun rotateGalleryItem(itemId: String) {
        val item = _gallerySession.value.items.firstOrNull { it.id == itemId } ?: return
        viewModelScope.launch {
            setBusy(true, "Rotating image...")
            val rotatedFile = File(repository.stagingDir, "gal_rot_${System.currentTimeMillis()}.jpg")
            val ok = DocumentProcessor.rotateSavedImage(item.displayPath, 90, rotatedFile)
            setBusy(false)
            if (!ok) {
                runCatching { rotatedFile.delete() }
                _events.tryEmit(UiEvent.ShowMessage("Could not rotate image"))
                return@launch
            }
            val updated = _gallerySession.value.items.map {
                if (it.id == itemId) it.copy(
                    displayPath = rotatedFile.absolutePath,
                    rotationDegrees = (it.rotationDegrees + 90) % 360
                ) else it
            }
            _gallerySession.value = _gallerySession.value.copy(items = updated)
        }
    }

    fun editGalleryItemCrop(itemId: String) {
        val item = _gallerySession.value.items.firstOrNull { it.id == itemId } ?: return
        viewModelScope.launch {
            setBusy(true, "Opening image editor...")
            val bmp = withContext(Dispatchers.IO) { DocumentProcessor.decodeBitmap(item.rawPath, maxDimension = 1800) }
            val detected = withContext(Dispatchers.Default) {
                bmp?.let { EdgeDetector.detectFromBitmap(it, maxSide = 220) }
            }
            setBusy(false)
            if (bmp == null) {
                _events.tryEmit(UiEvent.ShowMessage("Could not open image for cropping"))
                return@launch
            }
            val w = bmp.width
            val h = bmp.height
            bmp.recycle()
            pendingGalleryItemId = item.id
            _pendingEdit.value = PendingPageEdit(
                documentId = null,
                existingPageId = null,
                rawImagePath = item.rawPath,
                imageWidth = w,
                imageHeight = h,
                quad = if (item.quad == CropQuad.full() && detected != null) detected else item.quad,
                filter = item.filter,
                rotationDegrees = item.rotationDegrees,
                sideLabel = item.role.name,
                docType = DocType.DOCUMENT
            )
            _route.value = ScreenRoute.Crop
        }
    }

    fun previewGalleryPdf() {
        val session = _gallerySession.value
        if (session.items.isEmpty()) return
        viewModelScope.launch {
            setBusy(true, "Generating PDF preview...")
            val stem = sanitizeFileStem(session.title)
            val previewFile = File(repository.exportsDir, "${stem}_preview.pdf")
            val opts = ExportOptions(
                format = ExportFormat.PDF,
                pageSize = session.pageSize,
                orientation = if (session.layout == PdfPageLayout.TWO_SIDE_BY_SIDE) PageOrientation.LANDSCAPE else PageOrientation.PORTRAIT,
                resolution = ExportResolution.HIGH,
                quality = 88,
                fileName = stem,
                marginPt = session.marginPt,
                itemSpacingPt = session.spacingPt,
                borderEnabled = session.showBorder,
                pageLayout = session.layout
            )
            val created = PdfExporter.writeComposedPdfFromPaths(
                imagePaths = session.items.map { it.displayPath },
                outputFile = previewFile,
                options = opts
            )
            setBusy(false)
            if (created == null) {
                _events.tryEmit(UiEvent.ShowMessage("Could not generate PDF preview"))
                return@launch
            }
            _pdfPreviewState.value = PdfPreviewState(
                pdfFile = created,
                title = session.title.ifBlank { "Document Preview" },
                layoutLabel = session.layout.label,
                returnRoute = ScreenRoute.GalleryCompose,
                pageLayout = session.layout
            )
            _route.value = ScreenRoute.PdfPreview
        }
    }

    fun saveGalleryComposedDocument() {
        val session = _gallerySession.value
        if (session.items.isEmpty()) return
        viewModelScope.launch {
            setBusy(true, "Saving document...")
            val title = session.title.trim().ifEmpty { "Scanned Document" }
            val pairs = session.items.map { item ->
                Triple(File(item.rawPath), File(item.displayPath), item.role.name)
            }
            val docId = if (session.targetDocumentId != null) {
                pairs.forEach { (raw, proc, role) ->
                    repository.saveNewOrUpdatedPage(
                        documentId = session.targetDocumentId,
                        existingPageId = null,
                        rawSourcePath = raw.absolutePath,
                        processedSourcePath = proc.absolutePath,
                        quad = CropQuad.full(),
                        filter = ScanFilter.ORIGINAL,
                        clarity = 0.5f,
                        sideLabel = role
                    )
                }
                session.targetDocumentId
            } else {
                repository.createDocumentFromPagePairs(
                    title = title,
                    pages = pairs,
                    docType = if (session.layout == PdfPageLayout.TWO_SIDE_BY_SIDE && pairs.size == 2) DocType.ID_CARD else DocType.DOCUMENT,
                    filter = ScanFilter.ORIGINAL
                )
            }
            setBusy(false)
            _gallerySession.value = GalleryComposeSession()
            openDocument(docId)
            _events.tryEmit(UiEvent.ShowMessage("Saved $title (${pairs.size} image(s))"))
        }
    }

    fun saveGalleryCombinedImage(asPng: Boolean) {
        val session = _gallerySession.value
        if (session.items.size < 2) {
            _events.tryEmit(UiEvent.ShowMessage("Select at least 2 images to combine"))
            return
        }
        viewModelScope.launch {
            setBusy(true, "Creating combined ${if (asPng) "PNG" else "JPG"}...")
            val layout = when (session.layout) {
                PdfPageLayout.TWO_SIDE_BY_SIDE -> IdCardLayout.HORIZONTAL
                else -> IdCardLayout.SINGLE_A4
            }
            val ext = if (asPng) "png" else "jpg"
            val stem = sanitizeFileStem(session.title)
            val tmpFile = File(repository.stagingDir, "${stem}_combined_${System.currentTimeMillis()}.$ext")
            val ok = DocumentProcessor.composeIdCardSheet(
                frontPath = session.items[0].displayPath,
                backPath = session.items[1].displayPath,
                layout = layout,
                showBorder = session.showBorder,
                outputFile = tmpFile,
                saveAsPng = asPng
            )
            if (!ok) {
                setBusy(false)
                _events.tryEmit(UiEvent.ShowMessage("Could not create combined image"))
                return@launch
            }
            val bmp = withContext(Dispatchers.IO) { DocumentProcessor.decodeBitmap(tmpFile.absolutePath, maxDimension = 2200) }
            val savedName = if (bmp != null) {
                try {
                    saveBitmapToPictures(bmp, "${stem}_combined_${System.currentTimeMillis() % 100000}.$ext", asPng)
                } finally {
                    bmp.recycle()
                }
            } else null
            runCatching { tmpFile.delete() }
            setBusy(false)
            _events.tryEmit(
                UiEvent.ShowMessage(
                    if (savedName != null) "Saved combined ${ext.uppercase()} to Pictures/Docify"
                    else "Could not save combined image"
                )
            )
        }
    }

    fun saveGallerySeparateOriginals() {
        val session = _gallerySession.value
        if (session.items.isEmpty()) return
        viewModelScope.launch {
            setBusy(true, "Saving ${session.items.size} original image(s)...")
            val stem = sanitizeFileStem(session.title)
            val stamp = System.currentTimeMillis() % 100000
            var count = 0
            withContext(Dispatchers.IO) {
                session.items.forEachIndexed { idx, item ->
                    val label = when (item.role) {
                        GalleryItemRole.FRONT -> "front"
                        GalleryItemRole.BACK -> "back"
                        GalleryItemRole.NONE -> "page${idx + 1}"
                    }
                    val bmp = DocumentProcessor.decodeBitmap(item.displayPath, maxDimension = 2200) ?: return@forEachIndexed
                    try {
                        if (saveBitmapToPictures(bmp, "${stem}_${label}_${stamp}.jpg", asPng = false) != null) {
                            count++
                        }
                    } finally {
                        bmp.recycle()
                    }
                }
            }
            setBusy(false)
            _events.tryEmit(UiEvent.ShowMessage("Saved $count separate image(s) to Pictures/Docify"))
        }
    }

    fun previewIdCardPdf(customTitle: String? = null) {
        val session = _idCardSession.value
        val front = session.frontProcessedPath ?: return
        val back = session.backProcessedPath
        viewModelScope.launch {
            setBusy(true, "Generating ID card PDF preview...")
            val title = customTitle?.trim()?.ifEmpty { null } ?: session.cardType.label
            val stem = sanitizeFileStem(title)
            val previewFile = File(repository.exportsDir, "${stem}_id_preview.pdf")
            val paths = buildList {
                add(front)
                if (back != null && File(back).exists()) add(back)
            }
            val pageLayout = when {
                session.layout == IdCardLayout.SEPARATE_PAGES || back == null -> PdfPageLayout.ONE_PER_PAGE
                session.layout == IdCardLayout.HORIZONTAL -> PdfPageLayout.TWO_SIDE_BY_SIDE
                else -> PdfPageLayout.TWO_VERTICAL
            }
            val opts = ExportOptions(
                format = ExportFormat.PDF,
                pageSize = if (session.layout == IdCardLayout.SINGLE_A5) PdfPageSize.A5 else PdfPageSize.A4,
                orientation = if (pageLayout == PdfPageLayout.TWO_SIDE_BY_SIDE) PageOrientation.LANDSCAPE else PageOrientation.PORTRAIT,
                resolution = ExportResolution.HIGH,
                quality = 90,
                fileName = stem,
                marginPt = (session.marginDp * 0.65f).coerceIn(10f, 48f),
                itemSpacingPt = (session.spacingDp * 0.65f).coerceIn(8f, 40f),
                borderEnabled = session.showBorder,
                pageLayout = pageLayout
            )
            val created = PdfExporter.writeComposedPdfFromPaths(paths, previewFile, opts)
            setBusy(false)
            if (created == null) {
                _events.tryEmit(UiEvent.ShowMessage("Could not build ID card PDF preview"))
                return@launch
            }
            _pdfPreviewState.value = PdfPreviewState(
                pdfFile = created,
                title = title,
                layoutLabel = session.layout.label,
                returnRoute = ScreenRoute.IdCardPreview,
                pageLayout = pageLayout
            )
            _route.value = ScreenRoute.PdfPreview
        }
    }

    fun saveIdCardCombinedImage(customTitle: String? = null, asPng: Boolean) {
        val session = _idCardSession.value
        val front = session.frontProcessedPath ?: return
        val back = session.backProcessedPath
        viewModelScope.launch {
            val ext = if (asPng) "png" else "jpg"
            setBusy(true, "Saving combined ${ext.uppercase()}...")
            val title = customTitle?.trim()?.ifEmpty { null } ?: session.cardType.label
            val stem = sanitizeFileStem(title)
            val tmpFile = File(repository.stagingDir, "${stem}_combined_${System.currentTimeMillis()}.$ext")
            val ok = DocumentProcessor.composeIdCardSheet(
                frontPath = front,
                backPath = back,
                layout = if (session.layout == IdCardLayout.SEPARATE_PAGES) IdCardLayout.HORIZONTAL else session.layout,
                marginPx = session.marginDp * 2,
                spacingPx = session.spacingDp * 2,
                cardScale = session.cardScale,
                showBorder = session.showBorder,
                customWidthPx = session.customWidthPx,
                customHeightPx = session.customHeightPx,
                outputFile = tmpFile,
                saveAsPng = asPng
            )
            if (!ok) {
                setBusy(false)
                _events.tryEmit(UiEvent.ShowMessage("Could not create combined ${ext.uppercase()}"))
                return@launch
            }
            val bmp = withContext(Dispatchers.IO) { DocumentProcessor.decodeBitmap(tmpFile.absolutePath, maxDimension = 2200) }
            val savedName = if (bmp != null) {
                try {
                    saveBitmapToPictures(bmp, "${stem}_combined_${System.currentTimeMillis() % 100000}.$ext", asPng)
                } finally {
                    bmp.recycle()
                }
            } else null
            runCatching { tmpFile.delete() }
            setBusy(false)
            _events.tryEmit(
                UiEvent.ShowMessage(
                    if (savedName != null) "Saved combined ${ext.uppercase()} to Pictures/Docify"
                    else "Could not save image"
                )
            )
        }
    }

    fun previewExportPdf(docId: Long, options: ExportOptions) {
        viewModelScope.launch {
            val doc = repository.getDocument(docId) ?: return@launch
            _showExportSheetForDocId.value = null
            setBusy(true, "Generating final PDF preview...")
            val stem = sanitizeFileStem(options.fileName)
            val previewFile = File(repository.exportsDir, "${stem}_preview.pdf")
            val saved = PdfExporter.exportToFile(doc.pages, previewFile, options.copy(format = ExportFormat.PDF))
            setBusy(false)
            if (saved == null) {
                _events.tryEmit(UiEvent.ShowMessage("Could not generate PDF preview"))
                return@launch
            }
            _pdfPreviewState.value = PdfPreviewState(
                pdfFile = saved,
                title = doc.title,
                layoutLabel = options.pageLayout.label,
                returnRoute = ScreenRoute.Document(docId),
                pageLayout = options.pageLayout
            )
            _route.value = ScreenRoute.PdfPreview
        }
    }

    fun saveCurrentPreviewPdf() {
        val state = _pdfPreviewState.value ?: return
        val name = "${sanitizeFileStem(state.title)}.pdf"
        _events.tryEmit(UiEvent.RequestSaveRawFile(state.pdfFile, name, "application/pdf"))
    }

    fun shareCurrentPreviewPdf() {
        val state = _pdfPreviewState.value ?: return
        _events.tryEmit(UiEvent.ShareFile(state.pdfFile, "application/pdf", state.title))
    }

    fun shareDocumentAsLongImage(docId: Long) {
        viewModelScope.launch {
            val doc = repository.getDocument(docId) ?: return@launch
            if (doc.pages.isEmpty()) {
                _events.tryEmit(UiEvent.ShowMessage("Add at least one page before exporting a long image."))
                return@launch
            }
            setBusy(true, "Stitching long image...")
            val stem = sanitizeFileStem(doc.title)
            val outFile = File(repository.exportsDir, "${stem}_long.jpg")
            val result = PdfExporter.exportLongImage(doc.pages, outFile)
            setBusy(false)
            if (result != null) {
                _events.tryEmit(UiEvent.ShareFile(result, "image/jpeg", "${doc.title} (Long Image)"))
            } else {
                _events.tryEmit(UiEvent.ShowMessage("Could not generate long image for this document."))
            }
        }
    }

    fun shareCurrentPreviewAsLongImage() {
        val state = _pdfPreviewState.value ?: return
        viewModelScope.launch {
            setBusy(true, "Creating long image from PDF...")
            val ctx = getApplication<Application>()
            val rendered = PdfExporter.renderPdfUriToImages(
                ctx,
                Uri.fromFile(state.pdfFile),
                repository.stagingDir,
                maxDimension = 1400
            )
            if (rendered.isEmpty()) {
                setBusy(false)
                _events.tryEmit(UiEvent.ShowMessage("Could not render PDF pages into a long image."))
                return@launch
            }
            val fakePages = rendered.mapIndexed { idx, file ->
                ScanPage(
                    id = idx.toLong(),
                    documentId = 0L,
                    orderIndex = idx,
                    rawImagePath = file.absolutePath,
                    processedImagePath = file.absolutePath,
                    quad = CropQuad.full(),
                    filter = ScanFilter.ORIGINAL,
                    clarity = 0f
                )
            }
            val outFile = File(repository.exportsDir, "${sanitizeFileStem(state.title)}_long.jpg")
            val result = PdfExporter.exportLongImage(fakePages, outFile)
            rendered.forEach { runCatching { it.delete() } }
            setBusy(false)
            if (result != null) {
                _events.tryEmit(UiEvent.ShareFile(result, "image/jpeg", "${state.title} (Long Image)"))
            } else {
                _events.tryEmit(UiEvent.ShowMessage("Could not generate long image."))
            }
        }
    }

    fun exportCurrentPreviewAsImage(asPng: Boolean) {
        val state = _pdfPreviewState.value ?: return
        viewModelScope.launch {
            val ext = if (asPng) "png" else "jpg"
            setBusy(true, "Exporting preview page(s) as ${ext.uppercase()}...")
            val ctx = getApplication<Application>()
            val rendered = PdfExporter.renderPdfUriToImages(
                ctx,
                Uri.fromFile(state.pdfFile),
                repository.stagingDir,
                maxDimension = 2000
            )
            var count = 0
            val stem = sanitizeFileStem(state.title)
            val stamp = System.currentTimeMillis() % 100000
            withContext(Dispatchers.IO) {
                rendered.forEachIndexed { idx, file ->
                    val bmp = DocumentProcessor.decodeBitmap(file.absolutePath, maxDimension = 2200)
                    if (bmp != null) {
                        try {
                            val suffix = if (rendered.size > 1) "_p${idx + 1}" else ""
                            if (saveBitmapToPictures(bmp, "${stem}${suffix}_${stamp}.$ext", asPng) != null) {
                                count++
                            }
                        } finally {
                            bmp.recycle()
                        }
                    }
                    runCatching { file.delete() }
                }
            }
            setBusy(false)
            _events.tryEmit(
                UiEvent.ShowMessage(
                    if (count > 0) "Saved $count ${ext.uppercase()} image(s) to Pictures/Docify"
                    else "Could not export ${ext.uppercase()}"
                )
            )
        }
    }

    private fun saveBitmapToPictures(bmp: android.graphics.Bitmap, fileName: String, asPng: Boolean): String? {
        val ctx = getApplication<Application>()
        val mime = if (asPng) "image/png" else "image/jpeg"
        return runCatching {
            if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.Q) {
                val values = android.content.ContentValues().apply {
                    put(android.provider.MediaStore.Images.Media.DISPLAY_NAME, fileName)
                    put(android.provider.MediaStore.Images.Media.MIME_TYPE, mime)
                    put(android.provider.MediaStore.Images.Media.RELATIVE_PATH, "Pictures/Docify")
                    put(android.provider.MediaStore.Images.Media.IS_PENDING, 1)
                }
                val resolver = ctx.contentResolver
                val uri = resolver.insert(android.provider.MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values)
                    ?: return null
                resolver.openOutputStream(uri)?.use { out ->
                    val fmt = if (asPng) android.graphics.Bitmap.CompressFormat.PNG
                    else android.graphics.Bitmap.CompressFormat.JPEG
                    bmp.compress(fmt, if (asPng) 100 else 95, out)
                    out.flush()
                }
                values.clear()
                values.put(android.provider.MediaStore.Images.Media.IS_PENDING, 0)
                resolver.update(uri, values, null, null)
                fileName
            } else {
                val dest = File(repository.exportsDir, fileName)
                if (asPng) DocumentProcessor.savePng(bmp, dest)
                else DocumentProcessor.saveJpeg(bmp, dest, quality = 95)
                if (dest.exists() && dest.length() > 0L) dest.name else null
            }
        }.getOrNull()
    }

    fun saveIdCardDocument(customTitle: String? = null) {
        val session = _idCardSession.value
        val front = session.frontProcessedPath ?: return
        val back = session.backProcessedPath
        viewModelScope.launch {
            setBusy(true, "Building ID card layout...")
            val title = customTitle?.trim()?.ifEmpty { null } ?: session.cardType.label
            val docId = if (session.layout == IdCardLayout.SEPARATE_PAGES || back == null) {
                val pairs = mutableListOf(
                    Triple(File(session.frontRawPath ?: front), File(front), "FRONT")
                )
                if (back != null) {
                    pairs.add(Triple(File(session.backRawPath ?: back), File(back), "BACK"))
                }
                repository.createDocumentFromPagePairs(
                    title = title,
                    pages = pairs,
                    docType = DocType.ID_CARD,
                    isSensitive = true,
                    filter = session.frontFilter
                )
            } else {
                val sheetFile = repository.newStagingPreviewFile()
                val ok = DocumentProcessor.composeIdCardSheet(
                    frontPath = front,
                    backPath = back,
                    layout = session.layout,
                    marginPx = session.marginDp * 2,
                    spacingPx = session.spacingDp * 2,
                    cardScale = session.cardScale,
                    showBorder = session.showBorder,
                    customWidthPx = session.customWidthPx,
                    customHeightPx = session.customHeightPx,
                    outputFile = sheetFile
                )
                if (!ok) {
                    setBusy(false)
                    _events.tryEmit(UiEvent.ShowMessage("Could not build ID card sheet"))
                    return@launch
                }
                repository.createDocumentFromImages(
                    title = title,
                    imageFiles = listOf(sheetFile to "FRONT"),
                    docType = DocType.ID_CARD,
                    isSensitive = true,
                    filter = session.frontFilter
                ).also { runCatching { sheetFile.delete() } }
            }
            val chosenFormat = session.exportFormat
            setBusy(false)
            _idCardSession.value = IdCardSession()
            openDocument(docId)
            _events.tryEmit(UiEvent.ShowMessage("ID card saved locally (excluded from auto cloud backup)"))
            if (chosenFormat != ExportFormat.PDF) {
                val stem = sanitizeFileStem(title)
                shareExport(docId, ExportOptions(format = chosenFormat, fileName = stem))
            }
        }
    }

    fun saveIdCardSeparateOriginals(customTitle: String? = null) {
        val session = _idCardSession.value
        val frontPath = session.frontProcessedPath ?: return
        val backPath = session.backProcessedPath
        val chosenFmt = if (session.exportFormat == ExportFormat.PNG) ExportFormat.PNG else ExportFormat.JPG
        viewModelScope.launch {
            setBusy(true, "Saving separate ID card images...")
            val ctx = getApplication<Application>()
            val title = customTitle?.trim()?.ifEmpty { null } ?: session.cardType.label
            val stem = sanitizeFileStem(title)
            val stamp = System.currentTimeMillis() % 100000L
            val ext = if (chosenFmt == ExportFormat.PNG) "png" else "jpg"
            val mime = if (chosenFmt == ExportFormat.PNG) "image/png" else "image/jpeg"

            val savedNames = mutableListOf<String>()
            val sides = buildList {
                add("front" to frontPath)
                if (backPath != null && File(backPath).exists()) add("back" to backPath)
            }
            withContext(Dispatchers.IO) {
                for ((label, srcPath) in sides) {
                    val fileName = "${stem}_${label}_${stamp}.$ext"
                    val bmp = DocumentProcessor.decodeBitmap(srcPath, maxDimension = 2000) ?: continue
                    try {
                        if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.Q) {
                            val values = android.content.ContentValues().apply {
                                put(android.provider.MediaStore.Images.Media.DISPLAY_NAME, fileName)
                                put(android.provider.MediaStore.Images.Media.MIME_TYPE, mime)
                                put(android.provider.MediaStore.Images.Media.RELATIVE_PATH, "Pictures/Docify")
                                put(android.provider.MediaStore.Images.Media.IS_PENDING, 1)
                            }
                            val resolver = ctx.contentResolver
                            val uri = resolver.insert(android.provider.MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values)
                            if (uri != null) {
                                resolver.openOutputStream(uri)?.use { out ->
                                    val format = if (chosenFmt == ExportFormat.PNG) android.graphics.Bitmap.CompressFormat.PNG
                                    else android.graphics.Bitmap.CompressFormat.JPEG
                                    bmp.compress(format, if (chosenFmt == ExportFormat.PNG) 100 else 95, out)
                                    out.flush()
                                }
                                values.clear()
                                values.put(android.provider.MediaStore.Images.Media.IS_PENDING, 0)
                                resolver.update(uri, values, null, null)
                                savedNames.add(fileName)
                            }
                        } else {
                            val dest = File(repository.exportsDir, fileName)
                            if (chosenFmt == ExportFormat.PNG) DocumentProcessor.savePng(bmp, dest)
                            else DocumentProcessor.saveJpeg(bmp, dest, quality = 95)
                            if (dest.exists() && dest.length() > 0L) savedNames.add(dest.name)
                        }
                    } finally {
                        bmp.recycle()
                    }
                }
            }

            // Also persist the 2-page ID card document in Docify library (private, on-device only)
            val pairs = mutableListOf(Triple(File(session.frontRawPath ?: frontPath), File(frontPath), "FRONT"))
            if (backPath != null && File(backPath).exists()) {
                pairs.add(Triple(File(session.backRawPath ?: backPath), File(backPath), "BACK"))
            }
            val docId = repository.createDocumentFromPagePairs(
                title = title,
                pages = pairs,
                docType = DocType.ID_CARD,
                isSensitive = true,
                filter = session.frontFilter
            )
            setBusy(false)
            _idCardSession.value = IdCardSession()
            openDocument(docId)
            val locationHint = if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.Q) {
                "Pictures/Docify"
            } else {
                "Docify exports"
            }
            if (savedNames.isNotEmpty()) {
                _events.tryEmit(UiEvent.ShowMessage("Saved ${savedNames.size} separate image(s) to $locationHint"))
            } else {
                _events.tryEmit(UiEvent.ShowMessage("Saved locally, could not export to gallery"))
            }
        }
    }

    fun editExistingPage(page: ScanPage) {
        viewModelScope.launch {
            setBusy(true, "Opening page...")
            val parentDoc = repository.getDocument(page.documentId)
            val bmp = withContext(Dispatchers.IO) { DocumentProcessor.decodeBitmap(page.rawImagePath, maxDimension = 1800) }
            setBusy(false)
            if (bmp == null) {
                _events.tryEmit(UiEvent.ShowMessage("Original photo missing on device"))
                return@launch
            }
            val w = bmp.width; val h = bmp.height; bmp.recycle()
            _pendingEdit.value = PendingPageEdit(
                documentId = page.documentId,
                existingPageId = page.id,
                rawImagePath = page.rawImagePath,
                imageWidth = w,
                imageHeight = h,
                quad = page.quad,
                filter = page.filter,
                clarity = page.clarity,
                brightness = page.brightness,
                contrast = page.contrast,
                sharpness = page.sharpness,
                rotationDegrees = page.rotationDegrees,
                sideLabel = page.sideLabel,
                docType = parentDoc?.docType ?: DocType.DOCUMENT,
                isSensitive = parentDoc?.isSensitive ?: false
            )
            _route.value = ScreenRoute.Crop
        }
    }

    // --- Document & Page Management with Undo/Redo ---
    private fun pushUndoSnapshot(doc: ScanDocument) {
        undoStack.addLast(DocumentUndoSnapshot(doc.id, doc.title, doc.pages.sortedBy { it.orderIndex }.map { it.id }))
        if (undoStack.size > 20) undoStack.removeFirst()
        redoStack.clear()
        _canUndo.value = undoStack.isNotEmpty()
        _canRedo.value = false
    }

    fun undoDocumentChange() {
        val snap = undoStack.removeLastOrNull() ?: return
        viewModelScope.launch {
            val current = repository.getDocument(snap.documentId)
            if (current != null) {
                redoStack.addLast(DocumentUndoSnapshot(current.id, current.title, current.pages.sortedBy { it.orderIndex }.map { it.id }))
            }
            repository.renameDocument(snap.documentId, snap.title)
            val validIds = current?.pages?.map { it.id }?.toSet() ?: emptySet()
            val ordered = snap.orderedPageIds.filter { it in validIds }
            if (ordered.isNotEmpty()) repository.reorderPages(snap.documentId, ordered)
            _canUndo.value = undoStack.isNotEmpty()
            _canRedo.value = redoStack.isNotEmpty()
            _events.tryEmit(UiEvent.ShowMessage("Undid last change"))
        }
    }

    fun redoDocumentChange() {
        val snap = redoStack.removeLastOrNull() ?: return
        viewModelScope.launch {
            val current = repository.getDocument(snap.documentId)
            if (current != null) {
                undoStack.addLast(DocumentUndoSnapshot(current.id, current.title, current.pages.sortedBy { it.orderIndex }.map { it.id }))
            }
            repository.renameDocument(snap.documentId, snap.title)
            val validIds = current?.pages?.map { it.id }?.toSet() ?: emptySet()
            val ordered = snap.orderedPageIds.filter { it in validIds }
            if (ordered.isNotEmpty()) repository.reorderPages(snap.documentId, ordered)
            _canUndo.value = undoStack.isNotEmpty()
            _canRedo.value = redoStack.isNotEmpty()
            _events.tryEmit(UiEvent.ShowMessage("Redid change"))
        }
    }

    fun renameDocument(documentId: Long, newTitle: String) {
        viewModelScope.launch {
            repository.getDocument(documentId)?.let { pushUndoSnapshot(it) }
            repository.renameDocument(documentId, newTitle)
        }
    }

    fun toggleFavorite(doc: ScanDocument) {
        viewModelScope.launch {
            repository.setDocumentFavorite(doc.id, !doc.isFavorite)
        }
    }

    fun duplicateDocument(doc: ScanDocument) {
        viewModelScope.launch {
            setBusy(true, "Duplicating...")
            val newId = repository.duplicateDocument(doc)
            setBusy(false)
            _events.tryEmit(UiEvent.ShowMessage("Created copy of ${doc.title}"))
            if (_route.value is ScreenRoute.Document) openDocument(newId)
        }
    }

    fun duplicatePage(page: ScanPage) {
        viewModelScope.launch {
            repository.duplicatePage(page)
            _events.tryEmit(UiEvent.ShowMessage("Page duplicated"))
        }
    }

    fun quickRotatePage(page: ScanPage, deltaDegrees: Int = 90) {
        viewModelScope.launch {
            setBusy(true, "Rotating page...")
            val out = repository.newStagingPreviewFile()
            val ok = DocumentProcessor.rotateSavedImage(page.processedImagePath, deltaDegrees, out)
            if (ok) {
                repository.updatePageImageOnly(page, out.absolutePath, page.filter, page.clarity, page.rotationDegrees + deltaDegrees)
            } else {
                runCatching { out.delete() }
                _events.tryEmit(UiEvent.ShowMessage("Could not rotate page"))
            }
            setBusy(false)
        }
    }

    fun movePage(documentId: Long, fromIndex: Int, toIndex: Int) {
        viewModelScope.launch {
            val doc = repository.getDocument(documentId) ?: return@launch
            val pages = doc.pages.sortedBy { it.orderIndex }.toMutableList()
            if (fromIndex !in pages.indices || toIndex !in pages.indices || fromIndex == toIndex) return@launch
            pushUndoSnapshot(doc)
            val moved = pages.removeAt(fromIndex)
            pages.add(toIndex, moved)
            repository.reorderPages(documentId, pages.map { it.id })
        }
    }

    fun deletePage(page: ScanPage) {
        viewModelScope.launch {
            repository.deletePage(page)
            val updated = repository.getDocument(page.documentId)
            if (updated == null) {
                goBackFromSubScreen()
            }
            _events.tryEmit(UiEvent.ShowMessage("Page removed"))
        }
    }

    fun deleteDocument(documentId: Long) {
        viewModelScope.launch {
            repository.deleteDocument(documentId)
            if (_route.value is ScreenRoute.Document) goBackFromSubScreen()
            _events.tryEmit(UiEvent.ShowMessage("Document deleted"))
        }
    }

    // --- Folders ---
    fun createFolder(name: String) {
        if (name.isBlank()) return
        viewModelScope.launch {
            repository.createFolder(name)
            _events.tryEmit(UiEvent.ShowMessage("Folder created"))
        }
    }

    fun renameFolder(folderId: Long, name: String) {
        viewModelScope.launch { repository.renameFolder(folderId, name) }
    }

    fun deleteFolder(folderId: Long) {
        viewModelScope.launch {
            repository.deleteFolder(folderId)
            if (_selectedFolderId.value == folderId) _selectedFolderId.value = null
            _events.tryEmit(UiEvent.ShowMessage("Folder removed"))
        }
    }

    fun moveDocumentToFolder(documentId: Long, folderId: Long?) {
        viewModelScope.launch {
            repository.moveDocumentToFolder(documentId, folderId)
            _events.tryEmit(UiEvent.ShowMessage(if (folderId == null) "Moved out of folder" else "Moved to folder"))
        }
    }

    // --- Export (PDF / JPG / PNG / ZIP) ---
    fun openExportSheet(documentId: Long) {
        val doc = allDocuments.value.firstOrNull { it.id == documentId } ?: return
        val s = prefs.settings.value
        _pendingExportOptions.value = _pendingExportOptions.value.copy(
            fileName = sanitizeFileStem(doc.title),
            password = "",
            resolution = s.defaultScanQuality,
            quality = s.defaultPdfQuality,
            searchableOcr = s.searchableOcrPdf
        )
        _showExportSheetForDocId.value = documentId
    }

    fun dismissExportSheet() {
        _showExportSheetForDocId.value = null
    }

    fun updateExportOptions(options: ExportOptions) {
        _pendingExportOptions.value = options
    }

    fun requestSaveExportToDevice(docId: Long, options: ExportOptions) {
        _pendingExportOptions.value = options
        val ext = options.format.extension
        val name = "${sanitizeFileStem(options.fileName)}.$ext"
        _showExportSheetForDocId.value = null
        _events.tryEmit(UiEvent.RequestSaveFile(name, options.format.mimeType, docId))
    }

    fun writeExportToUri(docId: Long, targetUri: Uri) {
        val options = _pendingExportOptions.value
        viewModelScope.launch {
            val doc = repository.getDocument(docId) ?: return@launch
            setBusy(true, "Exporting ${options.format.label}...")
            val ok = PdfExporter.exportToUri(getApplication(), doc.pages, targetUri, options)
            setBusy(false)
            _events.tryEmit(UiEvent.ShowMessage(if (ok) "Saved ${options.format.label} successfully" else "Export failed"))
        }
    }

    fun shareExport(docId: Long, options: ExportOptions) {
        viewModelScope.launch {
            val doc = repository.getDocument(docId) ?: return@launch
            _showExportSheetForDocId.value = null
            setBusy(true, "Preparing ${options.format.label}...")
            val fileName = "${sanitizeFileStem(options.fileName)}.${options.format.extension}"
            val outFile = repository.newExportFile(fileName)
            val saved = PdfExporter.exportToFile(doc.pages, outFile, options)
            setBusy(false)
            if (saved != null) {
                _events.tryEmit(UiEvent.ShareFile(saved, options.format.mimeType, doc.title))
            } else {
                _events.tryEmit(UiEvent.ShowMessage("Could not prepare export"))
            }
        }
    }

    // --- OCR Text Recognition (Offline ML Kit) ---
    fun runOcrOnDocument(docId: Long, openResultCard: Boolean = false) {
        viewModelScope.launch {
            val doc = repository.getDocument(docId) ?: return@launch
            _ocrRunning.value = true
            setBusy(true, "Recognizing text offline...")
            val perPage = mutableMapOf<Long, String>()
            val combined = StringBuilder()
            var failedPages = 0
            val sortedPages = doc.pages.sortedBy { it.orderIndex }
            for (page in sortedPages) {
                val res = OcrEngine.recognizeTextFromFile(page.processedImagePath)
                if (res.isFailure) {
                    failedPages++
                    continue
                }
                val text = res.getOrDefault("")
                perPage[page.id] = text
                if (text.isNotBlank()) {
                    if (combined.isNotEmpty()) combined.append("\n\n--- Page ${page.orderIndex + 1} ---\n")
                    combined.append(text)
                }
            }
            if (perPage.isNotEmpty()) {
                repository.saveOcrResults(docId, perPage)
            }
            _ocrRunning.value = false
            setBusy(false)
            val allFailed = sortedPages.isNotEmpty() && failedPages == sortedPages.size
            val finalText = when {
                allFailed -> "Text recognition failed on these pages. Make sure the scan is sharp and well-lit."
                combined.isBlank() -> "No readable text detected on these pages."
                else -> combined.toString()
            }
            if (openResultCard) {
                _toolsResult.value = ToolsResult("OCR Result — ${doc.title}", finalText)
            }
            val msg = when {
                allFailed -> "Text recognition failed"
                failedPages > 0 -> "OCR finished ($failedPages page(s) could not be read)"
                else -> "Text recognition complete"
            }
            _events.tryEmit(UiEvent.ShowMessage(msg))
        }
    }

    fun copyTextToClipboard(text: String, label: String = "Docify OCR") {
        val cb = getApplication<Application>().getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        cb.setPrimaryClip(ClipData.newPlainText(label, text))
        _events.tryEmit(UiEvent.ShowMessage("Copied text to clipboard"))
    }

    fun clearToolsResult() { _toolsResult.value = null }

    // --- PDF & Document Tools ---
    fun mergeDocuments(docIds: List<Long>, newTitle: String) {
        if (docIds.size < 2) {
            _events.tryEmit(UiEvent.ShowMessage("Select at least 2 documents to merge"))
            return
        }
        viewModelScope.launch {
            setBusy(true, "Merging ${docIds.size} documents...")
            val images = mutableListOf<Pair<File, String>>()
            docIds.forEach { id ->
                repository.getDocument(id)?.pages?.sortedBy { it.orderIndex }?.forEach { p ->
                    val f = File(p.processedImagePath)
                    if (f.exists()) images.add(f to p.sideLabel)
                }
            }
            if (images.isEmpty()) {
                setBusy(false)
                _events.tryEmit(UiEvent.ShowMessage("No pages available to merge"))
                return@launch
            }
            val newDocId = repository.createDocumentFromImages(
                title = newTitle.ifBlank { "Merged PDF" },
                imageFiles = images,
                docType = DocType.DOCUMENT,
                filter = ScanFilter.ORIGINAL
            )
            setBusy(false)
            openDocument(newDocId)
            _events.tryEmit(UiEvent.ShowMessage("Merged into ${images.size} pages"))
        }
    }

    fun splitDocument(docId: Long, splitAfterPage: Int) {
        viewModelScope.launch {
            val doc = repository.getDocument(docId) ?: return@launch
            val pages = doc.pages.sortedBy { it.orderIndex }
            if (splitAfterPage !in 1 until pages.size) {
                _events.tryEmit(UiEvent.ShowMessage("Choose a split page between 1 and ${pages.size - 1}"))
                return@launch
            }
            setBusy(true, "Splitting document...")
            val part1 = pages.subList(0, splitAfterPage).map { File(it.processedImagePath) to it.sideLabel }
            val part2 = pages.subList(splitAfterPage, pages.size).map { File(it.processedImagePath) to it.sideLabel }
            repository.createDocumentFromImages("${doc.title} (Part 1)", part1, doc.docType, doc.isSensitive)
            repository.createDocumentFromImages("${doc.title} (Part 2)", part2, doc.docType, doc.isSensitive)
            setBusy(false)
            _events.tryEmit(UiEvent.ShowMessage("Split into two new documents in Library"))
        }
    }

    fun extractPages(docId: Long, pageNumbers1Based: List<Int>, newTitle: String) {
        viewModelScope.launch {
            val doc = repository.getDocument(docId) ?: return@launch
            val sorted = doc.pages.sortedBy { it.orderIndex }
            val selected = pageNumbers1Based.distinct().sorted().mapNotNull { num -> sorted.getOrNull(num - 1) }
            if (selected.isEmpty()) {
                _events.tryEmit(UiEvent.ShowMessage("No valid page numbers selected"))
                return@launch
            }
            setBusy(true, "Extracting ${selected.size} page(s)...")
            val id = repository.createDocumentFromImages(
                title = newTitle.ifBlank { "${doc.title} (Extract)" },
                imageFiles = selected.map { File(it.processedImagePath) to it.sideLabel },
                docType = doc.docType,
                isSensitive = doc.isSensitive
            )
            setBusy(false)
            openDocument(id)
        }
    }

    fun compressAndSharePdf(docId: Long, quality: Int) {
        val doc = allDocuments.value.firstOrNull { it.id == docId } ?: return
        val opts = ExportOptions(
            format = ExportFormat.PDF,
            resolution = if (quality <= 55) com.example.model.ExportResolution.STANDARD else com.example.model.ExportResolution.HIGH,
            quality = quality,
            fileName = "${sanitizeFileStem(doc.title)}_compressed"
        )
        shareExport(docId, opts)
    }

    fun exportPasswordPdf(docId: Long, password: String) {
        val doc = allDocuments.value.firstOrNull { it.id == docId } ?: return
        if (password.isBlank()) {
            _events.tryEmit(UiEvent.ShowMessage("Enter a password first"))
            return
        }
        val opts = ExportOptions(
            format = ExportFormat.PDF,
            fileName = "${sanitizeFileStem(doc.title)}_protected",
            password = password
        )
        shareExport(docId, opts)
    }

    fun exportPdfPagesToImagesZip(docId: Long) {
        val doc = allDocuments.value.firstOrNull { it.id == docId } ?: return
        shareExport(docId, ExportOptions(format = ExportFormat.ZIP, fileName = "${sanitizeFileStem(doc.title)}_pages"))
    }

    // --- Cloud Backup (Optional Google Sign-In + Firestore) ---
    fun refreshCloudBackupInfo() {
        viewModelScope.launch {
            _isCloudLoading.value = true
            val listRes = cloudRepo.listCloudDocuments()
            listRes.onSuccess { _cloudDocuments.value = it }
            cloudRepo.fetchBackupStats()?.let {
                _backupStats.value = it
                prefs.setLastBackupAt(it.lastBackupAtMillis)
            }
            _isCloudLoading.value = false
        }
    }

    fun backupSelectedDocuments(docIds: Set<Long>) {
        if (_backupProgress.value.isActive) return
        if (AuthManager.state.value.user == null) {
            _events.tryEmit(UiEvent.ShowMessage("Sign in with Google to use cloud backup"))
            return
        }
        val targets = allDocuments.value.filter { it.id in docIds }
        if (targets.isEmpty()) {
            _events.tryEmit(UiEvent.ShowMessage("Select at least one document to back up"))
            return
        }
        viewModelScope.launch {
            val res = cloudRepo.backupDocuments(
                documents = targets,
                folders = folders.value,
                localRepo = repository,
                autoBackupEnabled = prefs.settings.value.autoBackupEnabled,
                onProgress = { _backupProgress.value = it }
            )
            res.onSuccess { stats ->
                _backupStats.value = stats
                prefs.setLastBackupAt(stats.lastBackupAtMillis)
                refreshCloudBackupInfo()
                _events.tryEmit(UiEvent.ShowMessage("Backup finished (${stats.totalDocuments} in cloud)"))
            }.onFailure { err ->
                _events.tryEmit(UiEvent.ShowMessage("Backup failed: ${err.localizedMessage}"))
            }
        }
    }

    fun retryFailedBackups() {
        val failed = _backupProgress.value.failedTitles.toSet()
        val ids = allDocuments.value.filter { it.title in failed }.map { it.id }.toSet()
        if (ids.isNotEmpty()) backupSelectedDocuments(ids)
    }

    private fun maybeAutoBackupSingleDoc(docId: Long) {
        val s = prefs.settings.value
        if (!s.autoBackupEnabled || !s.backupConsentGiven || AuthManager.state.value.user == null) return
        viewModelScope.launch {
            val doc = repository.getDocument(docId) ?: return@launch
            // Never auto-backup sensitive ID cards
            if (doc.isSensitive || doc.docType == DocType.ID_CARD) return@launch
            cloudRepo.backupDocuments(listOf(doc), folders.value, repository, true) { _backupProgress.value = it }
                .onSuccess {
                    _backupStats.value = it
                    prefs.setLastBackupAt(it.lastBackupAtMillis)
                }
        }
    }

    fun restoreCloudDocuments(cloudDocIds: List<String>) {
        if (cloudDocIds.isEmpty()) return
        viewModelScope.launch {
            cloudRepo.restoreDocuments(
                cloudDocIds = cloudDocIds,
                localRepo = repository,
                existingLocalFolders = folders.value,
                onProgress = { _backupProgress.value = it }
            ).onSuccess { count ->
                _events.tryEmit(UiEvent.ShowMessage("Restored $count document(s) to Library"))
            }.onFailure { err ->
                _events.tryEmit(UiEvent.ShowMessage("Restore failed: ${err.localizedMessage}"))
            }
        }
    }

    fun clearAllCloudBackups() {
        viewModelScope.launch {
            _isCloudLoading.value = true
            cloudRepo.deleteAllCloudBackups(repository).onSuccess {
                _cloudDocuments.value = emptyList()
                _backupStats.value = BackupSummaryStats()
                prefs.setLastBackupAt(null)
                _events.tryEmit(UiEvent.ShowMessage("Cloud backups cleared"))
            }.onFailure { err ->
                _events.tryEmit(UiEvent.ShowMessage("Could not clear cloud backup: ${err.localizedMessage}"))
            }
            _isCloudLoading.value = false
        }
    }

    fun signOutCloud(context: Context) {
        viewModelScope.launch {
            AuthManager.signOut(context)
            _cloudDocuments.value = emptyList()
            _backupProgress.value = BackupProgress()
            _events.tryEmit(UiEvent.ShowMessage("Signed out — local scans stay on this device"))
        }
    }

    fun clearAllLocalData() {
        viewModelScope.launch {
            setBusy(true, "Clearing local scans...")
            repository.clearAllLocalData()
            undoStack.clear()
            redoStack.clear()
            _canUndo.value = false
            _canRedo.value = false
            _selectedFolderId.value = null
            _pendingEdit.value = null
            _idCardSession.value = IdCardSession()
            _showExportSheetForDocId.value = null
            refreshStorageBreakdown()
            setBusy(false)
            _events.tryEmit(UiEvent.ShowMessage("All local documents cleared"))
        }
    }

    // --- Storage Cleanup ---
    fun clearTemporaryCache() {
        viewModelScope.launch {
            setBusy(true, "Cleaning temporary cache...")
            val freed = repository.clearTemporaryCache()
            refreshStorageBreakdown()
            setBusy(false)
            _events.tryEmit(
                UiEvent.ShowMessage(
                    if (freed > 0L) "Freed ${formatByteSize(freed)} of cache" else "Cache is already clean"
                )
            )
        }
    }

    // --- Categories, Bookmarks & Bulk Operations ---
    fun setDocumentCategory(docId: Long, category: DocumentCategory) {
        viewModelScope.launch {
            repository.setDocumentCategory(docId, category)
            _events.tryEmit(UiEvent.ShowMessage("Category set to ${category.label}"))
        }
    }

    fun togglePageBookmark(page: ScanPage) {
        viewModelScope.launch {
            val next = !page.isBookmarked
            repository.setPageBookmarked(page.id, next)
            _events.tryEmit(UiEvent.ShowMessage(if (next) "Page bookmarked" else "Bookmark removed"))
        }
    }

    fun bulkDeleteDocuments(docIds: List<Long>) {
        if (docIds.isEmpty()) return
        viewModelScope.launch {
            setBusy(true, "Deleting ${docIds.size} document(s)...")
            docIds.forEach { repository.deleteDocument(it) }
            refreshStorageBreakdown()
            setBusy(false)
            _events.tryEmit(UiEvent.ShowMessage("Deleted ${docIds.size} document(s)"))
        }
    }

    // --- OCR Editor Helpers ---
    fun savePerPageOcr(docId: Long, perPage: Map<Long, String>) {
        viewModelScope.launch {
            repository.saveOcrResults(docId, perPage)
            _events.tryEmit(UiEvent.ShowMessage("OCR text saved"))
        }
    }

    fun sharePlainText(title: String, text: String) {
        if (text.isBlank()) {
            _events.tryEmit(UiEvent.ShowMessage("Nothing to share yet"))
            return
        }
        _events.tryEmit(UiEvent.ShareText(title, text))
    }

    fun exportOcrTxt(title: String, text: String) {
        if (text.isBlank()) {
            _events.tryEmit(UiEvent.ShowMessage("No text to export"))
            return
        }
        viewModelScope.launch {
            val fileName = "${sanitizeFileStem(title)}_ocr.txt"
            val file = repository.newExportFile(fileName)
            val ok = withContext(Dispatchers.IO) {
                runCatching { file.writeText(text, Charsets.UTF_8); true }.getOrDefault(false)
            }
            if (ok) {
                refreshStorageBreakdown()
                _events.tryEmit(UiEvent.RequestSaveRawFile(file, fileName, "text/plain"))
            } else {
                _events.tryEmit(UiEvent.ShowMessage("Could not create text file"))
            }
        }
    }

    // --- Signature Stamping ---
    fun applySignatureToPage(
        page: ScanPage,
        sigFile: File,
        cx: Float,
        cy: Float,
        widthRatio: Float,
        rotationDeg: Float,
        opacity: Float
    ) {
        viewModelScope.launch {
            setBusy(true, "Applying signature...")
            val outFile = repository.newStagingPreviewFile()
            val ok = SignatureStore.compositeSignatureOnPage(
                pageImagePath = page.processedImagePath,
                signatureFile = sigFile,
                centerXNorm = cx,
                centerYNorm = cy,
                widthRatio = widthRatio,
                rotationDegrees = rotationDeg,
                opacity = opacity,
                outputFile = outFile
            )
            if (ok) {
                repository.updatePageImageOnly(page, outFile.absolutePath, page.filter, page.clarity, page.rotationDegrees)
                refreshStorageBreakdown()
                setBusy(false)
                _route.value = ScreenRoute.Document(page.documentId)
                _events.tryEmit(UiEvent.ShowMessage("Signature applied to page"))
            } else {
                runCatching { outFile.delete() }
                setBusy(false)
                _events.tryEmit(UiEvent.ShowMessage("Could not apply signature"))
            }
        }
    }

    // --- Markup Flattening ---
    fun saveMarkupToPage(page: ScanPage, items: List<MarkupItem>) {
        if (items.isEmpty()) {
            _route.value = ScreenRoute.Document(page.documentId)
            return
        }
        viewModelScope.launch {
            setBusy(true, "Saving annotations...")
            val outFile = repository.newStagingPreviewFile()
            val ok = MarkupRenderer.flattenMarkupToFile(page.processedImagePath, items, outFile)
            if (ok) {
                repository.updatePageImageOnly(page, outFile.absolutePath, page.filter, page.clarity, page.rotationDegrees)
                refreshStorageBreakdown()
                setBusy(false)
                _route.value = ScreenRoute.Document(page.documentId)
                _events.tryEmit(UiEvent.ShowMessage("Markup saved to page"))
            } else {
                runCatching { outFile.delete() }
                setBusy(false)
                _events.tryEmit(UiEvent.ShowMessage("Could not save markup"))
            }
        }
    }

    // --- Watermark Studio ---
    fun saveWatermarkedCopy(req: DocumentWatermarkRequest) {
        viewModelScope.launch {
            val doc = repository.getDocument(req.documentId) ?: return@launch
            val sorted = doc.pages.sortedBy { it.orderIndex }
            if (sorted.isEmpty()) return@launch
            setBusy(true, "Applying watermark...")
            val targets = if (req.config.allPages) sorted else listOfNotNull(sorted.getOrNull(req.selectedPageIndex) ?: sorted.firstOrNull())
            val outPairs = mutableListOf<Pair<File, String>>()
            for (p in targets) {
                val out = repository.newStagingPreviewFile()
                val ok = WatermarkRenderer.applyWatermarkToFile(p.processedImagePath, req.config, out)
                if (ok) outPairs.add(out to p.sideLabel) else runCatching { out.delete() }
            }
            if (outPairs.isEmpty()) {
                setBusy(false)
                _events.tryEmit(UiEvent.ShowMessage("Could not apply watermark"))
                return@launch
            }
            val newDocId = repository.createDocumentFromImages(
                title = "${doc.title} (Watermarked)",
                imageFiles = outPairs,
                docType = doc.docType,
                isSensitive = doc.isSensitive,
                filter = ScanFilter.ORIGINAL
            )
            outPairs.forEach { runCatching { it.first.delete() } }
            refreshStorageBreakdown()
            setBusy(false)
            openDocument(newDocId)
            _events.tryEmit(UiEvent.ShowMessage("Saved watermarked copy (${outPairs.size} page(s))"))
        }
    }

    fun exportWatermarkedPdf(req: DocumentWatermarkRequest) {
        viewModelScope.launch {
            val doc = repository.getDocument(req.documentId) ?: return@launch
            val sorted = doc.pages.sortedBy { it.orderIndex }
            if (sorted.isEmpty()) return@launch
            setBusy(true, "Building watermarked PDF...")
            val tempFiles = mutableListOf<File>()
            val tempPages = mutableListOf<ScanPage>()
            val s = prefs.settings.value
            for ((idx, p) in sorted.withIndex()) {
                val shouldApply = req.config.allPages || idx == req.selectedPageIndex
                if (shouldApply) {
                    val out = repository.newStagingPreviewFile()
                    val ok = WatermarkRenderer.applyWatermarkToFile(p.processedImagePath, req.config, out)
                    if (ok) {
                        tempFiles.add(out)
                        tempPages.add(p.copy(processedImagePath = out.absolutePath))
                    } else {
                        runCatching { out.delete() }
                        tempPages.add(p)
                    }
                } else {
                    tempPages.add(p)
                }
            }
            val pdfName = "${sanitizeFileStem(doc.title)}_watermarked.pdf"
            val pdfFile = repository.newExportFile(pdfName)
            val saved = PdfExporter.exportToFile(
                tempPages,
                pdfFile,
                ExportOptions(
                    format = ExportFormat.PDF,
                    resolution = s.defaultScanQuality,
                    quality = s.defaultPdfQuality,
                    searchableOcr = false,
                    fileName = pdfName.removeSuffix(".pdf")
                )
            )
            tempFiles.forEach { runCatching { it.delete() } }
            refreshStorageBreakdown()
            setBusy(false)
            if (saved != null) {
                _events.tryEmit(UiEvent.ShareFile(saved, "application/pdf", "${doc.title} (Watermarked)"))
            } else {
                _events.tryEmit(UiEvent.ShowMessage("Could not export watermarked PDF"))
            }
        }
    }

    // --- Printing ---
    fun printDocumentPdf(context: Context, docId: Long) {
        viewModelScope.launch {
            val doc = repository.getDocument(docId) ?: return@launch
            val s = prefs.settings.value
            setBusy(true, "Preparing document for printing...")
            val fileName = "${sanitizeFileStem(doc.title)}_print.pdf"
            val outFile = repository.newExportFile(fileName)
            val saved = PdfExporter.exportToFile(
                doc.pages,
                outFile,
                ExportOptions(
                    format = ExportFormat.PDF,
                    resolution = s.defaultScanQuality,
                    quality = s.defaultPdfQuality,
                    searchableOcr = s.searchableOcrPdf,
                    fileName = sanitizeFileStem(doc.title)
                )
            )
            setBusy(false)
            if (saved != null) {
                val started = PdfPrintHelper.printPdfFile(context, saved, doc.title)
                if (!started) {
                    _events.tryEmit(UiEvent.ShowMessage("Print service is unavailable on this device"))
                }
            } else {
                _events.tryEmit(UiEvent.ShowMessage("Could not prepare PDF for printing"))
            }
        }
    }

    // --- Multi-Mode PDF Splitting ---
    fun splitDocumentByRanges(docId: Long, rangesExpr: String) {
        viewModelScope.launch {
            val doc = repository.getDocument(docId) ?: return@launch
            val pages = doc.pages.sortedBy { it.orderIndex }
            val ranges = parsePageRanges(rangesExpr, pages.size)
            if (ranges.isEmpty()) {
                _events.tryEmit(UiEvent.ShowMessage("Enter valid ranges like 1-2, 3-5"))
                return@launch
            }
            setBusy(true, "Splitting into ${ranges.size} document(s)...")
            ranges.forEachIndexed { idx, indices ->
                val files = indices.map { pages[it] }.map { File(it.processedImagePath) to it.sideLabel }
                repository.createDocumentFromImages("${doc.title} (Range ${idx + 1})", files, doc.docType, doc.isSensitive)
            }
            refreshStorageBreakdown()
            setBusy(false)
            _events.tryEmit(UiEvent.ShowMessage("Created ${ranges.size} split document(s) in Files"))
        }
    }

    fun splitDocumentIndividual(docId: Long) {
        viewModelScope.launch {
            val doc = repository.getDocument(docId) ?: return@launch
            val pages = doc.pages.sortedBy { it.orderIndex }
            if (pages.size < 2) {
                _events.tryEmit(UiEvent.ShowMessage("Need at least 2 pages to split"))
                return@launch
            }
            setBusy(true, "Extracting ${pages.size} individual pages...")
            pages.forEachIndexed { idx, p ->
                repository.createDocumentFromImages(
                    "${doc.title} (Page ${idx + 1})",
                    listOf(File(p.processedImagePath) to p.sideLabel),
                    doc.docType,
                    doc.isSensitive
                )
            }
            refreshStorageBreakdown()
            setBusy(false)
            _events.tryEmit(UiEvent.ShowMessage("Created ${pages.size} single-page documents in Files"))
        }
    }

    fun splitDocumentByInterval(docId: Long, step: Int) {
        val safeStep = step.coerceAtLeast(1)
        viewModelScope.launch {
            val doc = repository.getDocument(docId) ?: return@launch
            val pages = doc.pages.sortedBy { it.orderIndex }
            if (pages.size <= safeStep) {
                _events.tryEmit(UiEvent.ShowMessage("Choose an interval smaller than ${pages.size} pages"))
                return@launch
            }
            val chunks = pages.chunked(safeStep)
            setBusy(true, "Splitting into ${chunks.size} part(s)...")
            chunks.forEachIndexed { idx, chunk ->
                repository.createDocumentFromImages(
                    "${doc.title} (Part ${idx + 1})",
                    chunk.map { File(it.processedImagePath) to it.sideLabel },
                    doc.docType,
                    doc.isSensitive
                )
            }
            refreshStorageBreakdown()
            setBusy(false)
            _events.tryEmit(UiEvent.ShowMessage("Split into ${chunks.size} documents in Files"))
        }
    }

    private fun parsePageRanges(expr: String, maxPages: Int): List<List<Int>> {
        if (maxPages <= 0) return emptyList()
        return expr.split(",")
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .mapNotNull { token ->
                if (token.contains("-")) {
                    val parts = token.split("-").map { it.trim().toIntOrNull() }
                    val start = parts.getOrNull(0)
                    val end = parts.getOrNull(1)
                    if (start != null && end != null && start in 1..maxPages && end in 1..maxPages) {
                        val range = if (start <= end) start..end else end..start
                        range.map { it - 1 }
                    } else null
                } else {
                    val single = token.toIntOrNull()
                    if (single != null && single in 1..maxPages) listOf(single - 1) else null
                }
            }
    }

    private fun setBusy(busy: Boolean, label: String = "") {
        _isProcessing.value = busy
        _processingLabel.value = label
    }

    private fun queryDisplayName(context: Context, uri: Uri): String? = runCatching {
        context.contentResolver.query(uri, arrayOf(android.provider.OpenableColumns.DISPLAY_NAME), null, null, null)
            ?.use { cursor ->
                if (cursor.moveToFirst()) cursor.getString(0) else null
            }
    }.getOrNull()
}
