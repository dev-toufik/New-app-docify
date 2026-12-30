package com.example.data

import android.content.Context
import com.example.model.CropQuad
import com.example.model.DocType
import com.example.model.DocumentCategory
import com.example.model.DraftState
import com.example.model.NormPoint
import com.example.model.ScanDocument
import com.example.model.ScanFilter
import com.example.model.ScanFolder
import com.example.model.ScanPage
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class ScanRepository(
    context: Context,
    private val dao: ScanDao
) {
    private val appContext = context.applicationContext

    val scansRootDir: File = File(appContext.filesDir, "scans").apply { mkdirs() }
    val stagingDir: File = File(appContext.cacheDir, "staging").apply { mkdirs() }
    val exportsDir: File = File(appContext.cacheDir, "exports").apply { mkdirs() }

    val documentsFlow: Flow<List<ScanDocument>> = dao.observeAllDocumentsWithPages()
        .map { list -> list.map { it.toDomain() } }

    val foldersFlow: Flow<List<ScanFolder>> = combine(
        dao.observeAllFolders(),
        dao.observeAllDocumentsWithPages()
    ) { folders, docs ->
        val counts = docs.groupingBy { it.document.folderId }.eachCount()
        folders.map { f ->
            ScanFolder(
                id = f.id,
                name = f.name,
                createdAt = f.createdAt,
                updatedAt = f.updatedAt,
                documentCount = counts[f.id] ?: 0
            )
        }
    }

    val draftFlow: Flow<DraftState?> = dao.observeDraft().map { entity ->
        if (entity == null || !File(entity.rawImagePath).exists()) null
        else DraftState(
            rawImagePath = entity.rawImagePath,
            documentId = entity.documentId,
            docType = DocType.fromStored(entity.docType),
            sideLabel = entity.sideLabel,
            quad = CropQuad(
                NormPoint(entity.tlX, entity.tlY),
                NormPoint(entity.trX, entity.trY),
                NormPoint(entity.brX, entity.brY),
                NormPoint(entity.blX, entity.blY)
            ),
            filter = ScanFilter.fromStored(entity.filterName),
            updatedAt = entity.updatedAt
        )
    }

    suspend fun getDocument(documentId: Long): ScanDocument? = withContext(Dispatchers.IO) {
        dao.getDocumentWithPages(documentId)?.toDomain()
    }

    suspend fun getPage(pageId: Long): ScanPage? = withContext(Dispatchers.IO) {
        dao.getPageById(pageId)?.toDomain()
    }

    suspend fun getFolderName(folderId: Long?): String? = withContext(Dispatchers.IO) {
        folderId?.let { dao.getFolderById(it)?.name }
    }

    fun newStagingRawFile(): File =
        File(stagingDir, "raw_${System.currentTimeMillis()}_${(1000..9999).random()}.jpg")

    fun newStagingPreviewFile(): File =
        File(stagingDir, "prev_${System.currentTimeMillis()}_${(1000..9999).random()}.jpg")

    fun newExportFile(fileName: String): File {
        exportsDir.mkdirs()
        return File(exportsDir, fileName)
    }

    private fun documentDir(documentId: Long): File =
        File(scansRootDir, "doc_$documentId").apply { mkdirs() }

    suspend fun saveDraft(
        rawImagePath: String,
        documentId: Long?,
        docType: DocType,
        sideLabel: String,
        quad: CropQuad,
        filter: ScanFilter
    ) = withContext(Dispatchers.IO) {
        dao.saveDraft(
            DraftEntity(
                id = 1,
                rawImagePath = rawImagePath,
                documentId = documentId,
                docType = docType.name,
                sideLabel = sideLabel,
                tlX = quad.topLeft.x, tlY = quad.topLeft.y,
                trX = quad.topRight.x, trY = quad.topRight.y,
                brX = quad.bottomRight.x, brY = quad.bottomRight.y,
                blX = quad.bottomLeft.x, blY = quad.bottomLeft.y,
                filterName = filter.name,
                updatedAt = System.currentTimeMillis()
            )
        )
    }

    suspend fun clearDraft() = withContext(Dispatchers.IO) {
        dao.clearDraft()
    }

    suspend fun createFolder(name: String): Long = withContext(Dispatchers.IO) {
        val cleaned = name.trim().take(80)
        require(cleaned.isNotEmpty()) { "Folder name required" }
        val now = System.currentTimeMillis()
        dao.insertFolder(FolderEntity(name = cleaned, createdAt = now, updatedAt = now))
    }

    suspend fun renameFolder(folderId: Long, name: String) = withContext(Dispatchers.IO) {
        val cleaned = name.trim().take(80).ifEmpty { return@withContext }
        dao.renameFolder(folderId, cleaned, System.currentTimeMillis())
    }

    suspend fun deleteFolder(folderId: Long) = withContext(Dispatchers.IO) {
        dao.clearFolderFromDocuments(folderId)
        dao.deleteFolderById(folderId)
    }

    suspend fun moveDocumentToFolder(documentId: Long, folderId: Long?) = withContext(Dispatchers.IO) {
        dao.moveDocumentToFolder(documentId, folderId, System.currentTimeMillis())
    }

    suspend fun setDocumentFavorite(documentId: Long, favorite: Boolean) = withContext(Dispatchers.IO) {
        dao.setDocumentFavorite(documentId, favorite, System.currentTimeMillis())
    }

    suspend fun setDocumentCategory(documentId: Long, category: DocumentCategory) = withContext(Dispatchers.IO) {
        dao.updateDocumentCategory(documentId, category.name, System.currentTimeMillis())
    }

    suspend fun setPageBookmarked(pageId: Long, bookmarked: Boolean) = withContext(Dispatchers.IO) {
        dao.updatePageBookmarked(pageId, bookmarked)
    }

    suspend fun saveNewOrUpdatedPage(
        documentId: Long?,
        existingPageId: Long?,
        rawSourcePath: String,
        processedSourcePath: String,
        quad: CropQuad,
        filter: ScanFilter,
        clarity: Float,
        brightness: Float = 0f,
        contrast: Float = 1f,
        sharpness: Float = 0.2f,
        rotationDegrees: Int = 0,
        sideLabel: String = "NONE",
        docType: DocType = DocType.DOCUMENT,
        isSensitive: Boolean = false,
        titleOverride: String? = null
    ): Long = withContext(Dispatchers.IO) {
        val now = System.currentTimeMillis()
        val resolvedDocId = documentId ?: dao.insertDocument(
            DocumentEntity(
                title = titleOverride?.trim()?.ifEmpty { null } ?: defaultDocumentTitle(docType, now),
                docType = docType.name,
                isSensitive = isSensitive,
                createdAt = now,
                updatedAt = now
            )
        )

        val dir = documentDir(resolvedDocId)
        val stamp = "${now}_${(100..999).random()}"

        if (existingPageId != null) {
            val existing = dao.getPageById(existingPageId)
            val newProcessed = File(dir, "page_${stamp}_proc.jpg")
            copyOrKeep(File(processedSourcePath), newProcessed)
            val targetRaw = if (existing != null && File(existing.rawImagePath).exists() &&
                existing.rawImagePath == rawSourcePath
            ) {
                File(rawSourcePath)
            } else {
                File(dir, "page_${stamp}_raw.jpg").also { copyOrKeep(File(rawSourcePath), it) }
            }
            if (existing != null && existing.processedImagePath != newProcessed.absolutePath) {
                deleteQuietly(existing.processedImagePath)
            }
            dao.updatePage(
                PageEntity(
                    id = existingPageId,
                    documentId = resolvedDocId,
                    orderIndex = existing?.orderIndex ?: (dao.getMaxOrderIndex(resolvedDocId) + 1),
                    rawImagePath = targetRaw.absolutePath,
                    processedImagePath = newProcessed.absolutePath,
                    tlX = quad.topLeft.x, tlY = quad.topLeft.y,
                    trX = quad.topRight.x, trY = quad.topRight.y,
                    brX = quad.bottomRight.x, brY = quad.bottomRight.y,
                    blX = quad.bottomLeft.x, blY = quad.bottomLeft.y,
                    filterName = filter.name,
                    clarity = clarity,
                    brightness = brightness,
                    contrast = contrast,
                    sharpness = sharpness,
                    rotationDegrees = ((rotationDegrees % 360) + 360) % 360,
                    sideLabel = existing?.sideLabel ?: sideLabel,
                    ocrText = existing?.ocrText ?: "",
                    isBookmarked = existing?.isBookmarked ?: false,
                    createdAt = existing?.createdAt ?: now
                )
            )
        } else {
            val nextOrder = dao.getMaxOrderIndex(resolvedDocId) + 1
            val rawDest = File(dir, "page_${stamp}_raw.jpg")
            val procDest = File(dir, "page_${stamp}_proc.jpg")
            copyOrKeep(File(rawSourcePath), rawDest)
            copyOrKeep(File(processedSourcePath), procDest)
            dao.insertPage(
                PageEntity(
                    documentId = resolvedDocId,
                    orderIndex = nextOrder,
                    rawImagePath = rawDest.absolutePath,
                    processedImagePath = procDest.absolutePath,
                    tlX = quad.topLeft.x, tlY = quad.topLeft.y,
                    trX = quad.topRight.x, trY = quad.topRight.y,
                    brX = quad.bottomRight.x, brY = quad.bottomRight.y,
                    blX = quad.bottomLeft.x, blY = quad.bottomLeft.y,
                    filterName = filter.name,
                    clarity = clarity,
                    brightness = brightness,
                    contrast = contrast,
                    sharpness = sharpness,
                    rotationDegrees = ((rotationDegrees % 360) + 360) % 360,
                    sideLabel = sideLabel,
                    createdAt = now
                )
            )
        }

        dao.touchDocument(resolvedDocId, now)
        if (processedSourcePath.startsWith(stagingDir.absolutePath)) deleteQuietly(processedSourcePath)
        if (rawSourcePath.startsWith(stagingDir.absolutePath)) deleteQuietly(rawSourcePath)
        dao.clearDraft()
        resolvedDocId
    }

    suspend fun createDocumentFromImages(
        title: String,
        imageFiles: List<Pair<File, String>>, // (file, sideLabel)
        docType: DocType = DocType.DOCUMENT,
        isSensitive: Boolean = false,
        filter: ScanFilter = ScanFilter.ORIGINAL,
        folderId: Long? = null
    ): Long = withContext(Dispatchers.IO) {
        val now = System.currentTimeMillis()
        val docId = dao.insertDocument(
            DocumentEntity(
                title = title.trim().take(120).ifEmpty { defaultDocumentTitle(docType, now) },
                folderId = folderId,
                docType = docType.name,
                isSensitive = isSensitive,
                createdAt = now,
                updatedAt = now
            )
        )
        val dir = documentDir(docId)
        imageFiles.forEachIndexed { idx, (file, side) ->
            val stamp = "${now}_${idx}_${(100..999).random()}"
            val rawDest = File(dir, "page_${stamp}_raw.jpg")
            val procDest = File(dir, "page_${stamp}_proc.jpg")
            copyOrKeep(file, rawDest)
            copyOrKeep(file, procDest)
            dao.insertPage(
                PageEntity(
                    documentId = docId,
                    orderIndex = idx,
                    rawImagePath = rawDest.absolutePath,
                    processedImagePath = procDest.absolutePath,
                    tlX = 0f, tlY = 0f, trX = 1f, trY = 0f,
                    brX = 1f, brY = 1f, blX = 0f, blY = 1f,
                    filterName = filter.name,
                    clarity = 0.55f,
                    sideLabel = side,
                    createdAt = now
                )
            )
        }
        docId
    }

    /**
     * Creates a document from explicit (rawFile, processedFile, sideLabel) tuples
     * so original un-filtered photos remain available for re-editing.
     */
    suspend fun createDocumentFromPagePairs(
        title: String,
        pages: List<Triple<File, File, String>>,
        docType: DocType = DocType.DOCUMENT,
        isSensitive: Boolean = false,
        filter: ScanFilter = ScanFilter.ORIGINAL,
        folderId: Long? = null
    ): Long = withContext(Dispatchers.IO) {
        val now = System.currentTimeMillis()
        val docId = dao.insertDocument(
            DocumentEntity(
                title = title.trim().take(120).ifEmpty { defaultDocumentTitle(docType, now) },
                folderId = folderId,
                docType = docType.name,
                isSensitive = isSensitive,
                createdAt = now,
                updatedAt = now
            )
        )
        val dir = documentDir(docId)
        pages.forEachIndexed { idx, (rawFile, procFile, side) ->
            val stamp = "${now}_${idx}_${(100..999).random()}"
            val rawDest = File(dir, "page_${stamp}_raw.jpg")
            val procDest = File(dir, "page_${stamp}_proc.jpg")
            copyOrKeep(rawFile, rawDest)
            copyOrKeep(procFile, procDest)
            dao.insertPage(
                PageEntity(
                    documentId = docId,
                    orderIndex = idx,
                    rawImagePath = rawDest.absolutePath,
                    processedImagePath = procDest.absolutePath,
                    tlX = 0f, tlY = 0f, trX = 1f, trY = 0f,
                    brX = 1f, brY = 1f, blX = 0f, blY = 1f,
                    filterName = filter.name,
                    clarity = 0.55f,
                    sideLabel = side,
                    createdAt = now
                )
            )
        }
        docId
    }

    suspend fun duplicatePage(page: ScanPage): Long = withContext(Dispatchers.IO) {
        val dir = documentDir(page.documentId)
        val now = System.currentTimeMillis()
        val stamp = "${now}_${(100..999).random()}"
        val rawDest = File(dir, "page_${stamp}_raw.jpg")
        val procDest = File(dir, "page_${stamp}_proc.jpg")
        copyOrKeep(File(page.rawImagePath), rawDest)
        copyOrKeep(File(page.processedImagePath), procDest)
        val nextOrder = dao.getMaxOrderIndex(page.documentId) + 1
        val newId = dao.insertPage(
            PageEntity(
                documentId = page.documentId,
                orderIndex = nextOrder,
                rawImagePath = rawDest.absolutePath,
                processedImagePath = procDest.absolutePath,
                tlX = page.quad.topLeft.x, tlY = page.quad.topLeft.y,
                trX = page.quad.topRight.x, trY = page.quad.topRight.y,
                brX = page.quad.bottomRight.x, brY = page.quad.bottomRight.y,
                blX = page.quad.bottomLeft.x, blY = page.quad.bottomLeft.y,
                filterName = page.filter.name,
                clarity = page.clarity,
                brightness = page.brightness,
                contrast = page.contrast,
                sharpness = page.sharpness,
                rotationDegrees = page.rotationDegrees,
                sideLabel = page.sideLabel,
                ocrText = page.ocrText,
                createdAt = now
            )
        )
        dao.touchDocument(page.documentId, now)
        newId
    }

    suspend fun duplicateDocument(source: ScanDocument): Long = withContext(Dispatchers.IO) {
        val now = System.currentTimeMillis()
        val newDocId = dao.insertDocument(
            DocumentEntity(
                title = "${source.title} (Copy)".take(120),
                folderId = source.folderId,
                isFavorite = false,
                isSensitive = source.isSensitive,
                docType = source.docType.name,
                ocrText = source.ocrText,
                createdAt = now,
                updatedAt = now
            )
        )
        val dir = documentDir(newDocId)
        source.pages.sortedBy { it.orderIndex }.forEachIndexed { idx, p ->
            val stamp = "${now}_${idx}_${(100..999).random()}"
            val rawDest = File(dir, "page_${stamp}_raw.jpg")
            val procDest = File(dir, "page_${stamp}_proc.jpg")
            copyOrKeep(File(p.rawImagePath), rawDest)
            copyOrKeep(File(p.processedImagePath), procDest)
            dao.insertPage(
                PageEntity(
                    documentId = newDocId,
                    orderIndex = idx,
                    rawImagePath = rawDest.absolutePath,
                    processedImagePath = procDest.absolutePath,
                    tlX = p.quad.topLeft.x, tlY = p.quad.topLeft.y,
                    trX = p.quad.topRight.x, trY = p.quad.topRight.y,
                    brX = p.quad.bottomRight.x, brY = p.quad.bottomRight.y,
                    blX = p.quad.bottomLeft.x, blY = p.quad.bottomLeft.y,
                    filterName = p.filter.name,
                    clarity = p.clarity,
                    brightness = p.brightness,
                    contrast = p.contrast,
                    sharpness = p.sharpness,
                    rotationDegrees = p.rotationDegrees,
                    sideLabel = p.sideLabel,
                    ocrText = p.ocrText,
                    createdAt = now
                )
            )
        }
        newDocId
    }

    suspend fun saveOcrResults(documentId: Long, perPageText: Map<Long, String>) = withContext(Dispatchers.IO) {
        val combined = StringBuilder()
        perPageText.forEach { (pageId, text) ->
            dao.updatePageOcrText(pageId, text.take(15000))
            if (text.isNotBlank()) {
                if (combined.isNotEmpty()) combined.append("\n\n")
                combined.append(text.trim())
            }
        }
        dao.updateDocumentOcrText(documentId, combined.toString().take(50000), System.currentTimeMillis())
    }

    suspend fun renameDocument(documentId: Long, title: String) = withContext(Dispatchers.IO) {
        val cleaned = title.trim().take(120).ifEmpty { return@withContext }
        dao.renameDocument(documentId, cleaned, System.currentTimeMillis())
    }

    suspend fun reorderPages(documentId: Long, orderedPageIds: List<Long>) = withContext(Dispatchers.IO) {
        dao.reorderPages(documentId, orderedPageIds)
    }

    suspend fun updatePageImageOnly(
        page: ScanPage,
        newProcessedPath: String,
        newFilter: ScanFilter,
        newClarity: Float,
        newRotation: Int
    ) = withContext(Dispatchers.IO) {
        val dir = documentDir(page.documentId)
        val dest = File(dir, "page_${System.currentTimeMillis()}_${(100..999).random()}_proc.jpg")
        copyOrKeep(File(newProcessedPath), dest)
        if (newProcessedPath.startsWith(stagingDir.absolutePath)) deleteQuietly(newProcessedPath)
        if (page.processedImagePath != dest.absolutePath) deleteQuietly(page.processedImagePath)
        dao.updatePage(
            PageEntity(
                id = page.id,
                documentId = page.documentId,
                orderIndex = page.orderIndex,
                rawImagePath = page.rawImagePath,
                processedImagePath = dest.absolutePath,
                tlX = page.quad.topLeft.x, tlY = page.quad.topLeft.y,
                trX = page.quad.topRight.x, trY = page.quad.topRight.y,
                brX = page.quad.bottomRight.x, brY = page.quad.bottomRight.y,
                blX = page.quad.bottomLeft.x, blY = page.quad.bottomLeft.y,
                filterName = newFilter.name,
                clarity = newClarity,
                brightness = page.brightness,
                contrast = page.contrast,
                sharpness = page.sharpness,
                rotationDegrees = ((newRotation % 360) + 360) % 360,
                sideLabel = page.sideLabel,
                ocrText = page.ocrText,
                isBookmarked = page.isBookmarked,
                createdAt = page.createdAt
            )
        )
        dao.touchDocument(page.documentId, System.currentTimeMillis())
    }

    suspend fun updateDocumentBackupState(documentId: Long, cloudDocId: String?, backedUpAt: Long?, hash: String?) =
        withContext(Dispatchers.IO) {
            dao.updateDocumentBackupState(documentId, cloudDocId, backedUpAt, hash)
        }

    suspend fun clearAllBackupStates() = withContext(Dispatchers.IO) {
        dao.clearAllBackupStates()
    }

    suspend fun deletePage(page: ScanPage) = withContext(Dispatchers.IO) {
        dao.deletePageById(page.id)
        deleteQuietly(page.rawImagePath)
        deleteQuietly(page.processedImagePath)
        val remaining = dao.getDocumentWithPages(page.documentId)?.pages
            ?.sortedBy { it.orderIndex } ?: emptyList()
        if (remaining.isEmpty()) {
            dao.deleteDocumentById(page.documentId)
            documentDir(page.documentId).deleteRecursively()
        } else {
            dao.reorderPages(page.documentId, remaining.map { it.id })
        }
    }

    suspend fun deleteDocument(documentId: Long) = withContext(Dispatchers.IO) {
        dao.deleteDocumentById(documentId)
        documentDir(documentId).deleteRecursively()
    }

    suspend fun clearAllLocalData() = withContext(Dispatchers.IO) {
        dao.deleteAllDocuments()
        dao.deleteAllFolders()
        dao.clearDraft()
        scansRootDir.deleteRecursively()
        scansRootDir.mkdirs()
        stagingDir.deleteRecursively()
        stagingDir.mkdirs()
        exportsDir.deleteRecursively()
        exportsDir.mkdirs()
    }

    data class StorageBreakdown(
        val scansBytes: Long,
        val exportsBytes: Long,
        val tempCacheBytes: Long,
        val signaturesBytes: Long
    ) {
        val totalBytes: Long get() = scansBytes + exportsBytes + tempCacheBytes + signaturesBytes
    }

    suspend fun getStorageBreakdown(): StorageBreakdown = withContext(Dispatchers.IO) {
        fun dirSize(dir: File): Long = if (dir.exists()) dir.walkTopDown().filter { it.isFile }.sumOf { it.length() } else 0L
        val sigDir = File(appContext.filesDir, "signatures")
        StorageBreakdown(
            scansBytes = dirSize(scansRootDir),
            exportsBytes = dirSize(exportsDir),
            tempCacheBytes = dirSize(stagingDir) + (appContext.cacheDir.listFiles()?.filter { it.isFile }?.sumOf { it.length() } ?: 0L),
            signaturesBytes = dirSize(sigDir)
        )
    }

    suspend fun clearTemporaryCache(): Long = withContext(Dispatchers.IO) {
        val before = getStorageBreakdown()
        stagingDir.deleteRecursively()
        stagingDir.mkdirs()
        exportsDir.deleteRecursively()
        exportsDir.mkdirs()
        appContext.cacheDir.listFiles()?.filter { it.isFile }?.forEach { runCatching { it.delete() } }
        val after = getStorageBreakdown()
        (before.tempCacheBytes + before.exportsBytes) - (after.tempCacheBytes + after.exportsBytes)
    }

    private fun copyOrKeep(src: File, dest: File) {
        if (src.absolutePath == dest.absolutePath || !src.exists()) return
        dest.parentFile?.mkdirs()
        src.inputStream().use { input ->
            dest.outputStream().use { output -> input.copyTo(output) }
        }
    }

    private fun deleteQuietly(path: String) {
        runCatching {
            val f = File(path)
            if (f.exists()) f.delete()
        }
    }

    private fun defaultDocumentTitle(docType: DocType, timestamp: Long): String {
        val fmt = SimpleDateFormat("MMM d, HH:mm", Locale.getDefault())
        val prefix = when (docType) {
            DocType.ID_CARD -> "ID Card"
            DocType.BOOK -> "Book Scan"
            DocType.PDF_IMPORT -> "PDF"
            DocType.DOCUMENT -> "Scan"
        }
        return "$prefix ${fmt.format(Date(timestamp))}"
    }

    private fun DocumentWithPagesEntity.toDomain(): ScanDocument = ScanDocument(
        id = document.id,
        title = document.title,
        folderId = document.folderId,
        isFavorite = document.isFavorite,
        isSensitive = document.isSensitive,
        docType = DocType.fromStored(document.docType),
        category = DocumentCategory.fromStored(document.category),
        ocrText = document.ocrText,
        cloudDocId = document.cloudDocId,
        lastBackedUpAt = document.lastBackedUpAt,
        backupHash = document.backupHash,
        createdAt = document.createdAt,
        updatedAt = document.updatedAt,
        pages = pages.sortedBy { it.orderIndex }.map { it.toDomain() }
    )

    private fun PageEntity.toDomain(): ScanPage = ScanPage(
        id = id,
        documentId = documentId,
        orderIndex = orderIndex,
        rawImagePath = rawImagePath,
        processedImagePath = processedImagePath,
        quad = CropQuad(
            NormPoint(tlX, tlY), NormPoint(trX, trY),
            NormPoint(brX, brY), NormPoint(blX, blY)
        ),
        filter = ScanFilter.fromStored(filterName),
        clarity = clarity,
        brightness = brightness,
        contrast = contrast,
        sharpness = sharpness,
        rotationDegrees = rotationDegrees,
        sideLabel = sideLabel,
        ocrText = ocrText,
        isBookmarked = isBookmarked,
        createdAt = createdAt
    )
}
