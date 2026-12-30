package com.example.cloud

import android.content.Context
import android.graphics.Bitmap
import android.util.Base64
import com.example.R
import com.example.data.ScanRepository
import com.example.imaging.DocumentProcessor
import com.example.model.DocType
import com.example.model.ScanDocument
import com.example.model.ScanFilter
import com.example.model.ScanFolder
import com.google.firebase.Timestamp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.File
import java.security.MessageDigest

data class CloudDocumentSummary(
    val cloudDocId: String,
    val title: String,
    val folderName: String?,
    val docType: DocType,
    val favorite: Boolean,
    val sensitive: Boolean,
    val pageCount: Int,
    val byteSize: Long,
    val contentHash: String,
    val ocrText: String,
    val updatedAtMillis: Long
)

data class BackupProgress(
    val isActive: Boolean = false,
    val currentStep: String = "",
    val completedCount: Int = 0,
    val totalCount: Int = 0,
    val failedTitles: List<String> = emptyList(),
    val lastMessage: String? = null
)

data class BackupSummaryStats(
    val totalDocuments: Int = 0,
    val totalBytes: Long = 0L,
    val lastBackupAtMillis: Long? = null
)

/**
 * Optional Firestore cloud backup repository.
 * - Uses the provisioned named database ID (`R.string.firestore_database_id`).
 * - Compresses each page JPEG to fit strictly under Firestore's 1 MB document limit (<= 680,000 Base64 chars).
 * - Deduplicates unchanged documents via SHA-256 content hashes.
 * - Strictly owner-scoped under /users/{uid}/... matching firestore.rules.
 */
class CloudBackupRepository(context: Context) {
    private val appContext = context.applicationContext
    private val auth: FirebaseAuth by lazy { FirebaseAuth.getInstance() }
    private val db: FirebaseFirestore by lazy {
        FirebaseFirestore.getInstance(appContext.getString(R.string.firestore_database_id))
    }

    private fun requireUid(): String =
        auth.currentUser?.uid ?: throw IllegalStateException("Please sign in with Google first")

    fun computeContentHash(doc: ScanDocument): String {
        val md = MessageDigest.getInstance("SHA-256")
        md.update(doc.title.toByteArray(Charsets.UTF_8))
        md.update(doc.docType.name.toByteArray(Charsets.UTF_8))
        md.update(doc.isFavorite.toString().toByteArray(Charsets.UTF_8))
        md.update(doc.ocrText.toByteArray(Charsets.UTF_8))
        doc.pages.sortedBy { it.orderIndex }.forEach { page ->
            md.update(page.filter.name.toByteArray(Charsets.UTF_8))
            md.update(page.rotationDegrees.toString().toByteArray(Charsets.UTF_8))
            md.update(page.sideLabel.toByteArray(Charsets.UTF_8))
            val len = runCatching { File(page.processedImagePath).length() }.getOrDefault(0L)
            md.update(len.toString().toByteArray(Charsets.UTF_8))
        }
        return md.digest().joinToString("") { "%02x".format(it) }
    }

    private fun compressPageToBase64(path: String): Pair<String, Int>? {
        val attempts = listOf(1280 to 72, 1080 to 62, 900 to 52, 720 to 44)
        for ((maxDim, quality) in attempts) {
            val bmp = DocumentProcessor.decodeBitmap(path, maxDimension = maxDim) ?: return null
            val bytes = try {
                ByteArrayOutputStream().use { out ->
                    bmp.compress(Bitmap.CompressFormat.JPEG, quality, out)
                    out.toByteArray()
                }
            } finally {
                bmp.recycle()
            }
            val b64 = Base64.encodeToString(bytes, Base64.NO_WRAP)
            if (b64.length in 16..660_000) {
                return b64 to bytes.size
            }
        }
        return null
    }

    suspend fun backupDocuments(
        documents: List<ScanDocument>,
        folders: List<ScanFolder>,
        localRepo: ScanRepository,
        autoBackupEnabled: Boolean,
        onProgress: (BackupProgress) -> Unit
    ): Result<BackupSummaryStats> = withContext(Dispatchers.IO) {
        val uid = try {
            requireUid()
        } catch (e: Exception) {
            return@withContext Result.failure(e)
        }
        val folderNames = folders.associate { it.id to it.name }
        val failed = mutableListOf<String>()
        var uploadedBytes = 0L

        try {
            // Sync folders first
            folders.forEach { folder ->
                val folderDocId = "folder_${folder.id}"
                val ref = db.collection("users").document(uid)
                    .collection("folders").document(folderDocId)
                val snap = ref.get().await()
                if (!snap.exists()) {
                    ref.set(
                        mapOf(
                            "userId" to uid,
                            "localId" to folder.id,
                            "name" to folder.name.take(80).ifEmpty { "Folder" },
                            "createdAt" to FieldValue.serverTimestamp(),
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    ).await()
                } else {
                    ref.update(
                        mapOf(
                            "localId" to folder.id,
                            "name" to folder.name.take(80).ifEmpty { "Folder" },
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    ).await()
                }
            }

            documents.forEachIndexed { idx, doc ->
                onProgress(
                    BackupProgress(
                        isActive = true,
                        currentStep = "Backing up ${doc.title}",
                        completedCount = idx,
                        totalCount = documents.size,
                        failedTitles = failed.toList()
                    )
                )

                if (doc.pages.isEmpty()) return@forEachIndexed
                val hash = computeContentHash(doc)
                if (doc.cloudDocId != null && doc.backupHash == hash) {
                    // Already backed up with identical content hash (deduplicated)
                    uploadedBytes += doc.totalByteSize
                    return@forEachIndexed
                }

                val cloudDocId = doc.cloudDocId?.takeIf { it.matches(Regex("^[a-zA-Z0-9_\\-]+$")) }
                    ?: "doc_${doc.id}"
                val docPath = "users/$uid/documents/$cloudDocId"

                try {
                    val compressedPages = mutableListOf<Pair<String, Int>>()
                    for (page in doc.pages.sortedBy { it.orderIndex }) {
                        val enc = compressPageToBase64(page.processedImagePath)
                            ?: throw IllegalStateException("Could not compress page ${page.orderIndex + 1}")
                        compressedPages.add(enc)
                    }
                    val totalCompressedBytes = compressedPages.sumOf { it.second.toLong() }
                    val folderName = doc.folderId?.let { folderNames[it] }?.take(80)
                    val ocrSnippet = doc.ocrText.take(50_000)

                    val docRef = db.collection("users").document(uid)
                        .collection("documents").document(cloudDocId)
                    val existingDoc = docRef.get().await()

                    val docData = mutableMapOf<String, Any?>(
                        "title" to doc.title.take(120).ifEmpty { "Scan" },
                        "folderName" to folderName?.takeIf { it.isNotBlank() },
                        "docType" to doc.docType.name,
                        "favorite" to doc.isFavorite,
                        "sensitive" to doc.isSensitive,
                        "pageCount" to compressedPages.size.coerceIn(1, 500),
                        "byteSize" to totalCompressedBytes.coerceAtLeast(0L),
                        "contentHash" to hash,
                        "ocrText" to ocrSnippet.takeIf { it.isNotBlank() },
                        "updatedAt" to FieldValue.serverTimestamp()
                    ).filterValues { it != null }

                    if (!existingDoc.exists()) {
                        val createMap = docData.toMutableMap().apply {
                            put("userId", uid)
                            put("createdAt", FieldValue.serverTimestamp())
                        }
                        docRef.set(createMap).await()
                    } else {
                        docRef.update(docData).await()
                    }

                    // Upload pages
                    doc.pages.sortedBy { it.orderIndex }.forEachIndexed { pageIdx, page ->
                        val (b64, _) = compressedPages[pageIdx]
                        val pageId = "page_$pageIdx"
                        val pageRef = docRef.collection("pages").document(pageId)
                        val existingPage = pageRef.get().await()
                        val safeSide = when (page.sideLabel) {
                            "FRONT", "BACK" -> page.sideLabel
                            else -> "NONE"
                        }
                        val pageData = mutableMapOf<String, Any?>(
                            "orderIndex" to pageIdx,
                            "filterName" to page.filter.name.take(40),
                            "rotationDegrees" to (((page.rotationDegrees % 360) + 360) % 360),
                            "sideLabel" to safeSide,
                            "imageBase64" to b64,
                            "ocrText" to page.ocrText.take(15_000).takeIf { it.isNotBlank() },
                            "updatedAt" to FieldValue.serverTimestamp()
                        ).filterValues { it != null }
                        if (!existingPage.exists()) {
                            pageData.toMutableMap().apply {
                                put("userId", uid)
                                put("createdAt", FieldValue.serverTimestamp())
                            }.let { pageRef.set(it).await() }
                        } else {
                            pageRef.update(pageData).await()
                        }
                    }

                    // Remove any stale page documents if the document shrank in page count
                    val existingPagesSnap = docRef.collection("pages").get().await()
                    val validPageIds = (0 until compressedPages.size).map { "page_$it" }.toSet()
                    for (oldPageDoc in existingPagesSnap.documents) {
                        if (oldPageDoc.id !in validPageIds) {
                            runCatching { oldPageDoc.reference.delete().await() }
                        }
                    }

                    uploadedBytes += totalCompressedBytes
                    localRepo.updateDocumentBackupState(doc.id, cloudDocId, System.currentTimeMillis(), hash)
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    handleFirestoreError(e, OperationType.WRITE, docPath, auth)
                    failed.add(doc.title)
                }
            }

            // Refresh aggregate stats in settings
            val cloudList = listCloudDocuments().getOrDefault(emptyList())
            val stats = BackupSummaryStats(
                totalDocuments = cloudList.size,
                totalBytes = cloudList.sumOf { it.byteSize },
                lastBackupAtMillis = System.currentTimeMillis()
            )
            saveBackupSettings(autoBackupEnabled, stats)

            onProgress(
                BackupProgress(
                    isActive = false,
                    currentStep = "",
                    completedCount = documents.size - failed.size,
                    totalCount = documents.size,
                    failedTitles = failed,
                    lastMessage = if (failed.isEmpty()) "Backup complete (${documents.size} document${if (documents.size == 1) "" else "s"})"
                    else "${documents.size - failed.size} backed up, ${failed.size} failed"
                )
            )
            Result.success(stats)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, "users/$uid", auth)
            onProgress(BackupProgress(isActive = false, lastMessage = "Backup failed: ${e.localizedMessage}"))
            Result.failure(e)
        }
    }

    suspend fun listCloudDocuments(): Result<List<CloudDocumentSummary>> = withContext(Dispatchers.IO) {
        val uid = try {
            requireUid()
        } catch (e: Exception) {
            return@withContext Result.failure(e)
        }
        val path = "users/$uid/documents"
        try {
            val snap = db.collection("users").document(uid)
                .collection("documents").get().await()
            val list = snap.documents.mapNotNull { d ->
                val title = d.getString("title") ?: return@mapNotNull null
                val ts = d.get("updatedAt") as? Timestamp
                CloudDocumentSummary(
                    cloudDocId = d.id,
                    title = title,
                    folderName = d.getString("folderName"),
                    docType = DocType.fromStored(d.getString("docType") ?: "DOCUMENT"),
                    favorite = d.getBoolean("favorite") ?: false,
                    sensitive = d.getBoolean("sensitive") ?: false,
                    pageCount = (d.getLong("pageCount") ?: 0L).toInt(),
                    byteSize = d.getLong("byteSize") ?: 0L,
                    contentHash = d.getString("contentHash") ?: "",
                    ocrText = d.getString("ocrText") ?: "",
                    updatedAtMillis = ts?.toDate()?.time ?: System.currentTimeMillis()
                )
            }.sortedByDescending { it.updatedAtMillis }
            Result.success(list)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.LIST, path, auth)
            Result.failure(e)
        }
    }

    suspend fun restoreDocuments(
        cloudDocIds: List<String>,
        localRepo: ScanRepository,
        existingLocalFolders: List<ScanFolder>,
        onProgress: (BackupProgress) -> Unit
    ): Result<Int> = withContext(Dispatchers.IO) {
        val uid = try {
            requireUid()
        } catch (e: Exception) {
            return@withContext Result.failure(e)
        }
        var restored = 0
        val failed = mutableListOf<String>()
        val folderCache = existingLocalFolders.associate { it.name.lowercase() to it.id }.toMutableMap()

        cloudDocIds.forEachIndexed { idx, cloudDocId ->
            onProgress(
                BackupProgress(
                    isActive = true,
                    currentStep = "Restoring document ${idx + 1} of ${cloudDocIds.size}",
                    completedCount = idx,
                    totalCount = cloudDocIds.size
                )
            )
            val docPath = "users/$uid/documents/$cloudDocId"
            val tempFiles = mutableListOf<Pair<File, String>>()
            try {
                val docRef = db.collection("users").document(uid)
                    .collection("documents").document(cloudDocId)
                val snap = docRef.get().await()
                if (!snap.exists()) {
                    failed.add(cloudDocId)
                    return@forEachIndexed
                }
                val title = snap.getString("title") ?: "Restored Scan"
                val folderName = snap.getString("folderName")?.trim()?.takeIf { it.isNotEmpty() }
                val folderId = if (folderName != null) {
                    val key = folderName.lowercase()
                    folderCache[key] ?: localRepo.createFolder(folderName).also { folderCache[key] = it }
                } else null

                val pagesSnap = docRef.collection("pages").get().await()
                val sortedPages = pagesSnap.documents.sortedBy { it.getLong("orderIndex") ?: 0L }
                val ocrPerPage = mutableListOf<String>()
                var firstFilter = ScanFilter.ORIGINAL

                sortedPages.forEachIndexed { i, pDoc ->
                    val b64 = pDoc.getString("imageBase64") ?: return@forEachIndexed
                    val bytes = runCatching { Base64.decode(b64, Base64.NO_WRAP) }.getOrNull() ?: return@forEachIndexed
                    if (bytes.isEmpty()) return@forEachIndexed
                    val tmpFile = localRepo.newStagingRawFile()
                    tmpFile.writeBytes(bytes)
                    val side = pDoc.getString("sideLabel") ?: "NONE"
                    if (i == 0) firstFilter = ScanFilter.fromStored(pDoc.getString("filterName") ?: "ORIGINAL")
                    ocrPerPage.add(pDoc.getString("ocrText") ?: "")
                    tempFiles.add(tmpFile to side)
                }

                if (tempFiles.isEmpty()) {
                    failed.add(title)
                    return@forEachIndexed
                }

                val newDocId = localRepo.createDocumentFromImages(
                    title = title,
                    imageFiles = tempFiles,
                    docType = DocType.fromStored(snap.getString("docType") ?: "DOCUMENT"),
                    isSensitive = snap.getBoolean("sensitive") ?: false,
                    filter = firstFilter,
                    folderId = folderId
                )
                if (snap.getBoolean("favorite") == true) {
                    localRepo.setDocumentFavorite(newDocId, true)
                }
                val localDoc = localRepo.getDocument(newDocId)
                if (localDoc != null) {
                    val ocrMap = mutableMapOf<Long, String>()
                    localDoc.pages.forEachIndexed { i, page ->
                        val text = ocrPerPage.getOrNull(i).orEmpty()
                        if (text.isNotBlank()) ocrMap[page.id] = text
                    }
                    if (ocrMap.isNotEmpty()) {
                        localRepo.saveOcrResults(newDocId, ocrMap)
                    }
                    localRepo.updateDocumentBackupState(
                        newDocId,
                        cloudDocId,
                        System.currentTimeMillis(),
                        snap.getString("contentHash")
                    )
                }
                restored++
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                handleFirestoreError(e, OperationType.GET, docPath, auth)
                failed.add(cloudDocId)
            } finally {
                tempFiles.forEach { runCatching { it.first.delete() } }
            }
        }

        onProgress(
            BackupProgress(
                isActive = false,
                completedCount = restored,
                totalCount = cloudDocIds.size,
                failedTitles = failed,
                lastMessage = "Restored $restored document${if (restored == 1) "" else "s"}"
            )
        )
        Result.success(restored)
    }

    suspend fun saveBackupSettings(
        autoBackupEnabled: Boolean,
        stats: BackupSummaryStats
    ): Result<Unit> = withContext(Dispatchers.IO) {
        val uid = try {
            requireUid()
        } catch (e: Exception) {
            return@withContext Result.failure(e)
        }
        val ref = db.collection("users").document(uid).collection("settings").document("backup_state")
        val path = "users/$uid/settings/backup_state"
        try {
            val snap = ref.get().await()
            val payload = mutableMapOf<String, Any?>(
                "autoBackupEnabled" to autoBackupEnabled,
                "totalDocuments" to stats.totalDocuments.coerceIn(0, 10000),
                "totalBytes" to stats.totalBytes.coerceAtLeast(0L),
                "lastBackupAt" to if (stats.lastBackupAtMillis != null) FieldValue.serverTimestamp() else null,
                "updatedAt" to FieldValue.serverTimestamp()
            ).filterValues { it != null }
            if (!snap.exists()) {
                val createPayload = payload.toMutableMap().apply { put("userId", uid) }
                ref.set(createPayload).await()
            } else {
                ref.update(payload).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path, auth)
            Result.failure(e)
        }
    }

    suspend fun fetchBackupStats(): BackupSummaryStats? = withContext(Dispatchers.IO) {
        val uid = auth.currentUser?.uid ?: return@withContext null
        try {
            val snap = db.collection("users").document(uid)
                .collection("settings").document("backup_state").get().await()
            if (!snap.exists()) return@withContext null
            BackupSummaryStats(
                totalDocuments = (snap.getLong("totalDocuments") ?: 0L).toInt(),
                totalBytes = snap.getLong("totalBytes") ?: 0L,
                lastBackupAtMillis = (snap.get("lastBackupAt") as? Timestamp)?.toDate()?.time
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.GET, "users/$uid/settings/backup_state", auth)
            null
        }
    }

    suspend fun deleteAllCloudBackups(localRepo: ScanRepository): Result<Unit> = withContext(Dispatchers.IO) {
        val uid = try {
            requireUid()
        } catch (e: Exception) {
            return@withContext Result.failure(e)
        }
        try {
            val docsSnap = db.collection("users").document(uid).collection("documents").get().await()
            for (d in docsSnap.documents) {
                val pagesSnap = d.reference.collection("pages").get().await()
                for (p in pagesSnap.documents) {
                    p.reference.delete().await()
                }
                d.reference.delete().await()
            }
            val foldersSnap = db.collection("users").document(uid).collection("folders").get().await()
            for (f in foldersSnap.documents) {
                f.reference.delete().await()
            }
            runCatching {
                db.collection("users").document(uid).collection("settings").document("backup_state").delete().await()
            }
            localRepo.clearAllBackupStates()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, "users/$uid", auth)
            Result.failure(e)
        }
    }
}
