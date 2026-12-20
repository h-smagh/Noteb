package com.example.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface DocumentDao {
    @Query("SELECT * FROM notebook_documents ORDER BY isPinned DESC, updatedAt DESC")
    fun observeAllDocuments(): Flow<List<NotebookDocumentEntity>>

    @Query("SELECT * FROM notebook_documents WHERE id = :id LIMIT 1")
    fun observeDocumentById(id: Long): Flow<NotebookDocumentEntity?>

    @Query("SELECT * FROM notebook_documents WHERE id = :id LIMIT 1")
    suspend fun getDocumentById(id: Long): NotebookDocumentEntity?

    @Query("SELECT * FROM content_blocks WHERE documentId = :documentId ORDER BY orderIndex ASC")
    fun observeBlocksForDocument(documentId: Long): Flow<List<ContentBlockEntity>>

    @Query("SELECT * FROM content_blocks WHERE documentId = :documentId ORDER BY orderIndex ASC")
    suspend fun getBlocksForDocument(documentId: Long): List<ContentBlockEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertDocument(document: NotebookDocumentEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertBlocks(blocks: List<ContentBlockEntity>)

    @Update
    suspend fun updateDocument(document: NotebookDocumentEntity)

    @Update
    suspend fun updateBlock(block: ContentBlockEntity)

    @Query("DELETE FROM content_blocks WHERE id = :blockId")
    suspend fun deleteBlockById(blockId: Long)

    @Query("DELETE FROM content_blocks WHERE documentId = :documentId")
    suspend fun deleteBlocksForDocument(documentId: Long)

    @Query("DELETE FROM notebook_documents WHERE id = :documentId")
    suspend fun deleteDocumentById(documentId: Long)

    @Query("UPDATE notebook_documents SET isPinned = :isPinned, updatedAt = :updatedAt WHERE id = :documentId")
    suspend fun setPinned(documentId: Long, isPinned: Boolean, updatedAt: Long)

    @Query(
        "UPDATE notebook_documents SET totalBlocks = :total, selectedBlocks = :selected, updatedAt = :updatedAt WHERE id = :documentId"
    )
    suspend fun updateBlockCounts(documentId: Long, total: Int, selected: Int, updatedAt: Long)

    @Transaction
    suspend fun insertDocumentWithBlocks(
        document: NotebookDocumentEntity,
        blocks: List<ContentBlockEntity>
    ): Long {
        val docId = insertDocument(document)
        val keyedBlocks = blocks.mapIndexed { index, block ->
            block.copy(documentId = docId, orderIndex = index)
        }
        insertBlocks(keyedBlocks)
        return docId
    }

    @Transaction
    suspend fun replaceBlocksForDocument(
        documentId: Long,
        blocks: List<ContentBlockEntity>,
        updatedAt: Long
    ) {
        deleteBlocksForDocument(documentId)
        val reindexed = blocks.mapIndexed { index, block ->
            block.copy(id = 0, documentId = documentId, orderIndex = index)
        }
        insertBlocks(reindexed)
        updateBlockCounts(
            documentId = documentId,
            total = reindexed.size,
            selected = reindexed.count { it.isSelected },
            updatedAt = updatedAt
        )
    }
}

@Dao
interface ExportRecordDao {
    @Query("SELECT * FROM export_records ORDER BY exportedAt DESC")
    fun observeAllExports(): Flow<List<ExportRecordEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertExport(record: ExportRecordEntity): Long

    @Query("DELETE FROM export_records WHERE id = :id")
    suspend fun deleteExportById(id: Long)

    @Query("DELETE FROM export_records")
    suspend fun clearAllExports()
}
