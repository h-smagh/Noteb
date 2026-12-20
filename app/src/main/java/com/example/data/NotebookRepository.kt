package com.example.data

import com.example.data.local.ContentBlockEntity
import com.example.data.local.DocumentDao
import com.example.data.local.ExportRecordDao
import com.example.data.local.ExportRecordEntity
import com.example.data.local.NotebookDocumentEntity
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import org.json.JSONArray

class NotebookRepository(
    private val documentDao: DocumentDao,
    private val exportRecordDao: ExportRecordDao
) {
    val allDocuments: Flow<List<NotebookDocument>> =
        documentDao.observeAllDocuments().map { list -> list.map { it.toDomain() } }

    val allExports: Flow<List<ExportRecord>> =
        exportRecordDao.observeAllExports().map { list -> list.map { it.toDomain() } }

    fun observeDocument(documentId: Long): Flow<NotebookDocument?> =
        documentDao.observeDocumentById(documentId).map { it?.toDomain() }

    fun observeBlocks(documentId: Long): Flow<List<ContentBlock>> =
        documentDao.observeBlocksForDocument(documentId).map { list -> list.map { it.toDomain() } }

    suspend fun getDocument(documentId: Long): NotebookDocument? =
        documentDao.getDocumentById(documentId)?.toDomain()

    suspend fun getBlocks(documentId: Long): List<ContentBlock> =
        documentDao.getBlocksForDocument(documentId).map { it.toDomain() }

    suspend fun createDocument(
        title: String,
        notebookName: String,
        category: DocumentCategory,
        rawText: String,
        sourceOrigin: SourceOrigin,
        blocks: List<ContentBlock>
    ): Long {
        val now = System.currentTimeMillis()
        val docEntity = NotebookDocumentEntity(
            title = title.ifBlank { "Untitled ${category.label}" },
            notebookName = notebookName.trim(),
            category = category.name,
            rawText = rawText,
            sourceOrigin = sourceOrigin.name,
            createdAt = now,
            updatedAt = now,
            isPinned = false,
            totalBlocks = blocks.size,
            selectedBlocks = blocks.count { it.isSelected }
        )
        return documentDao.insertDocumentWithBlocks(docEntity, blocks.map { it.toEntity(0) })
    }

    suspend fun updateDocumentMetadata(
        documentId: Long,
        title: String,
        notebookName: String,
        category: DocumentCategory
    ) {
        val current = documentDao.getDocumentById(documentId) ?: return
        documentDao.updateDocument(
            current.copy(
                title = title.ifBlank { "Untitled ${category.label}" },
                notebookName = notebookName.trim(),
                category = category.name,
                updatedAt = System.currentTimeMillis()
            )
        )
    }

    suspend fun setPinned(documentId: Long, pinned: Boolean) {
        documentDao.setPinned(documentId, pinned, System.currentTimeMillis())
    }

    suspend fun toggleBlockSelection(documentId: Long, block: ContentBlock) {
        val updated = block.copy(isSelected = !block.isSelected)
        documentDao.updateBlock(updated.toEntity(documentId))
        recountBlocks(documentId)
    }

    suspend fun updateBlockContent(
        documentId: Long,
        block: ContentBlock,
        newRole: BlockRole,
        newText: String,
        newCitations: List<String>
    ) {
        val updated = block.copy(
            role = newRole,
            text = newText,
            citations = newCitations
        )
        documentDao.updateBlock(updated.toEntity(documentId))
        documentDao.getDocumentById(documentId)?.let {
            documentDao.updateDocument(it.copy(updatedAt = System.currentTimeMillis()))
        }
    }

    suspend fun applyBlockSelectionFilter(
        documentId: Long,
        predicate: (ContentBlock) -> Boolean
    ) {
        val blocks = documentDao.getBlocksForDocument(documentId)
        val updated = blocks.map { entity ->
            entity.copy(isSelected = predicate(entity.toDomain()))
        }
        documentDao.replaceBlocksForDocument(documentId, updated, System.currentTimeMillis())
    }

    suspend fun moveBlock(documentId: Long, fromIndex: Int, toIndex: Int) {
        val current = documentDao.getBlocksForDocument(documentId).toMutableList()
        if (fromIndex !in current.indices || toIndex !in current.indices || fromIndex == toIndex) return
        val item = current.removeAt(fromIndex)
        current.add(toIndex, item)
        documentDao.replaceBlocksForDocument(documentId, current, System.currentTimeMillis())
    }

    suspend fun deleteBlock(documentId: Long, blockId: Long) {
        documentDao.deleteBlockById(blockId)
        recountBlocks(documentId)
    }

    suspend fun addBlock(documentId: Long, role: BlockRole, text: String, citations: List<String>) {
        val existing = documentDao.getBlocksForDocument(documentId)
        val entity = ContentBlockEntity(
            documentId = documentId,
            orderIndex = existing.size,
            role = role.name,
            text = text.trim(),
            citationsJson = citations.toJsonString(),
            timestampLabel = null,
            isSelected = true
        )
        documentDao.insertBlocks(listOf(entity))
        recountBlocks(documentId)
    }

    suspend fun deleteDocument(documentId: Long) {
        documentDao.deleteDocumentById(documentId)
    }

    suspend fun logExport(
        documentId: Long?,
        documentTitle: String,
        format: ExportFormat,
        destination: ExportDestination,
        pageCount: Int,
        fileName: String,
        contentUriString: String?,
        stylePreset: PaperStylePreset
    ): Long {
        return exportRecordDao.insertExport(
            ExportRecordEntity(
                documentId = documentId,
                documentTitle = documentTitle,
                format = format.name,
                destination = destination.name,
                pageCount = pageCount,
                fileName = fileName,
                contentUriString = contentUriString,
                stylePreset = stylePreset.name,
                exportedAt = System.currentTimeMillis()
            )
        )
    }

    suspend fun deleteExportRecord(id: Long) {
        exportRecordDao.deleteExportById(id)
    }

    private suspend fun recountBlocks(documentId: Long) {
        val blocks = documentDao.getBlocksForDocument(documentId)
        documentDao.updateBlockCounts(
            documentId = documentId,
            total = blocks.size,
            selected = blocks.count { it.isSelected },
            updatedAt = System.currentTimeMillis()
        )
    }
}

private fun NotebookDocumentEntity.toDomain() = NotebookDocument(
    id = id,
    title = title,
    notebookName = notebookName,
    category = runCatching { DocumentCategory.valueOf(category) }.getOrDefault(DocumentCategory.NOTE),
    rawText = rawText,
    sourceOrigin = runCatching { SourceOrigin.valueOf(sourceOrigin) }.getOrDefault(SourceOrigin.MANUAL),
    createdAt = createdAt,
    updatedAt = updatedAt,
    isPinned = isPinned,
    totalBlocks = totalBlocks,
    selectedBlocks = selectedBlocks
)

private fun ContentBlockEntity.toDomain() = ContentBlock(
    id = id,
    documentId = documentId,
    orderIndex = orderIndex,
    role = runCatching { BlockRole.valueOf(role) }.getOrDefault(BlockRole.NOTE),
    text = text,
    citations = citationsJson.parseJsonStringList(),
    timestampLabel = timestampLabel,
    isSelected = isSelected
)

private fun ContentBlock.toEntity(docId: Long) = ContentBlockEntity(
    id = id,
    documentId = if (documentId > 0) documentId else docId,
    orderIndex = orderIndex,
    role = role.name,
    text = text,
    citationsJson = citations.toJsonString(),
    timestampLabel = timestampLabel,
    isSelected = isSelected
)

private fun ExportRecordEntity.toDomain() = ExportRecord(
    id = id,
    documentId = documentId,
    documentTitle = documentTitle,
    format = runCatching { ExportFormat.valueOf(format) }.getOrDefault(ExportFormat.PDF),
    destination = runCatching { ExportDestination.valueOf(destination) }.getOrDefault(ExportDestination.STORAGE),
    pageCount = pageCount,
    fileName = fileName,
    contentUriString = contentUriString,
    stylePreset = runCatching { PaperStylePreset.valueOf(stylePreset) }.getOrDefault(PaperStylePreset.EDITORIAL_IVORY),
    exportedAt = exportedAt
)

private fun List<String>.toJsonString(): String {
    val array = JSONArray()
    forEach { array.put(it) }
    return array.toString()
}

private fun String.parseJsonStringList(): List<String> {
    if (isBlank()) return emptyList()
    return runCatching {
        val arr = JSONArray(this)
        List(arr.length()) { arr.optString(it) }.filter { it.isNotBlank() }
    }.getOrDefault(emptyList())
}
