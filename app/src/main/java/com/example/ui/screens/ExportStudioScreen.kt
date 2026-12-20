package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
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
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.Image
import androidx.compose.material.icons.outlined.OpenInNew
import androidx.compose.material.icons.outlined.PictureAsPdf
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.outlined.StickyNote2
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.ExportConfig
import com.example.data.ExportStudioTarget
import com.example.data.NotebookDocument
import com.example.data.PaperStylePreset
import com.example.data.PdfPageSize
import com.example.data.PngLayoutMode
import com.example.data.SamsungTransferMode
import com.example.export.ExportOutcome
import com.example.ui.ExportStudioState
import com.example.ui.components.SamsungStatusChip
import com.example.ui.theme.SageNote
import com.example.ui.theme.SageNoteDark

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ExportStudioScreen(
    document: NotebookDocument?,
    selectedCount: Int,
    state: ExportStudioState,
    isDark: Boolean,
    onBack: () -> Unit,
    onConfigChange: ((ExportConfig) -> ExportConfig) -> Unit,
    onExportClick: () -> Unit,
    onDismissOutcome: () -> Unit,
    onOpenOutcome: (ExportOutcome) -> Unit,
    onShareOutcome: (ExportOutcome, Boolean) -> Unit,
    modifier: Modifier = Modifier
) {
    BackHandler(onBack = onBack)

    val config = state.config

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        TopAppBar(
            title = {
                Column {
                    Text(
                        text = "Export Studio",
                        style = MaterialTheme.typography.titleMedium,
                        maxLines = 1
                    )
                    Text(
                        text = "${document?.title ?: "Document"} • $selectedCount items",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            },
            navigationIcon = {
                IconButton(
                    onClick = onBack,
                    modifier = Modifier.testTag("export_studio_back_button")
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Outlined.ArrowBack,
                        contentDescription = stringResource(R.string.cd_back)
                    )
                }
            },
            actions = {
                SamsungStatusChip(
                    installed = state.samsungNotesInstalled,
                    isDark = isDark,
                    modifier = Modifier.padding(end = 10.dp)
                )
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
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp)
        ) {
            // Live Rendered Preview Carousel
            Surface(
                modifier = Modifier.fillMaxWidth(),
                color = MaterialTheme.colorScheme.surfaceContainer,
                shape = RoundedCornerShape(22.dp),
                border = BorderStroke(0.5.dp, MaterialTheme.colorScheme.outlineVariant)
            ) {
                Column(
                    modifier = Modifier.padding(vertical = 16.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    if (state.previewBitmaps.isEmpty() && state.isRenderingPreview) {
                        Box(
                            modifier = Modifier
                                .height(290.dp)
                                .fillMaxWidth(),
                            contentAlignment = Alignment.Center
                        ) {
                            CircularProgressIndicator(modifier = Modifier.size(28.dp))
                        }
                    } else if (state.previewBitmaps.isNotEmpty()) {
                        val pagerState = rememberPagerState(pageCount = { state.previewBitmaps.size })
                        HorizontalPager(
                            state = pagerState,
                            contentPadding = PaddingValues(horizontal = 56.dp),
                            pageSpacing = 14.dp,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(300.dp)
                        ) { page ->
                            val bitmap = state.previewBitmaps[page]
                            val imageBitmap = remember(bitmap) { bitmap.asImageBitmap() }
                            Box(
                                modifier = Modifier
                                    .fillMaxSize(),
                                contentAlignment = Alignment.Center
                            ) {
                                Image(
                                    bitmap = imageBitmap,
                                    contentDescription = "Rendered preview page ${page + 1}",
                                    contentScale = ContentScale.Fit,
                                    modifier = Modifier
                                        .aspectRatio(
                                            if (config.pdfPageSize == PdfPageSize.LETTER) 0.772f else 0.707f
                                        )
                                        .shadow(8.dp, RoundedCornerShape(8.dp))
                                        .clip(RoundedCornerShape(8.dp))
                                        .background(Color.White)
                                )
                            }
                        }
                        Spacer(modifier = Modifier.height(10.dp))
                        Surface(
                            color = MaterialTheme.colorScheme.surfaceContainerLowest,
                            shape = CircleShape,
                            border = BorderStroke(0.5.dp, MaterialTheme.colorScheme.outlineVariant)
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                if (state.isRenderingPreview) {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(12.dp),
                                        strokeWidth = 1.5.dp
                                    )
                                }
                                Text(
                                    text = "Page ${pagerState.currentPage + 1} of ${state.previewBitmaps.size}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    } else {
                        Box(
                            modifier = Modifier
                                .height(220.dp)
                                .fillMaxWidth(),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = "Preview updates automatically",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(18.dp))

            // Destination Selector
            Text(
                text = "Destination",
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurface
            )
            Spacer(modifier = Modifier.height(8.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                ExportStudioTarget.entries.forEach { target ->
                    val selected = config.target == target
                    val icon = when (target) {
                        ExportStudioTarget.SAMSUNG_NOTES -> Icons.Outlined.StickyNote2
                        ExportStudioTarget.PDF -> Icons.Outlined.PictureAsPdf
                        ExportStudioTarget.IMAGE -> Icons.Outlined.Image
                    }
                    Surface(
                        modifier = Modifier
                            .weight(1f)
                            .clickable { onConfigChange { it.copy(target = target) } }
                            .testTag("export_target_${target.name.lowercase()}"),
                        shape = RoundedCornerShape(14.dp),
                        color = if (selected) {
                            MaterialTheme.colorScheme.primaryContainer
                        } else {
                            MaterialTheme.colorScheme.surfaceContainerLowest
                        },
                        border = BorderStroke(
                            width = if (selected) 1.5.dp else 0.8.dp,
                            color = if (selected) {
                                MaterialTheme.colorScheme.primary
                            } else {
                                MaterialTheme.colorScheme.outlineVariant
                            }
                        )
                    ) {
                        Column(
                            modifier = Modifier.padding(vertical = 12.dp, horizontal = 6.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Icon(
                                imageVector = icon,
                                contentDescription = null,
                                tint = if (selected) {
                                    MaterialTheme.colorScheme.primary
                                } else {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                },
                                modifier = Modifier.size(20.dp)
                            )
                            Text(
                                text = when (target) {
                                    ExportStudioTarget.SAMSUNG_NOTES -> "Samsung"
                                    ExportStudioTarget.PDF -> "PDF"
                                    ExportStudioTarget.IMAGE -> "PNG"
                                },
                                style = MaterialTheme.typography.labelMedium,
                                color = if (selected) {
                                    MaterialTheme.colorScheme.primary
                                } else {
                                    MaterialTheme.colorScheme.onSurface
                                },
                                maxLines = 1,
                                softWrap = false
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(16.dp))

            // Destination-specific options
            when (config.target) {
                ExportStudioTarget.SAMSUNG_NOTES -> {
                    Text(
                        text = "Transfer Format",
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        SamsungTransferMode.entries.forEach { mode ->
                            val selected = config.samsungMode == mode
                            Surface(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { onConfigChange { it.copy(samsungMode = mode) } }
                                    .testTag("samsung_mode_${mode.name.lowercase()}"),
                                shape = RoundedCornerShape(14.dp),
                                color = if (selected) {
                                    MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.65f)
                                } else {
                                    MaterialTheme.colorScheme.surfaceContainerLowest
                                },
                                border = BorderStroke(
                                    if (selected) 1.3.dp else 0.7.dp,
                                    if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant
                                )
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = mode.label,
                                            style = MaterialTheme.typography.titleSmall,
                                            color = MaterialTheme.colorScheme.onSurface
                                        )
                                        Text(
                                            text = mode.subtitle,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    if (selected) {
                                        Icon(
                                            imageVector = Icons.Outlined.CheckCircle,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.primary,
                                            modifier = Modifier.size(20.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }
                    if (!state.samsungNotesInstalled) {
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            text = "Samsung Notes isn't installed on this device, so tapping export opens the Android Share Sheet to send directly to any note app.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                ExportStudioTarget.PDF -> {
                    Text(
                        text = "Page Size",
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        PdfPageSize.entries.forEach { size ->
                            FilterChip(
                                selected = config.pdfPageSize == size,
                                onClick = { onConfigChange { it.copy(pdfPageSize = size) } },
                                label = { Text(size.label, maxLines = 1, softWrap = false) }
                            )
                        }
                    }
                }

                ExportStudioTarget.IMAGE -> {
                    Text(
                        text = "Image Layout",
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        PngLayoutMode.entries.forEach { mode ->
                            FilterChip(
                                selected = config.pngLayoutMode == mode,
                                onClick = { onConfigChange { it.copy(pngLayoutMode = mode) } },
                                label = { Text(mode.label, maxLines = 1, softWrap = false) }
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(16.dp))

            // Paper Theme Presets
            Text(
                text = "Paper Style",
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurface
            )
            Spacer(modifier = Modifier.height(8.dp))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                PaperStylePreset.entries.forEach { preset ->
                    PaperPresetChip(
                        preset = preset,
                        selected = config.stylePreset == preset,
                        onClick = { onConfigChange { it.copy(stylePreset = preset) } }
                    )
                }
            }

            Spacer(modifier = Modifier.height(18.dp))

            // Layout options toggles
            Text(
                text = "Formatting Options",
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurface
            )
            Spacer(modifier = Modifier.height(8.dp))
            Surface(
                color = MaterialTheme.colorScheme.surfaceContainerLowest,
                shape = RoundedCornerShape(16.dp),
                border = BorderStroke(0.7.dp, MaterialTheme.colorScheme.outlineVariant)
            ) {
                Column(modifier = Modifier.padding(horizontal = 14.dp, vertical = 4.dp)) {
                    OptionToggleRow("Document header", config.includeHeader) { v ->
                        onConfigChange { it.copy(includeHeader = v) }
                    }
                    OptionToggleRow("Source citations", config.includeCitations) { v ->
                        onConfigChange { it.copy(includeCitations = v) }
                    }
                    OptionToggleRow("Timestamps", config.includeTimestamps) { v ->
                        onConfigChange { it.copy(includeTimestamps = v) }
                    }
                    OptionToggleRow("Page numbers", config.includePageNumbers) { v ->
                        onConfigChange { it.copy(includePageNumbers = v) }
                    }
                    OptionToggleRow("NoteBridge footer", config.includeSourceFooter) { v ->
                        onConfigChange { it.copy(includeSourceFooter = v) }
                    }
                }
            }

            Spacer(modifier = Modifier.height(24.dp))
        }

        // Sticky Export Action Bar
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
                    onClick = onExportClick,
                    enabled = !state.isExporting && selectedCount > 0,
                    shape = RoundedCornerShape(14.dp),
                    contentPadding = PaddingValues(vertical = 15.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .widthIn(max = 720.dp)
                        .testTag("execute_export_button")
                ) {
                    if (state.isExporting) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(18.dp),
                            color = MaterialTheme.colorScheme.onPrimary,
                            strokeWidth = 2.dp
                        )
                        Spacer(modifier = Modifier.width(10.dp))
                        Text("Preparing export…", style = MaterialTheme.typography.labelLarge)
                    } else {
                        val icon = when (config.target) {
                            ExportStudioTarget.SAMSUNG_NOTES -> Icons.Outlined.Share
                            ExportStudioTarget.PDF -> Icons.Outlined.Download
                            ExportStudioTarget.IMAGE -> Icons.Outlined.Image
                        }
                        val label = when (config.target) {
                            ExportStudioTarget.SAMSUNG_NOTES ->
                                if (state.samsungNotesInstalled) "Send to Samsung Notes" else "Share to Notes App"
                            ExportStudioTarget.PDF -> "Save Multi-Page PDF"
                            ExportStudioTarget.IMAGE ->
                                if (config.pngLayoutMode == PngLayoutMode.LONG_SCROLL) "Save Scroll PNG" else "Save PNG Pages"
                        }
                        Icon(imageVector = icon, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(label, style = MaterialTheme.typography.labelLarge)
                    }
                }
            }
        }
    }

    state.lastOutcome?.let { outcome ->
        ExportResultSheet(
            outcome = outcome,
            samsungInstalled = state.samsungNotesInstalled,
            isDark = isDark,
            onDismiss = onDismissOutcome,
            onOpen = { onOpenOutcome(outcome) },
            onShare = { onShareOutcome(outcome, false) },
            onSendSamsung = { onShareOutcome(outcome, true) }
        )
    }
}

@Composable
private fun PaperPresetChip(
    preset: PaperStylePreset,
    selected: Boolean,
    onClick: () -> Unit
) {
    val swatchColor = when (preset) {
        PaperStylePreset.EDITORIAL_IVORY -> Color(0xFFFAF7F2)
        PaperStylePreset.CLEAN_WHITE -> Color(0xFFFFFFFF)
        PaperStylePreset.SPEN_MARGIN -> Color(0xFFF3EFE6)
        PaperStylePreset.MIDNIGHT_SLATE -> Color(0xFF151C2B)
    }
    val stripeColor = when (preset) {
        PaperStylePreset.EDITORIAL_IVORY -> Color(0xFF192B51)
        PaperStylePreset.CLEAN_WHITE -> Color(0xFF2E54A3)
        PaperStylePreset.SPEN_MARGIN -> Color(0xFFA65E18)
        PaperStylePreset.MIDNIGHT_SLATE -> Color(0xFF739BF0)
    }

    Surface(
        modifier = Modifier
            .width(126.dp)
            .clickable(onClick = onClick)
            .testTag("paper_preset_${preset.name.lowercase()}"),
        shape = RoundedCornerShape(14.dp),
        color = if (selected) {
            MaterialTheme.colorScheme.primaryContainer
        } else {
            MaterialTheme.colorScheme.surfaceContainerLowest
        },
        border = BorderStroke(
            width = if (selected) 1.5.dp else 0.7.dp,
            color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant
        )
    ) {
        Column(modifier = Modifier.padding(10.dp)) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(34.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(swatchColor)
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(5.dp)
                        .background(stripeColor)
                )
                if (preset == PaperStylePreset.SPEN_MARGIN) {
                    Box(
                        modifier = Modifier
                            .align(Alignment.CenterEnd)
                            .width(30.dp)
                            .height(34.dp)
                            .background(Color(0x18A65E18))
                    )
                }
            }
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = preset.label,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun OptionToggleRow(
    label: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onCheckedChange(!checked) }
            .padding(vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurface
        )
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ExportResultSheet(
    outcome: ExportOutcome,
    samsungInstalled: Boolean,
    isDark: Boolean,
    onDismiss: () -> Unit,
    onOpen: () -> Unit,
    onShare: () -> Unit,
    onSendSamsung: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = sheetState) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Icon(
                imageVector = if (outcome.success) Icons.Outlined.CheckCircle else Icons.Outlined.Description,
                contentDescription = null,
                tint = if (outcome.success) {
                    if (isDark) SageNoteDark else SageNote
                } else {
                    MaterialTheme.colorScheme.error
                },
                modifier = Modifier.size(44.dp)
            )
            Spacer(modifier = Modifier.height(10.dp))
            Text(
                text = if (outcome.success) "Export Ready" else "Export Failed",
                style = MaterialTheme.typography.headlineSmall,
                color = MaterialTheme.colorScheme.onSurface
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = outcome.message,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            if (outcome.fileName.isNotBlank()) {
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = outcome.fileName,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Spacer(modifier = Modifier.height(20.dp))
            if (outcome.success && outcome.primaryUri != null) {
                Button(
                    onClick = onOpen,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(Icons.Outlined.OpenInNew, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Open File")
                }
                Spacer(modifier = Modifier.height(8.dp))
            }
            if (outcome.success) {
                OutlinedButton(
                    onClick = if (samsungInstalled) onSendSamsung else onShare,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(Icons.Outlined.Share, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(if (samsungInstalled) "Send to Samsung Notes" else "Share Again")
                }
            }
            Spacer(modifier = Modifier.height(6.dp))
            TextButton(onClick = onDismiss) { Text("Done") }
        }
    }
}
