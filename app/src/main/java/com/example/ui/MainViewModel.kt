package com.example.ui

import android.app.Application
import android.graphics.Bitmap
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.capture.CapturedPagePayload
import com.example.capture.UrlValidationResult
import com.example.capture.WebCaptureHelper
import com.example.data.BlockRole
import com.example.data.ContentBlock
import com.example.data.DocumentCategory
import com.example.data.ExportConfig
import com.example.data.ExportRecord
import com.example.data.ExportStudioTarget
import com.example.data.NotebookDocument
import com.example.data.NotebookRepository
import com.example.data.PaperStylePreset
import com.example.data.PdfPageSize
import com.example.data.PngLayoutMode
import com.example.data.PreferencesRepository
import com.example.data.SamsungTransferMode
import com.example.data.SourceOrigin
import com.example.data.ThemeMode
import com.example.data.UserPreferences
import com.example.data.local.AppDatabase
import com.example.export.ExportManager
import com.example.export.ExportOutcome
import com.example.parser.NotebookLmParser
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

enum class AppTab(val label: String) {
    LIBRARY("Library"),
    IMPORT("Import"),
    EXPORTS("Exports")
}

sealed interface AppDestination {
    data object Root : AppDestination
    data class WebCapture(val url: String) : AppDestination
    data class Curator(val documentId: Long) : AppDestination
    data class ExportStudio(val documentId: Long, val initialTarget: ExportStudioTarget = ExportStudioTarget.SAMSUNG_NOTES) : AppDestination
}

enum class ExportsFilter(val label: String) {
    ALL("All"),
    SAMSUNG("Samsung Notes"),
    PDF("PDF"),
    IMAGES("Images")
}

data class ImportDraftState(
    val notebookUrlInput: String = "",
    val urlError: String? = null,
    val rawText: String = "",
    val titleOverride: String = "",
    val notebookName: String = "",
    val preferredCategory: DocumentCategory? = null,
    val sourceOrigin: SourceOrigin = SourceOrigin.MANUAL,
    val detectedBlockCount: Int = 0,
    val detectedCategory: DocumentCategory = DocumentCategory.NOTE,
    val isParsing: Boolean = false
)

data class ExportStudioState(
    val config: ExportConfig = ExportConfig(),
    val previewBitmaps: List<Bitmap> = emptyList(),
    val isRenderingPreview: Boolean = false,
    val isExporting: Boolean = false,
    val lastOutcome: ExportOutcome? = null,
    val samsungNotesInstalled: Boolean = false
)

class MainViewModel(application: Application) : AndroidViewModel(application) {

    private val database = AppDatabase.getInstance(application)
    private val repository = NotebookRepository(database.documentDao(), database.exportRecordDao())
    val preferencesRepository = PreferencesRepository(application)
    val exportManager = ExportManager(application)

    val preferences: StateFlow<UserPreferences> = preferencesRepository.preferences

    private val _selectedTab = MutableStateFlow(AppTab.LIBRARY)
    val selectedTab: StateFlow<AppTab> = _selectedTab.asStateFlow()

    private val _backStack = MutableStateFlow<List<AppDestination>>(listOf(AppDestination.Root))
    val backStack: StateFlow<List<AppDestination>> = _backStack.asStateFlow()

    private val _searchQuery = MutableStateFlow("")
    val searchQuery: StateFlow<String> = _searchQuery.asStateFlow()

    private val _categoryFilter = MutableStateFlow<DocumentCategory?>(null)
    val categoryFilter: StateFlow<DocumentCategory?> = _categoryFilter.asStateFlow()

    private val _exportsFilter = MutableStateFlow(ExportsFilter.ALL)
    val exportsFilter: StateFlow<ExportsFilter> = _exportsFilter.asStateFlow()

    private val _importDraft = MutableStateFlow(ImportDraftState())
    val importDraft: StateFlow<ImportDraftState> = _importDraft.asStateFlow()

    private val _showSettingsSheet = MutableStateFlow(false)
    val showSettingsSheet: StateFlow<Boolean> = _showSettingsSheet.asStateFlow()

    private val _samsungInstalled = MutableStateFlow(exportManager.isSamsungNotesInstalled())
    val samsungInstalled: StateFlow<Boolean> = _samsungInstalled.asStateFlow()

    private val _studioState = MutableStateFlow(
        ExportStudioState(
            config = ExportConfig(
                stylePreset = preferences.value.defaultStylePreset,
                pdfPageSize = preferences.value.defaultPdfPageSize,
                samsungMode = preferences.value.defaultSamsungMode,
                includeSourceFooter = preferences.value.defaultIncludeFooter
            ),
            samsungNotesInstalled = _samsungInstalled.value
        )
    )
    val studioState: StateFlow<ExportStudioState> = _studioState.asStateFlow()

    private val _snackbarEvents = MutableSharedFlow<String>(extraBufferCapacity = 4)
    val snackbarEvents: SharedFlow<String> = _snackbarEvents.asSharedFlow()

    val allDocuments: StateFlow<List<NotebookDocument>> = repository.allDocuments
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val filteredDocuments: StateFlow<List<NotebookDocument>> = combine(
        repository.allDocuments,
        _searchQuery,
        _categoryFilter
    ) { docs, query, category ->
        docs.filter { doc ->
            val matchesCategory = category == null || doc.category == category
            val q = query.trim()
            val matchesQuery = q.isEmpty() ||
                doc.title.contains(q, ignoreCase = true) ||
                doc.notebookName.contains(q, ignoreCase = true) ||
                doc.rawText.contains(q, ignoreCase = true)
            matchesCategory && matchesQuery
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val filteredExports: StateFlow<List<ExportRecord>> = combine(
        repository.allExports,
        _exportsFilter
    ) { records, filter ->
        records.filter { rec ->
            when (filter) {
                ExportsFilter.ALL -> true
                ExportsFilter.SAMSUNG -> rec.format.name.startsWith("SAMSUNG_")
                ExportsFilter.PDF -> rec.format.name.contains("PDF")
                ExportsFilter.IMAGES -> rec.format.name.contains("PNG") || rec.format.name.contains("IMAGE")
            }
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val allExportsCount: StateFlow<Int> = combine(repository.allExports) { it.first().size }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), 0)

    private val _activeDocument = MutableStateFlow<NotebookDocument?>(null)
    val activeDocument: StateFlow<NotebookDocument?> = _activeDocument.asStateFlow()

    private val _activeBlocks = MutableStateFlow<List<ContentBlock>>(emptyList())
    val activeBlocks: StateFlow<List<ContentBlock>> = _activeBlocks.asStateFlow()

    private var activeDocJob: Job? = null
    private var activeBlocksJob: Job? = null
    private var previewJob: Job? = null

    fun refreshSamsungStatus() {
        val installed = exportManager.isSamsungNotesInstalled()
        _samsungInstalled.value = installed
        _studioState.value = _studioState.value.copy(samsungNotesInstalled = installed)
    }

    fun selectTab(tab: AppTab) {
        _selectedTab.value = tab
        _backStack.value = listOf(AppDestination.Root)
    }

    fun navigateToCurator(documentId: Long) {
        subscribeToDocument(documentId)
        _backStack.value = _backStack.value + AppDestination.Curator(documentId)
    }

    fun navigateToExportStudio(
        documentId: Long,
        initialTarget: ExportStudioTarget = ExportStudioTarget.SAMSUNG_NOTES
    ) {
        refreshSamsungStatus()
        subscribeToDocument(documentId)
        val prefs = preferences.value
        _studioState.value = _studioState.value.copy(
            config = ExportConfig(
                target = initialTarget,
                samsungMode = prefs.defaultSamsungMode,
                stylePreset = prefs.defaultStylePreset,
                pdfPageSize = prefs.defaultPdfPageSize,
                includeSourceFooter = prefs.defaultIncludeFooter
            ),
            lastOutcome = null
        )
        _backStack.value = _backStack.value + AppDestination.ExportStudio(documentId, initialTarget)
        schedulePreviewRefresh(documentId)
    }

    fun popBack(): Boolean {
        val stack = _backStack.value
        if (stack.size <= 1) return false
        val newStack = stack.dropLast(1)
        _backStack.value = newStack
        val top = newStack.last()
        if (top is AppDestination.Curator) {
            subscribeToDocument(top.documentId)
        } else if (top is AppDestination.ExportStudio) {
            subscribeToDocument(top.documentId)
            schedulePreviewRefresh(top.documentId)
        }
        return true
    }

    private fun subscribeToDocument(documentId: Long) {
        activeDocJob?.cancel()
        activeBlocksJob?.cancel()
        activeDocJob = viewModelScope.launch {
            repository.observeDocument(documentId).collect { doc ->
                _activeDocument.value = doc
            }
        }
        activeBlocksJob = viewModelScope.launch {
            repository.observeBlocks(documentId).collect { blocks ->
                _activeBlocks.value = blocks
            }
        }
    }

    fun updateSearchQuery(query: String) {
        _searchQuery.value = query
    }

    fun updateCategoryFilter(category: DocumentCategory?) {
        _categoryFilter.value = category
    }

    fun updateExportsFilter(filter: ExportsFilter) {
        _exportsFilter.value = filter
    }

    fun setShowSettingsSheet(show: Boolean) {
        if (show) refreshSamsungStatus()
        _showSettingsSheet.value = show
    }

    // Import draft management
    fun updateImportRawText(text: String, origin: SourceOrigin? = null) {
        val previewParse = if (text.isNotBlank()) {
            NotebookLmParser.parse(text, _importDraft.value.preferredCategory)
        } else {
            null
        }
        _importDraft.value = _importDraft.value.copy(
            rawText = text,
            sourceOrigin = origin ?: _importDraft.value.sourceOrigin,
            detectedBlockCount = previewParse?.blocks?.size ?: 0,
            detectedCategory = previewParse?.suggestedCategory ?: DocumentCategory.NOTE,
            titleOverride = _importDraft.value.titleOverride.ifBlank {
                if (origin != null && previewParse != null) previewParse.suggestedTitle else ""
            }
        )
    }

    fun updateImportTitle(title: String) {
        _importDraft.value = _importDraft.value.copy(titleOverride = title)
    }

    fun updateImportNotebookName(name: String) {
        _importDraft.value = _importDraft.value.copy(notebookName = name)
    }

    fun updateImportPreferredCategory(category: DocumentCategory?) {
        _importDraft.value = _importDraft.value.copy(preferredCategory = category)
    }

    fun insertExampleFormat() {
        updateImportRawText(NotebookLmParser.EXAMPLE_FORMAT_TEMPLATE, SourceOrigin.MANUAL)
        _snackbarEvents.tryEmit("Inserted example NotebookLM syntax")
    }

    fun pasteFromClipboard() {
        val text = exportManager.readClipboardText()
        if (text.isNullOrBlank()) {
            _snackbarEvents.tryEmit("Clipboard is empty — copy text from NotebookLM first")
            return
        }
        updateImportRawText(text, SourceOrigin.CLIPBOARD)
        _snackbarEvents.tryEmit("Pasted ${text.length} characters from clipboard")
    }

    fun updateImportUrl(url: String) {
        _importDraft.value = _importDraft.value.copy(
            notebookUrlInput = url,
            urlError = null
        )
    }

    fun pasteLinkFromClipboard() {
        val text = exportManager.readClipboardText()
        if (text.isNullOrBlank()) {
            _snackbarEvents.tryEmit("Clipboard is empty — copy a NotebookLM link first")
            return
        }
        val trimmed = text.trim()
        when (val result = WebCaptureHelper.validateNotebookUrl(trimmed)) {
            is UrlValidationResult.Valid -> {
                _importDraft.value = _importDraft.value.copy(
                    notebookUrlInput = result.normalizedUrl,
                    urlError = null
                )
            }
            is UrlValidationResult.Invalid -> {
                _importDraft.value = _importDraft.value.copy(
                    notebookUrlInput = trimmed,
                    urlError = result.reason
                )
            }
        }
    }

    fun openWebCapture() {
        val input = _importDraft.value.notebookUrlInput
        when (val result = WebCaptureHelper.validateNotebookUrl(input)) {
            is UrlValidationResult.Valid -> {
                _importDraft.value = _importDraft.value.copy(
                    notebookUrlInput = result.normalizedUrl,
                    urlError = null
                )
                _backStack.value = _backStack.value + AppDestination.WebCapture(result.normalizedUrl)
            }
            is UrlValidationResult.Invalid -> {
                _importDraft.value = _importDraft.value.copy(urlError = result.reason)
            }
        }
    }

    fun ingestCapturedPage(payload: CapturedPagePayload) {
        val parsed = WebCaptureHelper.toParsedResult(payload)
        if (parsed.blocks.isEmpty()) {
            _snackbarEvents.tryEmit("No content was captured from that page")
            return
        }
        viewModelScope.launch {
            val title = _importDraft.value.titleOverride.trim().ifBlank { parsed.suggestedTitle }
            val notebook = _importDraft.value.notebookName.trim()
            val docId = repository.createDocument(
                title = title,
                notebookName = notebook,
                category = _importDraft.value.preferredCategory ?: parsed.suggestedCategory,
                rawText = payload.rawText,
                sourceOrigin = SourceOrigin.SHARE,
                blocks = parsed.blocks
            )
            // Replace WebCapture screen on the stack with Curator so back returns cleanly to Import
            val baseStack = _backStack.value.filterNot { it is AppDestination.WebCapture }
            _backStack.value = baseStack + AppDestination.Curator(docId)
            subscribeToDocument(docId)
            _importDraft.value = ImportDraftState()
            _snackbarEvents.tryEmit("Captured ${parsed.blocks.size} items from NotebookLM")
        }
    }

    fun ingestIncomingShare(sharedText: String, subject: String?) {
        _selectedTab.value = AppTab.IMPORT
        val soleUrl = WebCaptureHelper.extractUrlIfSoleLink(sharedText)
        if (soleUrl != null) {
            _importDraft.value = ImportDraftState(
                notebookUrlInput = soleUrl,
                titleOverride = subject?.takeIf { it.isNotBlank() }.orEmpty(),
                sourceOrigin = SourceOrigin.SHARE
            )
            _backStack.value = listOf(AppDestination.Root, AppDestination.WebCapture(soleUrl))
            _snackbarEvents.tryEmit("Opening shared NotebookLM link for capture")
            return
        }
        _backStack.value = listOf(AppDestination.Root)
        val parsed = NotebookLmParser.parse(sharedText)
        _importDraft.value = ImportDraftState(
            rawText = sharedText,
            titleOverride = subject?.takeIf { it.isNotBlank() } ?: parsed.suggestedTitle,
            sourceOrigin = SourceOrigin.SHARE,
            detectedBlockCount = parsed.blocks.size,
            detectedCategory = parsed.suggestedCategory
        )
        _snackbarEvents.tryEmit("Received ${parsed.blocks.size} blocks via Share Sheet")
    }

    fun importFileText(fileName: String?, content: String) {
        val parsed = NotebookLmParser.parse(content)
        val cleanName = fileName?.substringBeforeLast('.')?.takeIf { it.isNotBlank() }
        _importDraft.value = ImportDraftState(
            rawText = content,
            titleOverride = cleanName ?: parsed.suggestedTitle,
            sourceOrigin = SourceOrigin.FILE,
            detectedBlockCount = parsed.blocks.size,
            detectedCategory = parsed.suggestedCategory
        )
        _snackbarEvents.tryEmit("Loaded ${parsed.blocks.size} blocks from ${fileName ?: "file"}")
    }

    fun clearImportDraft() {
        _importDraft.value = ImportDraftState()
    }

    fun parseAndSaveDraft() {
        val draft = _importDraft.value
        if (draft.rawText.isBlank()) {
            _snackbarEvents.tryEmit("Add or paste NotebookLM content first")
            return
        }
        _importDraft.value = draft.copy(isParsing = true)
        viewModelScope.launch {
            val parsed = NotebookLmParser.parse(draft.rawText, draft.preferredCategory)
            val title = draft.titleOverride.trim().ifBlank { parsed.suggestedTitle }
            val docId = repository.createDocument(
                title = title,
                notebookName = draft.notebookName.trim(),
                category = draft.preferredCategory ?: parsed.suggestedCategory,
                rawText = draft.rawText,
                sourceOrigin = draft.sourceOrigin,
                blocks = parsed.blocks
            )
            _importDraft.value = ImportDraftState()
            navigateToCurator(docId)
            _snackbarEvents.tryEmit("Imported ${parsed.blocks.size} items ready to curate")
        }
    }

    // Library mutations
    fun togglePin(doc: NotebookDocument) {
        viewModelScope.launch {
            repository.setPinned(doc.id, !doc.isPinned)
        }
    }

    fun deleteDocument(docId: Long) {
        viewModelScope.launch {
            repository.deleteDocument(docId)
            val top = _backStack.value.lastOrNull()
            if ((top is AppDestination.Curator && top.documentId == docId) ||
                (top is AppDestination.ExportStudio && top.documentId == docId)
            ) {
                _backStack.value = listOf(AppDestination.Root)
            }
            _snackbarEvents.tryEmit("Removed document from library")
        }
    }

    // Curator mutations
    fun updateDocumentMetadata(docId: Long, title: String, notebookName: String, category: DocumentCategory) {
        viewModelScope.launch {
            repository.updateDocumentMetadata(docId, title, notebookName, category)
        }
    }

    fun toggleBlock(docId: Long, block: ContentBlock) {
        viewModelScope.launch {
            repository.toggleBlockSelection(docId, block)
        }
    }

    fun selectAllBlocks(docId: Long) {
        viewModelScope.launch {
            repository.applyBlockSelectionFilter(docId) { true }
        }
    }

    fun selectAssistantOnly(docId: Long) {
        viewModelScope.launch {
            repository.applyBlockSelectionFilter(docId) {
                it.role == BlockRole.ASSISTANT || it.role == BlockRole.HEADING
            }
        }
    }

    fun selectPromptsOnly(docId: Long) {
        viewModelScope.launch {
            repository.applyBlockSelectionFilter(docId) { it.role == BlockRole.USER }
        }
    }

    fun clearBlockSelection(docId: Long) {
        viewModelScope.launch {
            repository.applyBlockSelectionFilter(docId) { false }
        }
    }

    fun editBlock(docId: Long, block: ContentBlock, role: BlockRole, text: String, citationsRaw: String) {
        val citations = citationsRaw.split(",", " ")
            .map { it.replace("[", "").replace("]", "").trim() }
            .filter { it.isNotEmpty() }
            .distinct()
        viewModelScope.launch {
            repository.updateBlockContent(docId, block, role, text.trim(), citations)
        }
    }

    fun moveBlockUp(docId: Long, index: Int) {
        if (index <= 0) return
        viewModelScope.launch {
            repository.moveBlock(docId, index, index - 1)
        }
    }

    fun moveBlockDown(docId: Long, index: Int, size: Int) {
        if (index >= size - 1) return
        viewModelScope.launch {
            repository.moveBlock(docId, index, index + 1)
        }
    }

    fun deleteBlock(docId: Long, blockId: Long) {
        viewModelScope.launch {
            repository.deleteBlock(docId, blockId)
        }
    }

    fun addBlock(docId: Long, role: BlockRole, text: String) {
        if (text.isBlank()) return
        viewModelScope.launch {
            val cites = NotebookLmParser.extractCitations(text)
            repository.addBlock(docId, role, text.trim(), cites)
            _snackbarEvents.tryEmit("Added ${role.label.lowercase()} block")
        }
    }

    // Export studio configuration & rendering
    fun updateExportConfig(documentId: Long, transform: (ExportConfig) -> ExportConfig) {
        val updated = transform(_studioState.value.config)
        _studioState.value = _studioState.value.copy(config = updated)
        schedulePreviewRefresh(documentId)
    }

    fun schedulePreviewRefresh(documentId: Long) {
        previewJob?.cancel()
        previewJob = viewModelScope.launch {
            _studioState.value = _studioState.value.copy(isRenderingPreview = true)
            delay(140)
            val doc = repository.getDocument(documentId) ?: run {
                _studioState.value = _studioState.value.copy(isRenderingPreview = false)
                return@launch
            }
            val selected = repository.getBlocks(documentId).filter { it.isSelected }
            val bitmaps = exportManager.generatePreviews(doc, selected, _studioState.value.config)
            val oldBitmaps = _studioState.value.previewBitmaps
            _studioState.value = _studioState.value.copy(
                previewBitmaps = bitmaps,
                isRenderingPreview = false
            )
            // Keep old bitmaps around briefly for safe Compose GC instead of instant recycle
            oldBitmaps.forEach { /* GC safely */ }
        }
    }

    fun executeExport(documentId: Long) {
        val config = _studioState.value.config
        if (_studioState.value.isExporting) return
        _studioState.value = _studioState.value.copy(isExporting = true, lastOutcome = null)
        viewModelScope.launch {
            val doc = repository.getDocument(documentId)
            val selected = repository.getBlocks(documentId).filter { it.isSelected }
            if (doc == null || selected.isEmpty()) {
                _studioState.value = _studioState.value.copy(isExporting = false)
                _snackbarEvents.tryEmit("Select at least one message or block to export")
                return@launch
            }

            val outcome = when (config.target) {
                ExportStudioTarget.SAMSUNG_NOTES ->
                    exportManager.prepareSamsungNotesTransfer(doc, selected, config)
                ExportStudioTarget.PDF ->
                    exportManager.savePdf(doc, selected, config)
                ExportStudioTarget.IMAGE ->
                    exportManager.saveImages(doc, selected, config)
            }

            if (outcome.success) {
                repository.logExport(
                    documentId = doc.id,
                    documentTitle = doc.title,
                    format = outcome.format,
                    destination = outcome.destination,
                    pageCount = outcome.pageCount,
                    fileName = outcome.fileName,
                    contentUriString = outcome.primaryUri?.toString(),
                    stylePreset = config.stylePreset
                )
                if (config.target == ExportStudioTarget.SAMSUNG_NOTES) {
                    exportManager.launchShareIntent(
                        outcome = outcome,
                        title = doc.title,
                        targetSamsungDirectly = true
                    )
                }
            }

            _studioState.value = _studioState.value.copy(
                isExporting = false,
                lastOutcome = outcome
            )
            _snackbarEvents.tryEmit(outcome.message)
        }
    }

    fun dismissExportOutcome() {
        _studioState.value = _studioState.value.copy(lastOutcome = null)
    }

    fun openExportOutcome(outcome: ExportOutcome) {
        val uri = outcome.primaryUri?.toString() ?: return
        if (!exportManager.openUri(uri, outcome.mimeType)) {
            _snackbarEvents.tryEmit("No app found to open ${outcome.mimeType}")
        }
    }

    fun shareExportOutcome(outcome: ExportOutcome, title: String, targetSamsung: Boolean) {
        if (!exportManager.launchShareIntent(outcome, title, targetSamsung)) {
            _snackbarEvents.tryEmit("Unable to open share sheet")
        }
    }

    fun openSavedRecord(record: ExportRecord) {
        val uri = record.contentUriString
        if (uri.isNullOrBlank()) {
            _snackbarEvents.tryEmit("Text transfer was sent directly — re-export to share again")
            return
        }
        val mime = if (record.format.name.contains("PDF")) "application/pdf" else "image/png"
        if (!exportManager.openUri(uri, mime)) {
            _snackbarEvents.tryEmit("No viewer found — use Share instead")
        }
    }

    fun shareSavedRecord(record: ExportRecord, targetSamsung: Boolean) {
        val uri = record.contentUriString
        if (uri.isNullOrBlank()) {
            _snackbarEvents.tryEmit("Open the source document to send text again")
            return
        }
        val mime = if (record.format.name.contains("PDF")) "application/pdf" else "image/png"
        if (!exportManager.shareUri(uri, mime, record.documentTitle, targetSamsung)) {
            _snackbarEvents.tryEmit("Unable to launch share sheet")
        }
    }

    fun deleteExportRecord(recordId: Long) {
        viewModelScope.launch {
            repository.deleteExportRecord(recordId)
            _snackbarEvents.tryEmit("Removed export history item")
        }
    }

    // Preferences
    fun setThemeMode(mode: ThemeMode) = preferencesRepository.updateThemeMode(mode)
    fun setDefaultStylePreset(preset: PaperStylePreset) = preferencesRepository.updateDefaultStylePreset(preset)
    fun setDefaultPdfPageSize(size: PdfPageSize) = preferencesRepository.updateDefaultPdfPageSize(size)
    fun setDefaultSamsungMode(mode: SamsungTransferMode) = preferencesRepository.updateDefaultSamsungMode(mode)
    fun setDefaultIncludeFooter(include: Boolean) = preferencesRepository.updateDefaultIncludeFooter(include)

    fun notifyMessage(msg: String) {
        _snackbarEvents.tryEmit(msg)
    }
}
