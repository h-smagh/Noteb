package com.example.data.local

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(tableName = "notebook_documents")
data class NotebookDocumentEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val title: String,
    val notebookName: String,
    val category: String,
    val rawText: String,
    val sourceOrigin: String,
    val createdAt: Long,
    val updatedAt: Long,
    val isPinned: Boolean = false,
    val totalBlocks: Int = 0,
    val selectedBlocks: Int = 0
)

@Entity(
    tableName = "content_blocks",
    foreignKeys = [
        ForeignKey(
            entity = NotebookDocumentEntity::class,
            parentColumns = ["id"],
            childColumns = ["documentId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index("documentId")]
)
data class ContentBlockEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val documentId: Long,
    val orderIndex: Int,
    val role: String,
    val text: String,
    val citationsJson: String = "[]",
    val timestampLabel: String? = null,
    val isSelected: Boolean = true
)

@Entity(
    tableName = "export_records",
    foreignKeys = [
        ForeignKey(
            entity = NotebookDocumentEntity::class,
            parentColumns = ["id"],
            childColumns = ["documentId"],
            onDelete = ForeignKey.SET_NULL
        )
    ],
    indices = [Index("documentId")]
)
data class ExportRecordEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val documentId: Long?,
    val documentTitle: String,
    val format: String,
    val destination: String,
    val pageCount: Int,
    val fileName: String,
    val contentUriString: String?,
    val stylePreset: String,
    val exportedAt: Long
)
