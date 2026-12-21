package com.example

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AddCircle
import androidx.compose.material.icons.filled.Bookmarks
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.AddCircleOutline
import androidx.compose.material.icons.outlined.Bookmarks
import androidx.compose.material.icons.outlined.History
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.ThemeMode
import com.example.ui.AppDestination
import com.example.ui.AppTab
import com.example.ui.MainViewModel
import com.example.ui.screens.CuratorScreen
import com.example.ui.screens.ExportStudioScreen
import com.example.ui.screens.ExportsHistoryScreen
import com.example.ui.screens.ImportScreen
import com.example.ui.screens.LibraryScreen
import com.example.ui.screens.SettingsSheet
import com.example.ui.screens.WebCaptureScreen
import com.example.ui.theme.NoteBridgeTheme

class MainActivity : ComponentActivity() {

    private val viewModel: MainViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        if (savedInstanceState == null) {
            handleIncomingIntent(intent)
        }
        setContent {
            val prefs by viewModel.preferences.collectAsStateWithLifecycle()
            val isDark = when (prefs.themeMode) {
                ThemeMode.SYSTEM -> isSystemInDarkTheme()
                ThemeMode.LIGHT -> false
                ThemeMode.DARK -> true
            }
            NoteBridgeTheme(darkTheme = isDark) {
                NoteBridgeApp(viewModel = viewModel, isDark = isDark)
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handleIncomingIntent(intent)
    }

    private fun handleIncomingIntent(intent: Intent?) {
        if (intent == null) return
        when (intent.action) {
            Intent.ACTION_SEND -> {
                val text = intent.getStringExtra(Intent.EXTRA_TEXT)
                    ?: intent.getStringExtra(Intent.EXTRA_HTML_TEXT)
                    ?: return
                val subject = intent.getStringExtra(Intent.EXTRA_SUBJECT)
                if (text.isNotBlank()) {
                    viewModel.ingestIncomingShare(text, subject)
                }
            }
            Intent.ACTION_SEND_MULTIPLE -> {
                val text = intent.getStringExtra(Intent.EXTRA_TEXT)
                if (!text.isNullOrBlank()) {
                    viewModel.ingestIncomingShare(text, intent.getStringExtra(Intent.EXTRA_SUBJECT))
                }
            }
        }
    }
}

@Composable
private fun NoteBridgeApp(
    viewModel: MainViewModel,
    isDark: Boolean
) {
    val selectedTab by viewModel.selectedTab.collectAsStateWithLifecycle()
    val backStack by viewModel.backStack.collectAsStateWithLifecycle()
    val allDocuments by viewModel.allDocuments.collectAsStateWithLifecycle()
    val filteredDocuments by viewModel.filteredDocuments.collectAsStateWithLifecycle()
    val exports by viewModel.filteredExports.collectAsStateWithLifecycle()
    val exportsCount by viewModel.allExportsCount.collectAsStateWithLifecycle()
    val searchQuery by viewModel.searchQuery.collectAsStateWithLifecycle()
    val categoryFilter by viewModel.categoryFilter.collectAsStateWithLifecycle()
    val exportsFilter by viewModel.exportsFilter.collectAsStateWithLifecycle()
    val importDraft by viewModel.importDraft.collectAsStateWithLifecycle()
    val activeDocument by viewModel.activeDocument.collectAsStateWithLifecycle()
    val activeBlocks by viewModel.activeBlocks.collectAsStateWithLifecycle()
    val studioState by viewModel.studioState.collectAsStateWithLifecycle()
    val samsungInstalled by viewModel.samsungInstalled.collectAsStateWithLifecycle()
    val showSettings by viewModel.showSettingsSheet.collectAsStateWithLifecycle()
    val preferences by viewModel.preferences.collectAsStateWithLifecycle()

    val snackbarHostState = remember { SnackbarHostState() }
    LaunchedEffect(Unit) {
        viewModel.snackbarEvents.collect { msg ->
            snackbarHostState.showSnackbar(msg)
        }
    }

    val currentDestination = backStack.lastOrNull() ?: AppDestination.Root

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val useRail = maxWidth >= 840.dp

        when (currentDestination) {
            is AppDestination.WebCapture -> {
                Scaffold(
                    snackbarHost = { SnackbarHost(snackbarHostState) },
                    contentWindowInsets = WindowInsets.safeDrawing
                ) { padding ->
                    WebCaptureScreen(
                        initialUrl = currentDestination.url,
                        onBack = { viewModel.popBack() },
                        onCaptured = { payload -> viewModel.ingestCapturedPage(payload) },
                        onPasteInstead = {
                            viewModel.popBack()
                            viewModel.selectTab(AppTab.IMPORT)
                            viewModel.pasteFromClipboard()
                        },
                        onNotify = { viewModel.notifyMessage(it) },
                        modifier = Modifier.padding(top = padding.calculateTopPadding())
                    )
                }
            }

            is AppDestination.Curator -> {
                Scaffold(
                    snackbarHost = { SnackbarHost(snackbarHostState) },
                    contentWindowInsets = WindowInsets.safeDrawing
                ) { padding ->
                    CuratorScreen(
                        document = activeDocument,
                        blocks = activeBlocks,
                        isDark = isDark,
                        onBack = { viewModel.popBack() },
                        onUpdateMetadata = { title, notebook, category ->
                            viewModel.updateDocumentMetadata(currentDestination.documentId, title, notebook, category)
                        },
                        onToggleBlock = { block -> viewModel.toggleBlock(currentDestination.documentId, block) },
                        onSelectAll = { viewModel.selectAllBlocks(currentDestination.documentId) },
                        onSelectResponsesOnly = { viewModel.selectAssistantOnly(currentDestination.documentId) },
                        onSelectPromptsOnly = { viewModel.selectPromptsOnly(currentDestination.documentId) },
                        onClearAll = { viewModel.clearBlockSelection(currentDestination.documentId) },
                        onEditBlock = { block, role, text, cites ->
                            viewModel.editBlock(currentDestination.documentId, block, role, text, cites)
                        },
                        onMoveUp = { idx -> viewModel.moveBlockUp(currentDestination.documentId, idx) },
                        onMoveDown = { idx, total -> viewModel.moveBlockDown(currentDestination.documentId, idx, total) },
                        onDeleteBlock = { blockId -> viewModel.deleteBlock(currentDestination.documentId, blockId) },
                        onAddBlock = { role, text -> viewModel.addBlock(currentDestination.documentId, role, text) },
                        onProceedToExport = { viewModel.navigateToExportStudio(currentDestination.documentId) },
                        modifier = Modifier.padding(top = padding.calculateTopPadding())
                    )
                }
            }

            is AppDestination.ExportStudio -> {
                Scaffold(
                    snackbarHost = { SnackbarHost(snackbarHostState) },
                    contentWindowInsets = WindowInsets.safeDrawing
                ) { padding ->
                    ExportStudioScreen(
                        document = activeDocument,
                        selectedCount = activeBlocks.count { it.isSelected },
                        state = studioState,
                        isDark = isDark,
                        onBack = { viewModel.popBack() },
                        onConfigChange = { transform ->
                            viewModel.updateExportConfig(currentDestination.documentId, transform)
                        },
                        onExportClick = { viewModel.executeExport(currentDestination.documentId) },
                        onDismissOutcome = { viewModel.dismissExportOutcome() },
                        onOpenOutcome = { viewModel.openExportOutcome(it) },
                        onShareOutcome = { outcome, targetSamsung ->
                            viewModel.shareExportOutcome(
                                outcome = outcome,
                                title = activeDocument?.title ?: "NoteBridge Export",
                                targetSamsung = targetSamsung
                            )
                        },
                        modifier = Modifier.padding(top = padding.calculateTopPadding())
                    )
                }
            }

            AppDestination.Root -> {
                Scaffold(
                    snackbarHost = { SnackbarHost(snackbarHostState) },
                    contentWindowInsets = WindowInsets.safeDrawing,
                    floatingActionButton = {
                        if (selectedTab == AppTab.LIBRARY && allDocuments.isNotEmpty()) {
                            FloatingActionButton(
                                onClick = { viewModel.selectTab(AppTab.IMPORT) },
                                containerColor = MaterialTheme.colorScheme.primary,
                                contentColor = MaterialTheme.colorScheme.onPrimary,
                                modifier = Modifier.testTag("library_fab_import")
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.Add,
                                    contentDescription = "New Import"
                                )
                            }
                        }
                    },
                    bottomBar = {
                        if (!useRail) {
                            NavigationBar(
                                containerColor = MaterialTheme.colorScheme.surfaceContainerLow
                            ) {
                                AppTab.entries.forEach { tab ->
                                    val selected = selectedTab == tab
                                    NavigationBarItem(
                                        selected = selected,
                                        onClick = { viewModel.selectTab(tab) },
                                        icon = {
                                            Icon(
                                                imageVector = tabIcon(tab, selected),
                                                contentDescription = tab.label
                                            )
                                        },
                                        label = { Text(tab.label, maxLines = 1, softWrap = false) },
                                        modifier = Modifier.testTag("nav_${tab.name.lowercase()}")
                                    )
                                }
                            }
                        }
                    }
                ) { innerPadding ->
                    Row(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(innerPadding)
                    ) {
                        if (useRail) {
                            NavigationRail(
                                containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                                windowInsets = WindowInsets(0, 0, 0, 0)
                            ) {
                                AppTab.entries.forEach { tab ->
                                    val selected = selectedTab == tab
                                    NavigationRailItem(
                                        selected = selected,
                                        onClick = { viewModel.selectTab(tab) },
                                        icon = {
                                            Icon(
                                                imageVector = tabIcon(tab, selected),
                                                contentDescription = tab.label
                                            )
                                        },
                                        label = { Text(tab.label, maxLines = 1, softWrap = false) },
                                        modifier = Modifier.testTag("rail_${tab.name.lowercase()}")
                                    )
                                }
                            }
                        }

                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxSize(),
                            contentAlignment = Alignment.TopCenter
                        ) {
                            when (selectedTab) {
                                AppTab.LIBRARY -> LibraryScreen(
                                    allDocuments = allDocuments,
                                    filteredDocuments = filteredDocuments,
                                    exportsCount = exportsCount,
                                    searchQuery = searchQuery,
                                    selectedCategory = categoryFilter,
                                    samsungInstalled = samsungInstalled,
                                    isDark = isDark,
                                    onSearchChange = { viewModel.updateSearchQuery(it) },
                                    onCategorySelect = { viewModel.updateCategoryFilter(it) },
                                    onOpenDocument = { viewModel.navigateToCurator(it) },
                                    onExportDocument = { viewModel.navigateToExportStudio(it) },
                                    onTogglePin = { viewModel.togglePin(it) },
                                    onDeleteDocument = { viewModel.deleteDocument(it) },
                                    onGoToImport = { viewModel.selectTab(AppTab.IMPORT) },
                                    onPasteAndImport = {
                                        viewModel.selectTab(AppTab.IMPORT)
                                        viewModel.pasteFromClipboard()
                                    },
                                    onOpenSettings = { viewModel.setShowSettingsSheet(true) }
                                )

                                AppTab.IMPORT -> ImportScreen(
                                    draft = importDraft,
                                    onUrlChange = { viewModel.updateImportUrl(it) },
                                    onPasteLink = { viewModel.pasteLinkFromClipboard() },
                                    onOpenWebCapture = { viewModel.openWebCapture() },
                                    onRawTextChange = { viewModel.updateImportRawText(it) },
                                    onTitleChange = { viewModel.updateImportTitle(it) },
                                    onNotebookNameChange = { viewModel.updateImportNotebookName(it) },
                                    onPreferredCategoryChange = { viewModel.updateImportPreferredCategory(it) },
                                    onPasteClipboard = { viewModel.pasteFromClipboard() },
                                    onImportFile = { name, content -> viewModel.importFileText(name, content) },
                                    onInsertExample = { viewModel.insertExampleFormat() },
                                    onClear = { viewModel.clearImportDraft() },
                                    onParseAndContinue = { viewModel.parseAndSaveDraft() },
                                    onNotify = { viewModel.notifyMessage(it) }
                                )

                                AppTab.EXPORTS -> ExportsHistoryScreen(
                                    exports = exports,
                                    filter = exportsFilter,
                                    isDark = isDark,
                                    onFilterChange = { viewModel.updateExportsFilter(it) },
                                    onOpenRecord = { viewModel.openSavedRecord(it) },
                                    onShareRecord = { record, targetSamsung ->
                                        viewModel.shareSavedRecord(record, targetSamsung)
                                    },
                                    onDeleteRecord = { viewModel.deleteExportRecord(it) },
                                    onOpenSettings = { viewModel.setShowSettingsSheet(true) }
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    if (showSettings) {
        SettingsSheet(
            preferences = preferences,
            samsungInstalled = samsungInstalled,
            isDark = isDark,
            onDismiss = { viewModel.setShowSettingsSheet(false) },
            onThemeModeChange = { viewModel.setThemeMode(it) },
            onDefaultStyleChange = { viewModel.setDefaultStylePreset(it) },
            onDefaultPdfSizeChange = { viewModel.setDefaultPdfPageSize(it) },
            onDefaultSamsungModeChange = { viewModel.setDefaultSamsungMode(it) },
            onDefaultFooterChange = { viewModel.setDefaultIncludeFooter(it) }
        )
    }
}

private fun tabIcon(tab: AppTab, selected: Boolean) = when (tab) {
    AppTab.LIBRARY -> if (selected) Icons.Filled.Bookmarks else Icons.Outlined.Bookmarks
    AppTab.IMPORT -> if (selected) Icons.Filled.AddCircle else Icons.Outlined.AddCircleOutline
    AppTab.EXPORTS -> if (selected) Icons.Filled.History else Icons.Outlined.History
}
