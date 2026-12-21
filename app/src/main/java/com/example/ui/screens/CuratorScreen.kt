package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.ArrowForward
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.ArrowDownward
import androidx.compose.material.icons.outlined.ArrowUpward
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.BlockRole
import com.example.data.ContentBlock
import com.example.data.DocumentCategory
import com.example.data.NotebookDocument
import com.example.ui.components.CategoryPill
import com.example.ui.components.CitationBadge
import com.example.ui.components.RichBlockBody
import com.example.ui.components.shortLabel
import com.example.ui.theme.AmberReport
import com.example.ui.theme.AmberReportDark
import com.example.ui.theme.CobaltAccent
import com.example.ui.theme.CobaltBright
import com.example.ui.theme.SageNote
import com.example.ui.theme.SageNoteDark

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CuratorScreen(
    document: NotebookDocument?,
    blocks: List<ContentBlock>,
    isDark: Boolean,
    onBack: () -> Unit,
    onUpdateMetadata: (title: String, notebookName: String, category: DocumentCategory) -> Unit,
    onToggleBlock: (ContentBlock) -> Unit,
    onSelectAll: () -> Unit,
    onSelectResponsesOnly: () -> Unit,
    onSelectPromptsOnly: () -> Unit,
    onClearAll: () -> Unit,
    onEditBlock: (block: ContentBlock, role: BlockRole, text: String, citationsRaw: String) -> Unit,
    onMoveUp: (Int) -> Unit,
    onMoveDown: (Int, Int) -> Unit,
    onDeleteBlock: (Long) -> Unit,
    onAddBlock: (role: BlockRole, text: String) -> Unit,
    onProceedToExport: () -> Unit,
    modifier: Modifier = Modifier
) {
    BackHandler(onBack = onBack)

    var editingBlock by remember { mutableStateOf<ContentBlock?>(null) }
    var showAddBlockSheet by remember { mutableStateOf(false) }
    var showEditMetadataDialog by remember { mutableStateOf(false) }

    val selectedCount = blocks.count { it.isSelected }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        TopAppBar(
            title = {
                Column {
                    Text(
                        text = document?.title ?: "Select Messages",
                        style = MaterialTheme.typography.titleMedium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "$selectedCount of ${blocks.size} selected",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1
                    )
                }
            },
            navigationIcon = {
                IconButton(
                    onClick = onBack,
                    modifier = Modifier.testTag("curator_back_button")
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Outlined.ArrowBack,
                        contentDescription = stringResource(R.string.cd_back)
                    )
                }
            },
            actions = {
                if (document != null) {
                    IconButton(
                        onClick = { showEditMetadataDialog = true },
                        modifier = Modifier.testTag("curator_edit_metadata_button")
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Edit,
                            contentDescription = "Edit title and metadata"
                        )
                    }
                }
                IconButton(
                    onClick = { showAddBlockSheet = true },
                    modifier = Modifier.testTag("curator_add_block_button")
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Add,
                        contentDescription = stringResource(R.string.cd_add_block)
                    )
                }
            },
            colors = TopAppBarDefaults.topAppBarColors(
                containerColor = MaterialTheme.colorScheme.background
            ),
            windowInsets = WindowInsets(0, 0, 0, 0)
        )

        Column(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .widthIn(max = 760.dp)
                .align(Alignment.CenterHorizontally)
                .padding(horizontal = 16.dp)
        ) {
            if (document != null) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    CategoryPill(category = document.category, isDark = isDark)
                    if (document.notebookName.isNotBlank()) {
                        Text(
                            text = document.notebookName,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                Spacer(modifier = Modifier.height(10.dp))
            }

            // Smart selection pills
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                FilterChip(
                    selected = blocks.isNotEmpty() && selectedCount == blocks.size,
                    onClick = onSelectAll,
                    label = { Text("All (${blocks.size})", maxLines = 1, softWrap = false) },
                    modifier = Modifier.testTag("curator_select_all")
                )
                FilterChip(
                    selected = false,
                    onClick = onSelectResponsesOnly,
                    label = { Text("Responses", maxLines = 1, softWrap = false) },
                    modifier = Modifier.testTag("curator_select_responses")
                )
                FilterChip(
                    selected = false,
                    onClick = onSelectPromptsOnly,
                    label = { Text("Prompts", maxLines = 1, softWrap = false) },
                    modifier = Modifier.testTag("curator_select_prompts")
                )
                FilterChip(
                    selected = selectedCount == 0 && blocks.isNotEmpty(),
                    onClick = onClearAll,
                    label = { Text("Clear", maxLines = 1, softWrap = false) },
                    modifier = Modifier.testTag("curator_clear_all")
                )
            }

            Spacer(modifier = Modifier.height(10.dp))

            LazyColumn(
                modifier = Modifier.weight(1f),
                contentPadding = PaddingValues(bottom = 20.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                itemsIndexed(blocks, key = { _, b -> b.id }) { index, block ->
                    CuratorBlockCard(
                        block = block,
                        index = index,
                        total = blocks.size,
                        isDark = isDark,
                        onToggle = { onToggleBlock(block) },
                        onEdit = { editingBlock = block },
                        onMoveUp = { onMoveUp(index) },
                        onMoveDown = { onMoveDown(index, blocks.size) },
                        onDelete = { onDeleteBlock(block.id) }
                    )
                }
            }
        }

        // Sticky export CTA bar
        Surface(
            color = MaterialTheme.colorScheme.surfaceContainerLow,
            tonalElevation = 4.dp,
            shadowElevation = 6.dp,
            modifier = Modifier.fillMaxWidth()
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .windowInsetsPadding(WindowInsets.navigationBars)
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                contentAlignment = Alignment.Center
            ) {
                Button(
                    onClick = onProceedToExport,
                    enabled = selectedCount > 0,
                    shape = RoundedCornerShape(14.dp),
                    contentPadding = PaddingValues(vertical = 15.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .widthIn(max = 720.dp)
                        .testTag("proceed_to_export_button")
                ) {
                    Text(
                        text = if (selectedCount > 0) {
                            "Export Selected ($selectedCount)"
                        } else {
                            "Select at least 1 item"
                        },
                        style = MaterialTheme.typography.labelLarge
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Icon(
                        imageVector = Icons.AutoMirrored.Outlined.ArrowForward,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
        }
    }

    editingBlock?.let { block ->
        BlockEditorSheet(
            initialRole = block.role,
            initialText = block.text,
            initialCitations = block.citations.joinToString(", "),
            sheetTitle = "Edit Block",
            onDismiss = { editingBlock = null },
            onSave = { role, text, citations ->
                onEditBlock(block, role, text, citations)
                editingBlock = null
            }
        )
    }

    if (showAddBlockSheet) {
        BlockEditorSheet(
            initialRole = BlockRole.NOTE,
            initialText = "",
            initialCitations = "",
            sheetTitle = "Add Custom Block",
            onDismiss = { showAddBlockSheet = false },
            onSave = { role, text, _ ->
                onAddBlock(role, text)
                showAddBlockSheet = false
            }
        )
    }

    if (showEditMetadataDialog && document != null) {
        MetadataEditDialog(
            document = document,
            onDismiss = { showEditMetadataDialog = false },
            onSave = { title, notebook, category ->
                onUpdateMetadata(title, notebook, category)
                showEditMetadataDialog = false
            }
        )
    }
}

@Composable
private fun CuratorBlockCard(
    block: ContentBlock,
    index: Int,
    total: Int,
    isDark: Boolean,
    onToggle: () -> Unit,
    onEdit: () -> Unit,
    onMoveUp: () -> Unit,
    onMoveDown: () -> Unit,
    onDelete: () -> Unit
) {
    val stripeColor = when (block.role) {
        BlockRole.USER -> if (isDark) CobaltBright else CobaltAccent
        BlockRole.ASSISTANT -> MaterialTheme.colorScheme.primary
        BlockRole.HEADING -> if (isDark) AmberReportDark else AmberReport
        BlockRole.QUOTE -> if (isDark) AmberReportDark else AmberReport
        BlockRole.TABLE -> if (isDark) CobaltBright else CobaltAccent
        BlockRole.FORMULA -> MaterialTheme.colorScheme.tertiary
        BlockRole.LIST, BlockRole.NOTE -> if (isDark) SageNoteDark else SageNote
    }

    val containerColor = if (block.isSelected) {
        MaterialTheme.colorScheme.surfaceContainerLowest
    } else {
        MaterialTheme.colorScheme.surfaceContainer.copy(alpha = 0.65f)
    }

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onToggle)
            .testTag("curator_block_${block.id}"),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = containerColor),
        border = BorderStroke(
            width = if (block.isSelected) 1.2.dp else 0.7.dp,
            color = if (block.isSelected) stripeColor.copy(alpha = 0.5f) else MaterialTheme.colorScheme.outlineVariant
        ),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp)
    ) {
        Column(modifier = Modifier.padding(start = 6.dp, end = 6.dp, top = 8.dp, bottom = 4.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Checkbox(
                    checked = block.isSelected,
                    onCheckedChange = { onToggle() },
                    modifier = Modifier.testTag("curator_checkbox_${block.id}")
                )
                Surface(
                    color = stripeColor.copy(alpha = 0.14f),
                    shape = RoundedCornerShape(6.dp)
                ) {
                    Text(
                        text = block.role.shortLabel().uppercase(),
                        style = MaterialTheme.typography.labelSmall,
                        color = stripeColor,
                        modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp),
                        maxLines = 1,
                        softWrap = false
                    )
                }
                if (!block.timestampLabel.isNullOrBlank()) {
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = block.timestampLabel,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1
                    )
                }
                Spacer(modifier = Modifier.weight(1f))
                IconButton(onClick = onEdit) {
                    Icon(
                        imageVector = Icons.Outlined.Edit,
                        contentDescription = stringResource(R.string.cd_edit),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }

            RichBlockBody(
                role = block.role,
                text = block.text,
                textColor = if (block.isSelected) {
                    MaterialTheme.colorScheme.onSurface
                } else {
                    MaterialTheme.colorScheme.onSurfaceVariant
                },
                accentColor = stripeColor,
                modifier = Modifier.padding(start = 14.dp, end = 12.dp, bottom = 6.dp)
            )

            if (block.citations.isNotEmpty()) {
                Row(
                    modifier = Modifier
                        .padding(start = 14.dp, end = 12.dp, bottom = 6.dp)
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    block.citations.forEach { cite ->
                        CitationBadge(label = cite)
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End,
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(
                    onClick = onMoveUp,
                    enabled = index > 0
                ) {
                    Icon(
                        imageVector = Icons.Outlined.ArrowUpward,
                        contentDescription = stringResource(R.string.cd_move_up),
                        modifier = Modifier.size(18.dp)
                    )
                }
                IconButton(
                    onClick = onMoveDown,
                    enabled = index < total - 1
                ) {
                    Icon(
                        imageVector = Icons.Outlined.ArrowDownward,
                        contentDescription = stringResource(R.string.cd_move_down),
                        modifier = Modifier.size(18.dp)
                    )
                }
                IconButton(onClick = onDelete) {
                    Icon(
                        imageVector = Icons.Outlined.DeleteOutline,
                        contentDescription = stringResource(R.string.cd_delete),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun BlockEditorSheet(
    initialRole: BlockRole,
    initialText: String,
    initialCitations: String,
    sheetTitle: String,
    onDismiss: () -> Unit,
    onSave: (BlockRole, String, String) -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var role by remember { mutableStateOf(initialRole) }
    var text by remember { mutableStateOf(initialText) }
    var citations by remember { mutableStateOf(initialCitations) }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp)
        ) {
            Text(
                text = sheetTitle,
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.onSurface
            )
            Spacer(modifier = Modifier.height(12.dp))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                BlockRole.entries.forEach { entry ->
                    FilterChip(
                        selected = role == entry,
                        onClick = { role = entry },
                        label = { Text(entry.shortLabel(), maxLines = 1, softWrap = false) }
                    )
                }
            }
            Spacer(modifier = Modifier.height(10.dp))
            OutlinedTextField(
                value = text,
                onValueChange = { text = it },
                label = { Text("Content") },
                minLines = 5,
                maxLines = 10,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth()
            )
            Spacer(modifier = Modifier.height(10.dp))
            OutlinedTextField(
                value = citations,
                onValueChange = { citations = it },
                label = { Text("Citations (comma separated, e.g. 1, 3)") },
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth()
            )
            Spacer(modifier = Modifier.height(16.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End
            ) {
                TextButton(onClick = onDismiss) { Text("Cancel") }
                Spacer(modifier = Modifier.width(8.dp))
                Button(
                    onClick = { onSave(role, text, citations) },
                    enabled = text.isNotBlank()
                ) {
                    Text("Save")
                }
            }
        }
    }
}

@Composable
private fun MetadataEditDialog(
    document: NotebookDocument,
    onDismiss: () -> Unit,
    onSave: (String, String, DocumentCategory) -> Unit
) {
    var title by remember { mutableStateOf(document.title) }
    var notebook by remember { mutableStateOf(document.notebookName) }
    var category by remember { mutableStateOf(document.category) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Edit Document Details") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it },
                    label = { Text("Title") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = notebook,
                    onValueChange = { notebook = it },
                    label = { Text("Notebook name") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    DocumentCategory.entries.forEach { cat ->
                        FilterChip(
                            selected = category == cat,
                            onClick = { category = cat },
                            label = { Text(cat.label, maxLines = 1, softWrap = false) }
                        )
                    }
                }
            }
        },
        confirmButton = {
            Button(onClick = { onSave(title, notebook, category) }) {
                Text("Save")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}
