package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.Forum
import androidx.compose.material.icons.outlined.Image
import androidx.compose.material.icons.outlined.PictureAsPdf
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.outlined.StickyNote2
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.BlockRole
import com.example.data.DocumentCategory
import com.example.data.ExportFormat
import com.example.ui.theme.AmberReport
import com.example.ui.theme.AmberReportContainer
import com.example.ui.theme.AmberReportContainerDark
import com.example.ui.theme.AmberReportDark
import com.example.ui.theme.CobaltAccent
import com.example.ui.theme.CobaltBright
import com.example.ui.theme.CobaltContainer
import com.example.ui.theme.CobaltContainerDark
import com.example.ui.theme.SageNote
import com.example.ui.theme.SageNoteContainer
import com.example.ui.theme.SageNoteContainerDark
import com.example.ui.theme.SageNoteDark
import com.example.ui.theme.SamsungCoral
import com.example.ui.theme.SamsungCoralContainer
import com.example.ui.theme.SamsungCoralContainerDark
import com.example.ui.theme.SamsungCoralDark
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

data class AccentColors(val content: Color, val container: Color)

@Composable
fun DocumentCategory.accentColors(isDark: Boolean): AccentColors = when (this) {
    DocumentCategory.CHAT -> AccentColors(
        content = if (isDark) CobaltBright else CobaltAccent,
        container = if (isDark) CobaltContainerDark else CobaltContainer
    )
    DocumentCategory.NOTE -> AccentColors(
        content = if (isDark) SageNoteDark else SageNote,
        container = if (isDark) SageNoteContainerDark else SageNoteContainer
    )
    DocumentCategory.REPORT -> AccentColors(
        content = if (isDark) AmberReportDark else AmberReport,
        container = if (isDark) AmberReportContainerDark else AmberReportContainer
    )
}

fun DocumentCategory.icon(): ImageVector = when (this) {
    DocumentCategory.CHAT -> Icons.Outlined.Forum
    DocumentCategory.NOTE -> Icons.Outlined.StickyNote2
    DocumentCategory.REPORT -> Icons.Outlined.Description
}

fun BlockRole.shortLabel(): String = when (this) {
    BlockRole.USER -> "Prompt"
    BlockRole.ASSISTANT -> "NotebookLM"
    BlockRole.HEADING -> "Heading"
    BlockRole.NOTE -> "Note"
    BlockRole.QUOTE -> "Quote"
    BlockRole.LIST -> "List"
    BlockRole.TABLE -> "Table"
    BlockRole.FORMULA -> "Formula"
}

@Composable
fun ExportFormat.accentColors(isDark: Boolean): AccentColors = when (this) {
    ExportFormat.SAMSUNG_PDF, ExportFormat.SAMSUNG_IMAGE, ExportFormat.SAMSUNG_TEXT -> AccentColors(
        content = if (isDark) SamsungCoralDark else SamsungCoral,
        container = if (isDark) SamsungCoralContainerDark else SamsungCoralContainer
    )
    ExportFormat.PDF -> AccentColors(
        content = if (isDark) CobaltBright else CobaltAccent,
        container = if (isDark) CobaltContainerDark else CobaltContainer
    )
    ExportFormat.PNG_SINGLE, ExportFormat.PNG_PAGES -> AccentColors(
        content = if (isDark) SageNoteDark else SageNote,
        container = if (isDark) SageNoteContainerDark else SageNoteContainer
    )
}

fun ExportFormat.icon(): ImageVector = when (this) {
    ExportFormat.PDF -> Icons.Outlined.PictureAsPdf
    ExportFormat.PNG_SINGLE, ExportFormat.PNG_PAGES -> Icons.Outlined.Image
    ExportFormat.SAMSUNG_PDF -> Icons.Outlined.PictureAsPdf
    ExportFormat.SAMSUNG_IMAGE -> Icons.Outlined.Image
    ExportFormat.SAMSUNG_TEXT -> Icons.Outlined.StickyNote2
}

@Composable
fun CategoryPill(
    category: DocumentCategory,
    isDark: Boolean,
    modifier: Modifier = Modifier
) {
    val colors = category.accentColors(isDark)
    Surface(
        modifier = modifier,
        color = colors.container,
        shape = RoundedCornerShape(8.dp)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Icon(
                imageVector = category.icon(),
                contentDescription = null,
                tint = colors.content,
                modifier = Modifier.size(13.dp)
            )
            Text(
                text = category.label,
                style = MaterialTheme.typography.labelMedium,
                color = colors.content,
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
fun SamsungStatusChip(
    installed: Boolean,
    isDark: Boolean,
    modifier: Modifier = Modifier
) {
    val fg = if (installed) {
        if (isDark) SageNoteDark else SageNote
    } else {
        MaterialTheme.colorScheme.onSurfaceVariant
    }
    val bg = if (installed) {
        if (isDark) SageNoteContainerDark else SageNoteContainer
    } else {
        MaterialTheme.colorScheme.surfaceContainerHigh
    }
    Surface(
        modifier = modifier,
        color = bg,
        shape = CircleShape,
        border = BorderStroke(0.5.dp, fg.copy(alpha = 0.25f))
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(7.dp)
                    .clip(CircleShape)
                    .background(fg)
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text(
                text = if (installed) "Samsung Notes" else "Share Sheet",
                style = MaterialTheme.typography.labelSmall,
                color = fg,
                maxLines = 1,
                softWrap = false
            )
        }
    }
}

@Composable
fun CitationBadge(label: String, modifier: Modifier = Modifier) {
    Surface(
        modifier = modifier,
        color = MaterialTheme.colorScheme.primaryContainer,
        shape = RoundedCornerShape(6.dp)
    ) {
        Text(
            text = "[$label]",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onPrimaryContainer,
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
            maxLines = 1,
            softWrap = false
        )
    }
}

fun formatRelativeDate(millis: Long): String {
    val diff = System.currentTimeMillis() - millis
    val minute = 60_000L
    val hour = 60 * minute
    val day = 24 * hour
    return when {
        diff < minute -> "Just now"
        diff < hour -> "${diff / minute}m ago"
        diff < day -> "${diff / hour}h ago"
        diff < 7 * day -> "${diff / day}d ago"
        else -> SimpleDateFormat("MMM d", Locale.getDefault()).format(Date(millis))
    }
}
