package com.example.data

enum class DocumentCategory(val label: String) {
    CHAT("Chat"),
    NOTE("Note"),
    REPORT("Report")
}

enum class BlockRole(val label: String) {
    USER("Prompt"),
    ASSISTANT("NotebookLM"),
    HEADING("Heading"),
    NOTE("Note"),
    QUOTE("Quote"),
    LIST("List"),
    TABLE("Table"),
    FORMULA("Formula")
}

enum class SourceOrigin(val label: String) {
    SHARE("Share Sheet"),
    CLIPBOARD("Clipboard"),
    FILE("File Import"),
    MANUAL("Editor")
}

enum class ExportFormat(val label: String) {
    PDF("PDF"),
    PNG_SINGLE("PNG Scroll"),
    PNG_PAGES("PNG Pages"),
    SAMSUNG_TEXT("Samsung Text"),
    SAMSUNG_IMAGE("Samsung Image"),
    SAMSUNG_PDF("Samsung PDF")
}

enum class ExportDestination(val label: String) {
    SAMSUNG_NOTES("Samsung Notes"),
    STORAGE("Saved File"),
    SHARE_SHEET("System Share")
}

enum class PaperStylePreset(
    val label: String,
    val description: String
) {
    EDITORIAL_IVORY("Ivory Paper", "Warm parchment with serif headings"),
    CLEAN_WHITE("Crisp White", "High-clarity print & note page"),
    SPEN_MARGIN("S Pen Margin", "Wide right margin for annotations"),
    MIDNIGHT_SLATE("Midnight", "Dark slate ink card styling")
}

enum class PdfPageSize(val label: String, val widthPt: Int, val heightPt: Int) {
    A4("A4", 595, 842),
    LETTER("US Letter", 612, 792)
}

enum class PngLayoutMode(val label: String) {
    PAGED_CARDS("Paged Cards"),
    LONG_SCROLL("Long Image")
}

enum class SamsungTransferMode(val label: String, val subtitle: String) {
    PDF("Annotatable PDF", "Best for S Pen markup in Samsung Notes"),
    IMAGE("Styled Pages", "Embed crisp PNG cards directly in a note"),
    TEXT("Editable Text", "Import clean plain text with headings")
}

enum class ThemeMode(val label: String) {
    SYSTEM("System"),
    LIGHT("Light"),
    DARK("Dark")
}

enum class ExportStudioTarget(val label: String) {
    SAMSUNG_NOTES("Samsung Notes"),
    PDF("PDF"),
    IMAGE("PNG Image")
}

data class ContentBlock(
    val id: Long = 0,
    val documentId: Long = 0,
    val orderIndex: Int = 0,
    val role: BlockRole = BlockRole.NOTE,
    val text: String,
    val citations: List<String> = emptyList(),
    val timestampLabel: String? = null,
    val isSelected: Boolean = true
)

data class NotebookDocument(
    val id: Long = 0,
    val title: String,
    val notebookName: String,
    val category: DocumentCategory,
    val rawText: String,
    val sourceOrigin: SourceOrigin,
    val createdAt: Long,
    val updatedAt: Long,
    val isPinned: Boolean,
    val totalBlocks: Int,
    val selectedBlocks: Int
)

data class ExportRecord(
    val id: Long = 0,
    val documentId: Long?,
    val documentTitle: String,
    val format: ExportFormat,
    val destination: ExportDestination,
    val pageCount: Int,
    val fileName: String,
    val contentUriString: String?,
    val stylePreset: PaperStylePreset,
    val exportedAt: Long
)

data class ExportConfig(
    val target: ExportStudioTarget = ExportStudioTarget.SAMSUNG_NOTES,
    val samsungMode: SamsungTransferMode = SamsungTransferMode.PDF,
    val stylePreset: PaperStylePreset = PaperStylePreset.EDITORIAL_IVORY,
    val pdfPageSize: PdfPageSize = PdfPageSize.A4,
    val pngLayoutMode: PngLayoutMode = PngLayoutMode.PAGED_CARDS,
    val includeHeader: Boolean = true,
    val includeCitations: Boolean = true,
    val includeTimestamps: Boolean = true,
    val includePageNumbers: Boolean = true,
    val includeSourceFooter: Boolean = true
)
