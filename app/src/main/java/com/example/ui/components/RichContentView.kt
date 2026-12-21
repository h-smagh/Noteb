package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.BlockRole
import com.example.parser.FormattedBodySegment
import com.example.parser.ParsedTable
import com.example.parser.RichTextFormatter
import com.example.parser.TableAlignment
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.NotoSansMathFontFamily

@Composable
fun RichFormattedText(
    rawText: String,
    style: TextStyle,
    color: Color,
    textAlign: TextAlign = TextAlign.Start,
    modifier: Modifier = Modifier
) {
    val codeBg = MaterialTheme.colorScheme.surfaceContainerHighest
    val codeFg = MaterialTheme.colorScheme.primary
    val annotated = remember(rawText, codeBg, codeFg) {
        RichTextFormatter.buildRichAnnotatedString(
            raw = rawText,
            mathFontFamily = NotoSansMathFontFamily,
            codeFontFamily = JetBrainsMonoFontFamily,
            codeBgColor = codeBg,
            codeTextColor = codeFg
        )
    }
    Text(
        text = annotated,
        style = style,
        color = color,
        textAlign = textAlign,
        modifier = modifier
    )
}

@Composable
fun RichBlockBody(
    role: BlockRole,
    text: String,
    textColor: Color,
    accentColor: Color,
    modifier: Modifier = Modifier
) {
    when (role) {
        BlockRole.HEADING -> {
            RichFormattedText(
                rawText = text,
                style = MaterialTheme.typography.titleMedium,
                color = textColor,
                modifier = modifier
            )
        }
        BlockRole.TABLE -> {
            val table = remember(text) { RichTextFormatter.parseTable(text) }
            if (table != null) {
                RichTableView(
                    table = table,
                    accentColor = accentColor,
                    textColor = textColor,
                    modifier = modifier
                )
            } else {
                RichSegmentedBody(
                    text = text,
                    textColor = textColor,
                    accentColor = accentColor,
                    modifier = modifier
                )
            }
        }
        BlockRole.FORMULA -> {
            RichFormulaBox(
                rawText = text,
                accentColor = accentColor,
                textColor = textColor,
                modifier = modifier
            )
        }
        else -> {
            RichSegmentedBody(
                text = text,
                textColor = textColor,
                accentColor = accentColor,
                modifier = modifier
            )
        }
    }
}

@Composable
private fun RichSegmentedBody(
    text: String,
    textColor: Color,
    accentColor: Color,
    modifier: Modifier = Modifier
) {
    val segments = remember(text) { RichTextFormatter.segmentBlockBody(text) }
    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        segments.forEach { segment ->
            when (segment) {
                is FormattedBodySegment.Paragraph -> {
                    RichFormattedText(
                        rawText = segment.text,
                        style = MaterialTheme.typography.bodyMedium,
                        color = textColor,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = (segment.indentLevel * 14).dp)
                    )
                }
                is FormattedBodySegment.ListItem -> {
                    val indentDp = (segment.level * 16).dp
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = indentDp),
                        verticalAlignment = Alignment.Top
                    ) {
                        Text(
                            text = segment.marker,
                            style = MaterialTheme.typography.bodyMedium.copy(
                                fontFamily = if (segment.isOrdered) {
                                    MaterialTheme.typography.bodyMedium.fontFamily
                                } else {
                                    NotoSansMathFontFamily
                                },
                                fontWeight = FontWeight.SemiBold
                            ),
                            color = accentColor,
                            modifier = Modifier.width(if (segment.isOrdered) 22.dp else 14.dp)
                        )
                        RichFormattedText(
                            rawText = segment.text,
                            style = MaterialTheme.typography.bodyMedium,
                            color = textColor,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
                is FormattedBodySegment.FormulaBlock -> {
                    RichFormulaBox(
                        rawText = segment.text,
                        accentColor = accentColor,
                        textColor = textColor,
                        modifier = Modifier.padding(vertical = 4.dp)
                    )
                }
                is FormattedBodySegment.TableBlock -> {
                    RichTableView(
                        table = segment.table,
                        accentColor = accentColor,
                        textColor = textColor,
                        modifier = Modifier.padding(vertical = 4.dp)
                    )
                }
                is FormattedBodySegment.CodeBlock -> {
                    Surface(
                        color = MaterialTheme.colorScheme.surfaceContainerHighest,
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 2.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .horizontalScroll(rememberScrollState())
                                .padding(horizontal = 12.dp, vertical = 8.dp)
                        ) {
                            Text(
                                text = segment.text,
                                style = MaterialTheme.typography.bodySmall.copy(
                                    fontFamily = JetBrainsMonoFontFamily,
                                    lineHeight = 18.sp
                                ),
                                color = textColor
                            )
                        }
                    }
                }
                FormattedBodySegment.Spacer -> {
                    Spacer(modifier = Modifier.height(4.dp))
                }
            }
        }
    }
}

@Composable
fun RichFormulaBox(
    rawText: String,
    accentColor: Color,
    textColor: Color,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        color = accentColor.copy(alpha = 0.07f),
        shape = RoundedCornerShape(10.dp),
        border = BorderStroke(0.8.dp, accentColor.copy(alpha = 0.28f))
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(IntrinsicSize.Min)
        ) {
            Box(
                modifier = Modifier
                    .width(3.5.dp)
                    .fillMaxHeight()
                    .background(accentColor)
            )
            Box(
                modifier = Modifier
                    .weight(1f)
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 14.dp, vertical = 10.dp),
                contentAlignment = Alignment.CenterStart
            ) {
                RichFormattedText(
                    rawText = rawText,
                    style = MaterialTheme.typography.bodyLarge.copy(
                        fontSize = 15.5.sp,
                        lineHeight = 23.sp,
                        letterSpacing = 0.2.sp
                    ),
                    color = textColor
                )
            }
        }
    }
}

@Composable
fun RichTableView(
    table: ParsedTable,
    accentColor: Color,
    textColor: Color,
    modifier: Modifier = Modifier
) {
    val borderColor = MaterialTheme.colorScheme.outlineVariant
    val headerBg = accentColor.copy(alpha = 0.11f)
    val altRowBg = MaterialTheme.colorScheme.surfaceContainerLow

    val colWidths = remember(table) {
        table.headers.indices.map { col ->
            val headerLen = RichTextFormatter.toPlainUnicodeText(table.headers[col]).length
            val maxRowLen = table.rows.maxOfOrNull {
                RichTextFormatter.toPlainUnicodeText(it.getOrNull(col).orEmpty()).length
            } ?: 0
            val charWidth = maxOf(headerLen, maxRowLen, 5).coerceIn(5, 22)
            (charWidth * 8 + 20).dp
        }
    }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .border(0.8.dp, borderColor, RoundedCornerShape(10.dp))
            .horizontalScroll(rememberScrollState())
    ) {
        Column {
            // Header row
            Row(
                modifier = Modifier
                    .background(headerBg)
                    .height(IntrinsicSize.Min)
            ) {
                table.headers.forEachIndexed { colIdx, header ->
                    val align = table.alignments.getOrNull(colIdx)?.toTextAlign() ?: TextAlign.Start
                    Box(
                        modifier = Modifier
                            .width(colWidths[colIdx])
                            .fillMaxHeight()
                            .border(0.4.dp, borderColor.copy(alpha = 0.7f))
                            .padding(horizontal = 10.dp, vertical = 8.dp),
                        contentAlignment = align.toBoxAlignment()
                    ) {
                        RichFormattedText(
                            rawText = header,
                            style = MaterialTheme.typography.labelMedium.copy(
                                fontWeight = FontWeight.Bold
                            ),
                            color = textColor,
                            textAlign = align
                        )
                    }
                }
            }
            // Data rows
            table.rows.forEachIndexed { rowIdx, row ->
                val bg = if (rowIdx % 2 == 1) altRowBg else Color.Transparent
                Row(
                    modifier = Modifier
                        .background(bg)
                        .height(IntrinsicSize.Min)
                ) {
                    row.forEachIndexed { colIdx, cell ->
                        val align = table.alignments.getOrNull(colIdx)?.toTextAlign() ?: TextAlign.Start
                        Box(
                            modifier = Modifier
                                .width(colWidths.getOrElse(colIdx) { 96.dp })
                                .widthIn(min = 60.dp)
                                .fillMaxHeight()
                                .border(0.4.dp, borderColor.copy(alpha = 0.55f))
                                .padding(horizontal = 10.dp, vertical = 7.dp),
                            contentAlignment = align.toBoxAlignment()
                        ) {
                            RichFormattedText(
                                rawText = cell,
                                style = MaterialTheme.typography.bodySmall.copy(
                                    lineHeight = 17.sp
                                ),
                                color = textColor,
                                textAlign = align
                            )
                        }
                    }
                }
            }
        }
    }
}

private fun TableAlignment.toTextAlign(): TextAlign = when (this) {
    TableAlignment.LEFT -> TextAlign.Start
    TableAlignment.CENTER -> TextAlign.Center
    TableAlignment.RIGHT -> TextAlign.End
}

private fun TextAlign.toBoxAlignment(): Alignment = when (this) {
    TextAlign.Center -> Alignment.Center
    TextAlign.End -> Alignment.CenterEnd
    else -> Alignment.CenterStart
}
