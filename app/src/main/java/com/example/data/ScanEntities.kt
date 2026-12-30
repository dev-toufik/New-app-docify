package com.example.data

import android.content.Context
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Embedded
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Relation
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.Transaction
import androidx.room.Update
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import kotlinx.coroutines.flow.Flow

@Entity(tableName = "folders")
data class FolderEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val name: String,
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "documents")
data class DocumentEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val title: String,
    val folderId: Long? = null,
    val isFavorite: Boolean = false,
    val isSensitive: Boolean = false,
    val docType: String = "DOCUMENT",
    val category: String = "OTHER",
    val ocrText: String = "",
    val cloudDocId: String? = null,
    val lastBackedUpAt: Long? = null,
    val backupHash: String? = null,
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "pages",
    foreignKeys = [
        ForeignKey(
            entity = DocumentEntity::class,
            parentColumns = ["id"],
            childColumns = ["documentId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index("documentId")]
)
data class PageEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val documentId: Long,
    val orderIndex: Int,
    val rawImagePath: String,
    val processedImagePath: String,
    val tlX: Float,
    val tlY: Float,
    val trX: Float,
    val trY: Float,
    val brX: Float,
    val brY: Float,
    val blX: Float,
    val blY: Float,
    val filterName: String,
    val clarity: Float,
    val brightness: Float = 0f,
    val contrast: Float = 1f,
    val sharpness: Float = 0.2f,
    val rotationDegrees: Int = 0,
    val sideLabel: String = "NONE",
    val ocrText: String = "",
    val isBookmarked: Boolean = false,
    val createdAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "drafts")
data class DraftEntity(
    @PrimaryKey val id: Int = 1,
    val rawImagePath: String,
    val documentId: Long?,
    val docType: String,
    val sideLabel: String,
    val tlX: Float,
    val tlY: Float,
    val trX: Float,
    val trY: Float,
    val brX: Float,
    val brY: Float,
    val blX: Float,
    val blY: Float,
    val filterName: String,
    val updatedAt: Long = System.currentTimeMillis()
)

data class DocumentWithPagesEntity(
    @Embedded val document: DocumentEntity,
    @Relation(
        parentColumn = "id",
        entityColumn = "documentId"
    )
    val pages: List<PageEntity>
)

@Dao
interface ScanDao {
    @Transaction
    @Query("SELECT * FROM documents ORDER BY updatedAt DESC")
    fun observeAllDocumentsWithPages(): Flow<List<DocumentWithPagesEntity>>

    @Query("SELECT * FROM folders ORDER BY name ASC")
    fun observeAllFolders(): Flow<List<FolderEntity>>

    @Query("SELECT * FROM drafts WHERE id = 1")
    fun observeDraft(): Flow<DraftEntity?>

    @Transaction
    @Query("SELECT * FROM documents WHERE id = :documentId")
    suspend fun getDocumentWithPages(documentId: Long): DocumentWithPagesEntity?

    @Query("SELECT * FROM folders WHERE id = :folderId")
    suspend fun getFolderById(folderId: Long): FolderEntity?

    @Query("SELECT * FROM pages WHERE id = :pageId")
    suspend fun getPageById(pageId: Long): PageEntity?

    @Query("SELECT COALESCE(MAX(orderIndex), -1) FROM pages WHERE documentId = :documentId")
    suspend fun getMaxOrderIndex(documentId: Long): Int

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertFolder(folder: FolderEntity): Long

    @Query("UPDATE folders SET name = :name, updatedAt = :updatedAt WHERE id = :folderId")
    suspend fun renameFolder(folderId: Long, name: String, updatedAt: Long)

    @Query("UPDATE documents SET folderId = NULL WHERE folderId = :folderId")
    suspend fun clearFolderFromDocuments(folderId: Long)

    @Query("DELETE FROM folders WHERE id = :folderId")
    suspend fun deleteFolderById(folderId: Long)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertDocument(document: DocumentEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertPage(page: PageEntity): Long

    @Update
    suspend fun updatePage(page: PageEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun saveDraft(draft: DraftEntity)

    @Query("DELETE FROM drafts")
    suspend fun clearDraft()

    @Query("UPDATE documents SET title = :title, updatedAt = :updatedAt WHERE id = :documentId")
    suspend fun renameDocument(documentId: Long, title: String, updatedAt: Long)

    @Query("UPDATE documents SET folderId = :folderId, updatedAt = :updatedAt WHERE id = :documentId")
    suspend fun moveDocumentToFolder(documentId: Long, folderId: Long?, updatedAt: Long)

    @Query("UPDATE documents SET isFavorite = :favorite, updatedAt = :updatedAt WHERE id = :documentId")
    suspend fun setDocumentFavorite(documentId: Long, favorite: Boolean, updatedAt: Long)

    @Query("UPDATE documents SET isSensitive = :sensitive, updatedAt = :updatedAt WHERE id = :documentId")
    suspend fun setDocumentSensitive(documentId: Long, sensitive: Boolean, updatedAt: Long)

    @Query("UPDATE documents SET ocrText = :ocrText, updatedAt = :updatedAt WHERE id = :documentId")
    suspend fun updateDocumentOcrText(documentId: Long, ocrText: String, updatedAt: Long)

    @Query("UPDATE documents SET category = :category, updatedAt = :updatedAt WHERE id = :documentId")
    suspend fun updateDocumentCategory(documentId: Long, category: String, updatedAt: Long)

    @Query("UPDATE pages SET ocrText = :ocrText WHERE id = :pageId")
    suspend fun updatePageOcrText(pageId: Long, ocrText: String)

    @Query("UPDATE pages SET isBookmarked = :bookmarked WHERE id = :pageId")
    suspend fun updatePageBookmarked(pageId: Long, bookmarked: Boolean)

    @Query("UPDATE documents SET cloudDocId = :cloudDocId, lastBackedUpAt = :backedUpAt, backupHash = :hash WHERE id = :documentId")
    suspend fun updateDocumentBackupState(documentId: Long, cloudDocId: String?, backedUpAt: Long?, hash: String?)

    @Query("UPDATE documents SET cloudDocId = NULL, lastBackedUpAt = NULL, backupHash = NULL")
    suspend fun clearAllBackupStates()

    @Query("UPDATE documents SET updatedAt = :updatedAt WHERE id = :documentId")
    suspend fun touchDocument(documentId: Long, updatedAt: Long)

    @Query("UPDATE pages SET orderIndex = :orderIndex WHERE id = :pageId")
    suspend fun updatePageOrder(pageId: Long, orderIndex: Int)

    @Query("DELETE FROM documents WHERE id = :documentId")
    suspend fun deleteDocumentById(documentId: Long)

    @Query("DELETE FROM pages WHERE id = :pageId")
    suspend fun deletePageById(pageId: Long)

    @Query("DELETE FROM documents")
    suspend fun deleteAllDocuments()

    @Query("DELETE FROM folders")
    suspend fun deleteAllFolders()

    @Transaction
    suspend fun reorderPages(documentId: Long, orderedPageIds: List<Long>) {
        orderedPageIds.forEachIndexed { index, pageId ->
            updatePageOrder(pageId, index)
        }
        touchDocument(documentId, System.currentTimeMillis())
    }
}

@Database(
    entities = [FolderEntity::class, DocumentEntity::class, PageEntity::class, DraftEntity::class],
    version = 3,
    exportSchema = false
)
abstract class FolioDatabase : RoomDatabase() {
    abstract fun scanDao(): ScanDao

    companion object {
        private val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE documents ADD COLUMN category TEXT NOT NULL DEFAULT 'OTHER'")
                db.execSQL("ALTER TABLE pages ADD COLUMN isBookmarked INTEGER NOT NULL DEFAULT 0")
            }
        }

        @Volatile
        private var instance: FolioDatabase? = null

        fun getInstance(context: Context): FolioDatabase {
            return instance ?: synchronized(this) {
                instance ?: Room.databaseBuilder(
                    context.applicationContext,
                    FolioDatabase::class.java,
                    "folio_scans.db"
                )
                    .addMigrations(MIGRATION_2_3)
                    .build().also { instance = it }
            }
        }
    }
}
