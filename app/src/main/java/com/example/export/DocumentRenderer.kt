package com.example.export

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import androidx.core.content.res.ResourcesCompat
import com.example.R
import com.example.data.BlockRole
import com.example.data.ContentBlock
import com.example.data.ExportConfig
import com.example.data.NotebookDocument
import com.example.data.PaperStylePreset
import com.example.data.PdfPageSize
import com.example.parser.FormattedBodySegment
import com.example.parser.ParsedTable
import com.example.parser.RichTextFormatter
import com.example.parser.TableAlignment
import java.io.File
import java.io.FileOutputStream
import java.io.OutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.ceil
import kotlin.math.max
import kotlin.math.min

data class PaperPalette(
    val pageBg: Int,
    val cardBg: Int,
    val userCardBg: Int,
    val quoteBg: Int,
    val formulaBg: Int,
    val tableHeaderBg: Int,
    val tableRowAltBg: Int,
    val codeBg: Int,
    val codeText: Int,
    val textPrimary: Int,
    val textSecondary: Int,
    val accent: Int,
    val accentUser: Int,
    val accentQuote: Int,
    val accentFormula: Int,
    val divider: Int,
    val badgeBg: Int,
    val badgeText: Int,
    val marginDot: Int
)

private fun PaperStylePreset.toPalette(): PaperPalette = when (this) {
    PaperStylePreset.EDITORIAL_IVORY -> PaperPalette(
        pageBg = Color.parseColor("#FAF7F2"),
        cardBg = Color.parseColor("#FFFFFF"),
        userCardBg = Color.parseColor("#EDF2FC"),
        quoteBg = Color.parseColor("#F4ECE0"),
        formulaBg = Color.parseColor("#F0F4FB"),
        tableHeaderBg = Color.parseColor("#E6ECF8"),
        tableRowAltBg = Color.parseColor("#F8F5EE"),
        codeBg = Color.parseColor("#EDE7DA"),
        codeText = Color.parseColor("#192B51"),
        textPrimary = Color.parseColor("#171C26"),
        textSecondary = Color.parseColor("#586274"),
        accent = Color.parseColor("#192B51"),
        accentUser = Color.parseColor("#2E54A3"),
        accentQuote = Color.parseColor("#A65E18"),
        accentFormula = Color.parseColor("#2A5A8C"),
        divider = Color.parseColor("#DDD4C5"),
        badgeBg = Color.parseColor("#E3EAF8"),
        badgeText = Color.parseColor("#192B51"),
        marginDot = Color.parseColor("#D8D0C2")
    )
    PaperStylePreset.CLEAN_WHITE -> PaperPalette(
        pageBg = Color.parseColor("#FFFFFF"),
        cardBg = Color.parseColor("#F7F9FC"),
        userCardBg = Color.parseColor("#EEF3FD"),
        quoteBg = Color.parseColor("#F3F6F9"),
        formulaBg = Color.parseColor("#F0F5FC"),
        tableHeaderBg = Color.parseColor("#E7EFFB"),
        tableRowAltBg = Color.parseColor("#F8FAFD"),
        codeBg = Color.parseColor("#EBF0F6"),
        codeText = Color.parseColor("#1F4391"),
        textPrimary = Color.parseColor("#111622"),
        textSecondary = Color.parseColor("#525D70"),
        accent = Color.parseColor("#1F4391"),
        accentUser = Color.parseColor("#2E7459"),
        accentQuote = Color.parseColor("#9E5C1B"),
        accentFormula = Color.parseColor("#2B5C9E"),
        divider = Color.parseColor("#DCE2EC"),
        badgeBg = Color.parseColor("#E6ECF7"),
        badgeText = Color.parseColor("#1F4391"),
        marginDot = Color.parseColor("#DCE2EC")
    )
    PaperStylePreset.SPEN_MARGIN -> PaperPalette(
        pageBg = Color.parseColor("#FCFBF8"),
        cardBg = Color.parseColor("#FFFFFF"),
        userCardBg = Color.parseColor("#EEF4FF"),
        quoteBg = Color.parseColor("#F7F1E7"),
        formulaBg = Color.parseColor("#F1F5FC"),
        tableHeaderBg = Color.parseColor("#E8EEF9"),
        tableRowAltBg = Color.parseColor("#F8F6F1"),
        codeBg = Color.parseColor("#EDE8DE"),
        codeText = Color.parseColor("#192B51"),
        textPrimary = Color.parseColor("#161C27"),
        textSecondary = Color.parseColor("#5B6577"),
        accent = Color.parseColor("#192B51"),
        accentUser = Color.parseColor("#2E54A3"),
        accentQuote = Color.parseColor("#A65E18"),
        accentFormula = Color.parseColor("#2A5A8C"),
        divider = Color.parseColor("#E0D9CD"),
        badgeBg = Color.parseColor("#E4ECFC"),
        badgeText = Color.parseColor("#192B51"),
        marginDot = Color.parseColor("#CBC3B5")
    )
    PaperStylePreset.MIDNIGHT_SLATE -> PaperPalette(
        pageBg = Color.parseColor("#111621"),
        cardBg = Color.parseColor("#1A2232"),
        userCardBg = Color.parseColor("#1D2C4A"),
        quoteBg = Color.parseColor("#24201C"),
        formulaBg = Color.parseColor("#1C2940"),
        tableHeaderBg = Color.parseColor("#24334F"),
        tableRowAltBg = Color.parseColor("#161E2D"),
        codeBg = Color.parseColor("#253249"),
        codeText = Color.parseColor("#A9C6FF"),
        textPrimary = Color.parseColor("#EEECE6"),
        textSecondary = Color.parseColor("#9FA9BC"),
        accent = Color.parseColor("#739BF0"),
        accentUser = Color.parseColor("#77C8A6"),
        accentQuote = Color.parseColor("#F0B473"),
        accentFormula = Color.parseColor("#83B4FF"),
        divider = Color.parseColor("#2E3A52"),
        badgeBg = Color.parseColor("#253555"),
        badgeText = Color.parseColor("#C7D9FF"),
        marginDot = Color.parseColor("#2E3A52")
    )
}

class DocumentRenderer(private val context: Context) {

    private val serifBase: Typeface =
        runCatching { ResourcesCompat.getFont(context, R.font.lora) }.getOrNull() ?: Typeface.SERIF
    private val sansBase: Typeface =
        runCatching { ResourcesCompat.getFont(context, R.font.plus_jakarta_sans) }.getOrNull() ?: Typeface.SANS_SERIF
    private val monoBase: Typeface =
        runCatching { ResourcesCompat.getFont(context, R.font.jetbrains_mono) }.getOrNull() ?: Typeface.MONOSPACE
    private val mathBase: Typeface =
        runCatching { ResourcesCompat.getFont(context, R.font.noto_sans_math) }.getOrNull() ?: sansBase

    private val serifBold: Typeface = Typeface.create(serifBase, Typeface.BOLD)
    private val sansBold: Typeface = Typeface.create(sansBase, Typeface.BOLD)
    private val monoMedium: Typeface = Typeface.create(monoBase, Typeface.NORMAL)

    private data class RenderedBlockSlice(
        val block: ContentBlock,
        val measuredHeight: Float,
        val isFirstPageHeader: Boolean = false
    )

    fun renderPreviewBitmaps(
        document: NotebookDocument,
        selectedBlocks: List<ContentBlock>,
        config: ExportConfig,
        maxPages: Int = 6
    ): List<Bitmap> {
        val pageWidth = 760
        val pageHeight = if (config.pdfPageSize == PdfPageSize.LETTER) 984 else 1075
        return renderPagedBitmapsInternal(
            document = document,
            blocks = selectedBlocks,
            config = config,
            pageWidth = pageWidth,
            pageHeight = pageHeight,
            maxPages = maxPages
        )
    }

    fun renderExportPngPages(
        document: NotebookDocument,
        selectedBlocks: List<ContentBlock>,
        config: ExportConfig
    ): List<Bitmap> {
        val pageWidth = 1080
        val pageHeight = if (config.pdfPageSize == PdfPageSize.LETTER) 1398 else 1528
        return renderPagedBitmapsInternal(
            document = document,
            blocks = selectedBlocks,
            config = config,
            pageWidth = pageWidth,
            pageHeight = pageHeight,
            maxPages = 24
        )
    }

    fun renderLongScrollPng(
        document: NotebookDocument,
        selectedBlocks: List<ContentBlock>,
        config: ExportConfig
    ): Bitmap {
        val pageWidth = 1080
        val scale = pageWidth / 595f
        val palette = config.stylePreset.toPalette()
        val marginLeft = 40f * scale
        val marginRight = if (config.stylePreset == PaperStylePreset.SPEN_MARGIN) {
            pageWidth * 0.28f
        } else {
            40f * scale
        }
        val contentWidth = pageWidth - marginLeft - marginRight

        val headerHeight = if (config.includeHeader) measureHeaderHeight(document, contentWidth, scale) else 0f
        var bodyHeight = 0f
        val effectiveBlocks = selectedBlocks.ifEmpty {
            listOf(ContentBlock(role = BlockRole.NOTE, text = "No blocks selected."))
        }
        effectiveBlocks.forEach { block ->
            bodyHeight += measureBlockHeight(block, contentWidth, scale, config) + 14f * scale
        }
        val footerHeight = if (config.includeSourceFooter) 44f * scale else 20f * scale
        val rawHeight = (36f * scale + headerHeight + bodyHeight + footerHeight + 28f * scale)
        val clampedHeight = rawHeight.toInt().coerceIn(720, 12000)

        val bitmap = Bitmap.createBitmap(pageWidth, clampedHeight, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        drawPageChrome(canvas, pageWidth.toFloat(), clampedHeight.toFloat(), palette, config, scale, 1, 1)

        var y = 36f * scale
        if (config.includeHeader) {
            y = drawHeader(canvas, document, palette, marginLeft, y, contentWidth, scale)
        }
        for (block in effectiveBlocks) {
            val h = measureBlockHeight(block, contentWidth, scale, config)
            if (y + h > clampedHeight - footerHeight) break
            drawBlock(canvas, block, palette, marginLeft, y, contentWidth, h, scale, config)
            y += h + 14f * scale
        }
        drawFooter(canvas, document, palette, pageWidth.toFloat(), clampedHeight.toFloat(), marginLeft, contentWidth, scale, config, 1, 1)
        return bitmap
    }

    fun writePdf(
        document: NotebookDocument,
        selectedBlocks: List<ContentBlock>,
        config: ExportConfig,
        outputStream: OutputStream
    ): Int {
        val pageWidth = config.pdfPageSize.widthPt
        val pageHeight = config.pdfPageSize.heightPt
        val scale = 1f
        val palette = config.stylePreset.toPalette()

        val marginLeft = 36f
        val marginRight = if (config.stylePreset == PaperStylePreset.SPEN_MARGIN) {
            pageWidth * 0.30f
        } else {
            36f
        }
        val contentWidth = pageWidth - marginLeft - marginRight
        val topPadding = 34f
        val bottomReserve = 42f
        val usableBottom = pageHeight - bottomReserve

        val effectiveBlocks = selectedBlocks.ifEmpty {
            listOf(ContentBlock(role = BlockRole.NOTE, text = "No content selected for export."))
        }

        val pages = paginate(document, effectiveBlocks, contentWidth, scale, topPadding, usableBottom, config)
        val totalPages = pages.size.coerceAtLeast(1)

        val pdf = PdfDocument()
        try {
            pages.forEachIndexed { pageIndex, pageBlocks ->
                val pageInfo = PdfDocument.PageInfo.Builder(pageWidth, pageHeight, pageIndex + 1).create()
                val page = pdf.startPage(pageInfo)
                val canvas = page.canvas

                drawPageChrome(
                    canvas = canvas,
                    width = pageWidth.toFloat(),
                    height = pageHeight.toFloat(),
                    palette = palette,
                    config = config,
                    scale = scale,
                    pageNumber = pageIndex + 1,
                    totalPages = totalPages
                )

                var y = topPadding
                if (pageIndex == 0 && config.includeHeader) {
                    y = drawHeader(canvas, document, palette, marginLeft, y, contentWidth, scale)
                } else if (pageIndex > 0) {
                    y = drawContinuationBar(canvas, document, palette, marginLeft, y, contentWidth, scale)
                }

                for (block in pageBlocks) {
                    val h = measureBlockHeight(block, contentWidth, scale, config)
                    drawBlock(canvas, block, palette, marginLeft, y, contentWidth, h, scale, config)
                    y += h + 11f * scale
                }

                drawFooter(
                    canvas = canvas,
                    document = document,
                    palette = palette,
                    pageWidth = pageWidth.toFloat(),
                    pageHeight = pageHeight.toFloat(),
                    marginLeft = marginLeft,
                    contentWidth = contentWidth,
                    scale = scale,
                    config = config,
                    pageNumber = pageIndex + 1,
                    totalPages = totalPages
                )
                pdf.finishPage(page)
            }
            pdf.writeTo(outputStream)
            outputStream.flush()
        } finally {
            pdf.close()
        }
        return totalPages
    }

    fun writePdfToFile(
        document: NotebookDocument,
        selectedBlocks: List<ContentBlock>,
        config: ExportConfig,
        targetFile: File
    ): Int {
        targetFile.parentFile?.mkdirs()
        return FileOutputStream(targetFile).use { stream ->
            writePdf(document, selectedBlocks, config, stream)
        }
    }

    fun buildPlainTextForSamsungNotes(
        document: NotebookDocument,
        selectedBlocks: List<ContentBlock>,
        config: ExportConfig
    ): String {
        val sb = StringBuilder()
        if (config.includeHeader) {
            sb.appendLine(document.title.uppercase(Locale.getDefault()))
            val meta = buildList {
                add(document.category.label)
                if (document.notebookName.isNotBlank()) add(document.notebookName)
                add(formatShortDate(document.updatedAt))
            }.joinToString("  •  ")
            sb.appendLine(meta)
            sb.appendLine("────────────────────────────────")
            sb.appendLine()
        }

        selectedBlocks.forEach { block ->
            when (block.role) {
                BlockRole.HEADING -> {
                    sb.appendLine("## ${RichTextFormatter.toPlainUnicodeText(block.text)}")
                    sb.appendLine()
                }
                BlockRole.USER -> {
                    val ts = if (config.includeTimestamps && !block.timestampLabel.isNullOrBlank()) {
                        " (${block.timestampLabel})"
                    } else ""
                    sb.appendLine("PROMPT$ts:")
                    sb.appendLine(RichTextFormatter.formatBodyForPlainText(block.text))
                    sb.appendLine()
                }
                BlockRole.ASSISTANT -> {
                    val ts = if (config.includeTimestamps && !block.timestampLabel.isNullOrBlank()) {
                        " (${block.timestampLabel})"
                    } else ""
                    sb.appendLine("NOTEBOOKLM$ts:")
                    sb.appendLine(RichTextFormatter.formatBodyForPlainText(block.text))
                    if (config.includeCitations && block.citations.isNotEmpty()) {
                        sb.appendLine("Sources: ${block.citations.joinToString(" ") { "[$it]" }}")
                    }
                    sb.appendLine()
                }
                BlockRole.QUOTE -> {
                    RichTextFormatter.formatBodyForPlainText(block.text).lines().forEach { line ->
                        sb.appendLine("│ $line")
                    }
                    sb.appendLine()
                }
                BlockRole.TABLE -> {
                    val parsed = RichTextFormatter.parseTable(block.text)
                    if (parsed != null) {
                        sb.appendLine(RichTextFormatter.formatTablePlainText(parsed))
                    } else {
                        sb.appendLine(RichTextFormatter.formatBodyForPlainText(block.text))
                    }
                    sb.appendLine()
                }
                BlockRole.FORMULA -> {
                    sb.appendLine("  ${RichTextFormatter.toPlainUnicodeText(block.text)}")
                    sb.appendLine()
                }
                BlockRole.LIST -> {
                    sb.appendLine(RichTextFormatter.formatBodyForPlainText(block.text))
                    sb.appendLine()
                }
                BlockRole.NOTE -> {
                    sb.appendLine(RichTextFormatter.formatBodyForPlainText(block.text))
                    if (config.includeCitations && block.citations.isNotEmpty()) {
                        sb.appendLine("Sources: ${block.citations.joinToString(" ") { "[$it]" }}")
                    }
                    sb.appendLine()
                }
            }
        }

        if (config.includeSourceFooter) {
            sb.appendLine("────────────────────────────────")
            sb.appendLine("Imported via NoteBridge • ${selectedBlocks.size} items")
        }
        return sb.toString().trim()
    }

    private fun renderPagedBitmapsInternal(
        document: NotebookDocument,
        blocks: List<ContentBlock>,
        config: ExportConfig,
        pageWidth: Int,
        pageHeight: Int,
        maxPages: Int
    ): List<Bitmap> {
        val scale = pageWidth / 595f
        val palette = config.stylePreset.toPalette()
        val marginLeft = 36f * scale
        val marginRight = if (config.stylePreset == PaperStylePreset.SPEN_MARGIN) {
            pageWidth * 0.30f
        } else {
            36f * scale
        }
        val contentWidth = pageWidth - marginLeft - marginRight
        val topPadding = 34f * scale
        val bottomReserve = 42f * scale
        val usableBottom = pageHeight - bottomReserve

        val effectiveBlocks = blocks.ifEmpty {
            listOf(ContentBlock(role = BlockRole.NOTE, text = "No blocks selected."))
        }

        val allPages = paginate(document, effectiveBlocks, contentWidth, scale, topPadding, usableBottom, config)
        val totalPages = allPages.size.coerceAtLeast(1)
        val renderCount = min(totalPages, maxPages)

        return (0 until renderCount).map { pageIndex ->
            val bitmap = Bitmap.createBitmap(pageWidth, pageHeight, Bitmap.Config.ARGB_8888)
            val canvas = Canvas(bitmap)
            drawPageChrome(
                canvas = canvas,
                width = pageWidth.toFloat(),
                height = pageHeight.toFloat(),
                palette = palette,
                config = config,
                scale = scale,
                pageNumber = pageIndex + 1,
                totalPages = totalPages
            )

            var y = topPadding
            if (pageIndex == 0 && config.includeHeader) {
                y = drawHeader(canvas, document, palette, marginLeft, y, contentWidth, scale)
            } else if (pageIndex > 0) {
                y = drawContinuationBar(canvas, document, palette, marginLeft, y, contentWidth, scale)
            }

            for (block in allPages[pageIndex]) {
                val h = measureBlockHeight(block, contentWidth, scale, config)
                drawBlock(canvas, block, palette, marginLeft, y, contentWidth, h, scale, config)
                y += h + 11f * scale
            }

            drawFooter(
                canvas = canvas,
                document = document,
                palette = palette,
                pageWidth = pageWidth.toFloat(),
                pageHeight = pageHeight.toFloat(),
                marginLeft = marginLeft,
                contentWidth = contentWidth,
                scale = scale,
                config = config,
                pageNumber = pageIndex + 1,
                totalPages = totalPages
            )
            bitmap
        }
    }

    private fun paginate(
        document: NotebookDocument,
        blocks: List<ContentBlock>,
        contentWidth: Float,
        scale: Float,
        topPadding: Float,
        usableBottom: Float,
        config: ExportConfig
    ): List<List<ContentBlock>> {
        val pages = mutableListOf<MutableList<ContentBlock>>()
        var currentPage = mutableListOf<ContentBlock>()
        var y = topPadding
        if (config.includeHeader) {
            y += measureHeaderHeight(document, contentWidth, scale)
        }

        val maxSingleBlockHeight = max(140f * scale, usableBottom - topPadding - 32f * scale)
        val expandedBlocks = mutableListOf<ContentBlock>()
        for (block in blocks) {
            val h = measureBlockHeight(block, contentWidth, scale, config)
            if (h > maxSingleBlockHeight && block.text.length > 260) {
                expandedBlocks.addAll(splitOversizedBlock(block, maxSingleBlockHeight, contentWidth, scale, config))
            } else {
                expandedBlocks.add(block)
            }
        }

        for (block in expandedBlocks) {
            val h = measureBlockHeight(block, contentWidth, scale, config)
            if (currentPage.isNotEmpty() && y + h > usableBottom) {
                pages.add(currentPage)
                currentPage = mutableListOf()
                y = topPadding + 28f * scale // continuation bar height
            }
            currentPage.add(block)
            y += h + 11f * scale
        }
        if (currentPage.isNotEmpty() || pages.isEmpty()) {
            pages.add(currentPage)
        }
        return pages
    }

    private fun splitOversizedBlock(
        block: ContentBlock,
        maxHeight: Float,
        contentWidth: Float,
        scale: Float,
        config: ExportConfig
    ): List<ContentBlock> {
        // Keep tables and standalone formulas intact so their structure is never torn across pages
        if (block.role == BlockRole.TABLE || block.role == BlockRole.FORMULA) {
            return listOf(block)
        }
        val lines = block.text.split("\n")
        if (lines.size <= 1) {
            return listOf(block)
        }
        val chunks = mutableListOf<ContentBlock>()
        val builder = StringBuilder()
        var first = true
        for (line in lines) {
            val candidate = if (builder.isEmpty()) line else "$builder\n$line"
            val testH = measureBlockHeight(block.copy(text = candidate), contentWidth, scale, config)
            if (builder.isNotEmpty() && testH > maxHeight) {
                chunks.add(
                    block.copy(
                        text = builder.toString().trimEnd(),
                        citations = if (first) block.citations else emptyList()
                    )
                )
                first = false
                builder.clear()
                builder.append(line)
            } else {
                if (builder.isNotEmpty()) builder.append("\n")
                builder.append(line)
            }
        }
        if (builder.isNotEmpty()) {
            chunks.add(
                block.copy(
                    text = builder.toString().trimEnd(),
                    citations = if (first) block.citations else emptyList()
                )
            )
        }
        return chunks
    }

    private fun drawPageChrome(
        canvas: Canvas,
        width: Float,
        height: Float,
        palette: PaperPalette,
        config: ExportConfig,
        scale: Float,
        pageNumber: Int,
        totalPages: Int
    ) {
        val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = palette.pageBg }
        canvas.drawRect(0f, 0f, width, height, bgPaint)

        // Subtle top editorial accent strip
        val stripPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = palette.accent }
        canvas.drawRect(0f, 0f, width, 4f * scale, stripPaint)

        // S Pen annotation dot-grid margin
        if (config.stylePreset == PaperStylePreset.SPEN_MARGIN) {
            val marginStartX = width * 0.72f
            val linePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = palette.divider
                strokeWidth = 1f * scale
            }
            canvas.drawLine(marginStartX, 26f * scale, marginStartX, height - 34f * scale, linePaint)

            val labelPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                color = palette.textSecondary
                typeface = monoMedium
                textSize = 7.5f * scale
                letterSpacing = 0.08f
            }
            canvas.drawText("S PEN NOTES", marginStartX + 12f * scale, 40f * scale, labelPaint)

            val dotPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = palette.marginDot }
            val step = 18f * scale
            var dy = 56f * scale
            while (dy < height - 42f * scale) {
                var dx = marginStartX + 14f * scale
                while (dx < width - 16f * scale) {
                    canvas.drawCircle(dx, dy, 1.1f * scale, dotPaint)
                    dx += step
                }
                dy += step
            }
        }
    }

    private fun measureHeaderHeight(document: NotebookDocument, contentWidth: Float, scale: Float): Float {
        val titlePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            typeface = serifBold
            textSize = 19f * scale
        }
        val titleLayout = buildStaticLayout(document.title, titlePaint, contentWidth.toInt().coerceAtLeast(100), 1.18f)
        return 18f * scale + titleLayout.height + 16f * scale + 18f * scale
    }

    private fun drawHeader(
        canvas: Canvas,
        document: NotebookDocument,
        palette: PaperPalette,
        x: Float,
        startY: Float,
        contentWidth: Float,
        scale: Float
    ): Float {
        var y = startY
        val eyebrowText = buildList {
            add(document.category.label.uppercase(Locale.getDefault()))
            if (document.notebookName.isNotBlank()) add(document.notebookName.uppercase(Locale.getDefault()))
        }.joinToString("  •  ")

        val eyebrowPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = palette.accent
            typeface = monoMedium
            textSize = 8f * scale
            letterSpacing = 0.08f
        }
        canvas.drawText(eyebrowText, x, y + 8f * scale, eyebrowPaint)
        y += 16f * scale

        val titlePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = palette.textPrimary
            typeface = serifBold
            textSize = 19f * scale
        }
        val titleLayout = buildStaticLayout(document.title, titlePaint, contentWidth.toInt().coerceAtLeast(100), 1.18f)
        canvas.save()
        canvas.translate(x, y)
        titleLayout.draw(canvas)
        canvas.restore()
        y += titleLayout.height + 10f * scale

        val rulePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = palette.divider
            strokeWidth = 1.2f * scale
        }
        canvas.drawLine(x, y, x + contentWidth, y, rulePaint)
        return y + 16f * scale
    }

    private fun drawContinuationBar(
        canvas: Canvas,
        document: NotebookDocument,
        palette: PaperPalette,
        x: Float,
        startY: Float,
        contentWidth: Float,
        scale: Float
    ): Float {
        val labelPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = palette.textSecondary
            typeface = monoMedium
            textSize = 8f * scale
        }
        val trimmedTitle = if (document.title.length > 52) document.title.take(49) + "…" else document.title
        canvas.drawText(trimmedTitle, x, startY + 9f * scale, labelPaint)

        val linePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = palette.divider
            strokeWidth = 0.8f * scale
        }
        canvas.drawLine(x, startY + 16f * scale, x + contentWidth, startY + 16f * scale, linePaint)
        return startY + 28f * scale
    }

    private fun measureBlockHeight(
        block: ContentBlock,
        contentWidth: Float,
        scale: Float,
        config: ExportConfig
    ): Float {
        val palette = config.stylePreset.toPalette()
        return when (block.role) {
            BlockRole.HEADING -> {
                val paint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                    typeface = serifBold
                    textSize = 13.5f * scale
                }
                val spanned = RichTextFormatter.buildRichSpannable(
                    block.text, mathBase, monoMedium, palette.codeBg, palette.codeText
                )
                val layout = buildStaticLayout(spanned, paint, contentWidth.toInt().coerceAtLeast(100), 1.22f)
                8f * scale + layout.height + 8f * scale
            }
            BlockRole.TABLE -> {
                val table = RichTextFormatter.parseTable(block.text)
                if (table != null) {
                    measureTableHeight(table, contentWidth, scale, palette) + 8f * scale
                } else {
                    measureSegmentedBodyHeight(block.text, contentWidth, scale, palette, serif = false) + 8f * scale
                }
            }
            BlockRole.FORMULA -> {
                measureFormulaBoxHeight(block.text, contentWidth, scale, palette) + 6f * scale
            }
            BlockRole.USER, BlockRole.ASSISTANT -> {
                val innerWidth = (contentWidth - 28f * scale).coerceAtLeast(80f)
                val bodyH = measureSegmentedBodyHeight(block.text, innerWidth, scale, palette, serif = false)
                val citationsH = if (config.includeCitations && block.citations.isNotEmpty()) 18f * scale else 0f
                10f * scale + 15f * scale + bodyH + citationsH + 11f * scale
            }
            BlockRole.QUOTE -> {
                val innerWidth = (contentWidth - 24f * scale).coerceAtLeast(80f)
                val bodyH = measureSegmentedBodyHeight(block.text, innerWidth, scale, palette, serif = true)
                10f * scale + bodyH + 10f * scale
            }
            BlockRole.LIST, BlockRole.NOTE -> {
                val bodyH = measureSegmentedBodyHeight(block.text, (contentWidth - 4f * scale).coerceAtLeast(80f), scale, palette, serif = false)
                val citationsH = if (config.includeCitations && block.citations.isNotEmpty()) 18f * scale else 0f
                4f * scale + bodyH + citationsH + 4f * scale
            }
        }
    }

    private fun drawBlock(
        canvas: Canvas,
        block: ContentBlock,
        palette: PaperPalette,
        x: Float,
        y: Float,
        contentWidth: Float,
        blockHeight: Float,
        scale: Float,
        config: ExportConfig
    ) {
        when (block.role) {
            BlockRole.HEADING -> {
                val paint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = palette.accent
                    typeface = serifBold
                    textSize = 13.5f * scale
                }
                val spanned = RichTextFormatter.buildRichSpannable(
                    block.text, mathBase, monoMedium, palette.codeBg, palette.codeText
                )
                val layout = buildStaticLayout(spanned, paint, contentWidth.toInt().coerceAtLeast(100), 1.22f)
                canvas.save()
                canvas.translate(x, y + 6f * scale)
                layout.draw(canvas)
                canvas.restore()
                val rulePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = palette.divider
                    strokeWidth = 0.8f * scale
                }
                canvas.drawLine(x, y + blockHeight - 2f * scale, x + contentWidth * 0.4f, y + blockHeight - 2f * scale, rulePaint)
            }

            BlockRole.TABLE -> {
                val table = RichTextFormatter.parseTable(block.text)
                if (table != null) {
                    drawTable(canvas, table, palette, x, y + 4f * scale, contentWidth, scale)
                } else {
                    drawSegmentedBody(canvas, block.text, palette, palette.accent, x, y + 3f * scale, contentWidth - 4f * scale, scale, serif = false)
                }
            }

            BlockRole.FORMULA -> {
                drawFormulaBox(canvas, block.text, palette, palette.accentFormula, x, y + 3f * scale, contentWidth, scale)
            }

            BlockRole.USER, BlockRole.ASSISTANT -> {
                val rect = RectF(x, y, x + contentWidth, y + blockHeight)
                val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = if (block.role == BlockRole.USER) palette.userCardBg else palette.cardBg
                }
                canvas.drawRoundRect(rect, 7f * scale, 7f * scale, bgPaint)

                val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = palette.divider
                    style = Paint.Style.STROKE
                    strokeWidth = 0.7f * scale
                }
                canvas.drawRoundRect(rect, 7f * scale, 7f * scale, borderPaint)

                val stripeColor = if (block.role == BlockRole.USER) palette.accentUser else palette.accent
                val stripePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = stripeColor }
                canvas.drawRoundRect(
                    RectF(x, y + 1f * scale, x + 3.2f * scale, y + blockHeight - 1f * scale),
                    2f * scale,
                    2f * scale,
                    stripePaint
                )

                val label = buildString {
                    append(if (block.role == BlockRole.USER) "PROMPT" else "NOTEBOOKLM")
                    if (config.includeTimestamps && !block.timestampLabel.isNullOrBlank()) {
                        append("  •  ")
                        append(block.timestampLabel)
                    }
                }
                val labelPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = stripeColor
                    typeface = monoMedium
                    textSize = 7.4f * scale
                    letterSpacing = 0.06f
                }
                canvas.drawText(label, x + 13f * scale, y + 16f * scale, labelPaint)

                val innerWidth = (contentWidth - 28f * scale).coerceAtLeast(80f)
                val drawnBodyH = drawSegmentedBody(
                    canvas = canvas,
                    rawText = block.text,
                    palette = palette,
                    accentColor = stripeColor,
                    x = x + 13f * scale,
                    startY = y + 23f * scale,
                    width = innerWidth,
                    scale = scale,
                    serif = false
                )

                if (config.includeCitations && block.citations.isNotEmpty()) {
                    drawCitationPills(
                        canvas = canvas,
                        citations = block.citations,
                        palette = palette,
                        startX = x + 13f * scale,
                        y = y + 28f * scale + drawnBodyH,
                        maxX = x + contentWidth - 12f * scale,
                        scale = scale
                    )
                }
            }

            BlockRole.QUOTE -> {
                val rect = RectF(x, y, x + contentWidth, y + blockHeight)
                val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = palette.quoteBg }
                canvas.drawRoundRect(rect, 6f * scale, 6f * scale, bgPaint)
                val barPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = palette.accentQuote }
                canvas.drawRect(x, y, x + 3f * scale, y + blockHeight, barPaint)

                drawSegmentedBody(
                    canvas = canvas,
                    rawText = block.text,
                    palette = palette,
                    accentColor = palette.accentQuote,
                    x = x + 13f * scale,
                    startY = y + 9f * scale,
                    width = (contentWidth - 24f * scale).coerceAtLeast(80f),
                    scale = scale,
                    serif = true
                )
            }

            BlockRole.LIST, BlockRole.NOTE -> {
                val drawnBodyH = drawSegmentedBody(
                    canvas = canvas,
                    rawText = block.text,
                    palette = palette,
                    accentColor = palette.accent,
                    x = x,
                    startY = y + 3f * scale,
                    width = (contentWidth - 4f * scale).coerceAtLeast(80f),
                    scale = scale,
                    serif = false
                )

                if (config.includeCitations && block.citations.isNotEmpty()) {
                    drawCitationPills(
                        canvas = canvas,
                        citations = block.citations,
                        palette = palette,
                        startX = x,
                        y = y + 8f * scale + drawnBodyH,
                        maxX = x + contentWidth,
                        scale = scale
                    )
                }
            }
        }
    }

    private fun measureSegmentedBodyHeight(
        rawText: String,
        width: Float,
        scale: Float,
        palette: PaperPalette,
        serif: Boolean
    ): Float {
        val segments = RichTextFormatter.segmentBlockBody(rawText)
        val bodyPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            typeface = if (serif) Typeface.create(serifBase, Typeface.ITALIC) else sansBase
            textSize = (if (serif) 10f else 9.6f) * scale
        }
        val codePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            typeface = monoMedium
            textSize = 8.4f * scale
        }
        var total = 0f
        segments.forEachIndexed { idx, seg ->
            if (idx > 0) total += 3.2f * scale
            total += when (seg) {
                is FormattedBodySegment.Paragraph -> {
                    val indent = seg.indentLevel * 12f * scale
                    val spanned = RichTextFormatter.buildRichSpannable(
                        seg.text, mathBase, monoMedium, palette.codeBg, palette.codeText
                    )
                    val layout = buildStaticLayout(spanned, bodyPaint, (width - indent).toInt().coerceAtLeast(48), 1.38f)
                    layout.height.toFloat()
                }
                is FormattedBodySegment.ListItem -> {
                    val indent = seg.level * 14f * scale
                    val markerW = (if (seg.isOrdered) 16f else 10f) * scale
                    val spanned = RichTextFormatter.buildRichSpannable(
                        seg.text, mathBase, monoMedium, palette.codeBg, palette.codeText
                    )
                    val layout = buildStaticLayout(spanned, bodyPaint, (width - indent - markerW).toInt().coerceAtLeast(48), 1.38f)
                    layout.height.toFloat()
                }
                is FormattedBodySegment.FormulaBlock -> {
                    measureFormulaBoxHeight(seg.text, width, scale, palette) + 4f * scale
                }
                is FormattedBodySegment.TableBlock -> {
                    measureTableHeight(seg.table, width, scale, palette) + 4f * scale
                }
                is FormattedBodySegment.CodeBlock -> {
                    val layout = buildStaticLayout(seg.text, codePaint, (width - 16f * scale).toInt().coerceAtLeast(48), 1.30f)
                    layout.height + 12f * scale
                }
                FormattedBodySegment.Spacer -> 4f * scale
            }
        }
        return total.coerceAtLeast(10f * scale)
    }

    private fun drawSegmentedBody(
        canvas: Canvas,
        rawText: String,
        palette: PaperPalette,
        accentColor: Int,
        x: Float,
        startY: Float,
        width: Float,
        scale: Float,
        serif: Boolean
    ): Float {
        val segments = RichTextFormatter.segmentBlockBody(rawText)
        val bodyPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = palette.textPrimary
            typeface = if (serif) Typeface.create(serifBase, Typeface.ITALIC) else sansBase
            textSize = (if (serif) 10f else 9.6f) * scale
        }
        val markerPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = accentColor
            typeface = mathBase
            textSize = 9.4f * scale
            isFakeBoldText = true
        }
        val orderedMarkerPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = accentColor
            typeface = sansBold
            textSize = 9.2f * scale
        }
        val codePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = palette.textPrimary
            typeface = monoMedium
            textSize = 8.4f * scale
        }
        var curY = startY
        segments.forEachIndexed { idx, seg ->
            if (idx > 0) curY += 3.2f * scale
            when (seg) {
                is FormattedBodySegment.Paragraph -> {
                    val indent = seg.indentLevel * 12f * scale
                    val spanned = RichTextFormatter.buildRichSpannable(
                        seg.text, mathBase, monoMedium, palette.codeBg, palette.codeText
                    )
                    val layout = buildStaticLayout(spanned, bodyPaint, (width - indent).toInt().coerceAtLeast(48), 1.38f)
                    canvas.save()
                    canvas.translate(x + indent, curY)
                    layout.draw(canvas)
                    canvas.restore()
                    curY += layout.height
                }
                is FormattedBodySegment.ListItem -> {
                    val indent = seg.level * 14f * scale
                    val markerW = (if (seg.isOrdered) 16f else 10f) * scale
                    val mPaint = if (seg.isOrdered) orderedMarkerPaint else markerPaint
                    val spanned = RichTextFormatter.buildRichSpannable(
                        seg.text, mathBase, monoMedium, palette.codeBg, palette.codeText
                    )
                    val layout = buildStaticLayout(spanned, bodyPaint, (width - indent - markerW).toInt().coerceAtLeast(48), 1.38f)
                    // Draw marker aligned to first text baseline
                    canvas.drawText(seg.marker, x + indent, curY + layout.getLineBaseline(0), mPaint)
                    canvas.save()
                    canvas.translate(x + indent + markerW, curY)
                    layout.draw(canvas)
                    canvas.restore()
                    curY += layout.height
                }
                is FormattedBodySegment.FormulaBlock -> {
                    curY += 2f * scale
                    val h = drawFormulaBox(canvas, seg.text, palette, accentColor, x, curY, width, scale)
                    curY += h + 2f * scale
                }
                is FormattedBodySegment.TableBlock -> {
                    curY += 2f * scale
                    val h = drawTable(canvas, seg.table, palette, x, curY, width, scale)
                    curY += h + 2f * scale
                }
                is FormattedBodySegment.CodeBlock -> {
                    val layout = buildStaticLayout(seg.text, codePaint, (width - 16f * scale).toInt().coerceAtLeast(48), 1.30f)
                    val boxH = layout.height + 12f * scale
                    val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = palette.codeBg }
                    canvas.drawRoundRect(RectF(x, curY, x + width, curY + boxH), 5f * scale, 5f * scale, bgPaint)
                    canvas.save()
                    canvas.translate(x + 8f * scale, curY + 6f * scale)
                    layout.draw(canvas)
                    canvas.restore()
                    curY += boxH
                }
                FormattedBodySegment.Spacer -> {
                    curY += 4f * scale
                }
            }
        }
        return (curY - startY).coerceAtLeast(10f * scale)
    }

    private fun measureFormulaBoxHeight(rawText: String, width: Float, scale: Float, palette: PaperPalette): Float {
        val paint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            typeface = mathBase
            textSize = 10.6f * scale
        }
        val cleanFormula = rawText.replace("$$", "").replace("\\[", "").replace("\\]", "").trim()
        val spanned = RichTextFormatter.buildRichSpannable(
            cleanFormula, mathBase, monoMedium, palette.codeBg, palette.codeText
        )
        val layout = buildStaticLayout(spanned, paint, (width - 26f * scale).toInt().coerceAtLeast(60), 1.35f)
        return layout.height + 16f * scale
    }

    private fun drawFormulaBox(
        canvas: Canvas,
        rawText: String,
        palette: PaperPalette,
        accentColor: Int,
        x: Float,
        y: Float,
        width: Float,
        scale: Float
    ): Float {
        val paint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = palette.textPrimary
            typeface = mathBase
            textSize = 10.6f * scale
        }
        val cleanFormula = rawText.replace("$$", "").replace("\\[", "").replace("\\]", "").trim()
        val spanned = RichTextFormatter.buildRichSpannable(
            cleanFormula, mathBase, monoMedium, palette.codeBg, palette.codeText
        )
        val layout = buildStaticLayout(
            spanned,
            paint,
            (width - 26f * scale).toInt().coerceAtLeast(60),
            1.35f,
            alignment = Layout.Alignment.ALIGN_CENTER
        )
        val boxH = layout.height + 16f * scale
        val rect = RectF(x, y, x + width, y + boxH)
        val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = palette.formulaBg }
        canvas.drawRoundRect(rect, 6f * scale, 6f * scale, bgPaint)
        val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = palette.divider
            style = Paint.Style.STROKE
            strokeWidth = 0.7f * scale
        }
        canvas.drawRoundRect(rect, 6f * scale, 6f * scale, borderPaint)
        val barPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = accentColor }
        canvas.drawRoundRect(RectF(x, y + 1f * scale, x + 3f * scale, y + boxH - 1f * scale), 1.5f * scale, 1.5f * scale, barPaint)

        canvas.save()
        canvas.translate(x + 13f * scale, y + 8f * scale)
        layout.draw(canvas)
        canvas.restore()
        return boxH
    }

    private fun computeTableColumnWidths(table: ParsedTable, totalWidth: Float, scale: Float): FloatArray {
        val colCount = table.headers.size.coerceAtLeast(1)
        val rawWeights = FloatArray(colCount) { col ->
            val headerLen = RichTextFormatter.toPlainUnicodeText(table.headers[col]).length
            val maxRowLen = table.rows.maxOfOrNull {
                RichTextFormatter.toPlainUnicodeText(it.getOrNull(col).orEmpty()).length
            } ?: 0
            maxOf(headerLen, maxRowLen, 5).coerceAtMost(32).toFloat()
        }
        val weightSum = rawWeights.sum().coerceAtLeast(1f)
        return FloatArray(colCount) { col ->
            (rawWeights[col] / weightSum * totalWidth).coerceAtLeast(36f * scale)
        }
    }

    private fun measureTableHeight(table: ParsedTable, totalWidth: Float, scale: Float, palette: PaperPalette): Float {
        val colWidths = computeTableColumnWidths(table, totalWidth, scale)
        val scaledSum = colWidths.sum().coerceAtLeast(1f)
        val finalWidths = FloatArray(colWidths.size) { colWidths[it] / scaledSum * totalWidth }

        val headerPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            typeface = sansBold
            textSize = 8.4f * scale
        }
        val cellPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            typeface = sansBase
            textSize = 8.2f * scale
        }
        val padX = 6f * scale
        val padY = 5f * scale

        var h = 0f
        val headerRowH = table.headers.indices.maxOf { col ->
            val sp = RichTextFormatter.buildRichSpannable(
                table.headers[col], mathBase, monoMedium, palette.codeBg, palette.codeText
            )
            val l = buildStaticLayout(sp, headerPaint, (finalWidths[col] - padX * 2).toInt().coerceAtLeast(24), 1.25f)
            l.height + padY * 2
        }
        h += headerRowH
        table.rows.forEach { row ->
            val rowH = table.headers.indices.maxOf { col ->
                val sp = RichTextFormatter.buildRichSpannable(
                    row.getOrNull(col).orEmpty(), mathBase, monoMedium, palette.codeBg, palette.codeText
                )
                val l = buildStaticLayout(sp, cellPaint, (finalWidths[col] - padX * 2).toInt().coerceAtLeast(24), 1.25f)
                l.height + padY * 2
            }
            h += rowH
        }
        return h
    }

    private fun drawTable(
        canvas: Canvas,
        table: ParsedTable,
        palette: PaperPalette,
        x: Float,
        y: Float,
        totalWidth: Float,
        scale: Float
    ): Float {
        val colWidths = computeTableColumnWidths(table, totalWidth, scale)
        val scaledSum = colWidths.sum().coerceAtLeast(1f)
        val finalWidths = FloatArray(colWidths.size) { colWidths[it] / scaledSum * totalWidth }

        val headerPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = palette.textPrimary
            typeface = sansBold
            textSize = 8.4f * scale
        }
        val cellPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = palette.textPrimary
            typeface = sansBase
            textSize = 8.2f * scale
        }
        val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = palette.divider
            style = Paint.Style.STROKE
            strokeWidth = 0.65f * scale
        }
        val headerBgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = palette.tableHeaderBg }
        val altBgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = palette.tableRowAltBg }
        val padX = 6f * scale
        val padY = 5f * scale

        fun alignFor(col: Int): Layout.Alignment = when (table.alignments.getOrNull(col)) {
            TableAlignment.CENTER -> Layout.Alignment.ALIGN_CENTER
            TableAlignment.RIGHT -> Layout.Alignment.ALIGN_OPPOSITE
            else -> Layout.Alignment.ALIGN_NORMAL
        }

        var curY = y
        // Header row
        val headerLayouts = table.headers.indices.map { col ->
            val sp = RichTextFormatter.buildRichSpannable(
                table.headers[col], mathBase, monoMedium, palette.codeBg, palette.codeText
            )
            buildStaticLayout(sp, headerPaint, (finalWidths[col] - padX * 2).toInt().coerceAtLeast(24), 1.25f, alignFor(col))
        }
        val headerRowH = headerLayouts.maxOf { it.height } + padY * 2
        canvas.drawRect(x, curY, x + totalWidth, curY + headerRowH, headerBgPaint)
        var cx = x
        headerLayouts.forEachIndexed { col, layout ->
            canvas.save()
            canvas.translate(cx + padX, curY + padY)
            layout.draw(canvas)
            canvas.restore()
            canvas.drawRect(cx, curY, cx + finalWidths[col], curY + headerRowH, borderPaint)
            cx += finalWidths[col]
        }
        curY += headerRowH

        // Body rows
        table.rows.forEachIndexed { rowIdx, row ->
            val layouts = table.headers.indices.map { col ->
                val sp = RichTextFormatter.buildRichSpannable(
                    row.getOrNull(col).orEmpty(), mathBase, monoMedium, palette.codeBg, palette.codeText
                )
                buildStaticLayout(sp, cellPaint, (finalWidths[col] - padX * 2).toInt().coerceAtLeast(24), 1.25f, alignFor(col))
            }
            val rowH = layouts.maxOf { it.height } + padY * 2
            if (rowIdx % 2 == 1) {
                canvas.drawRect(x, curY, x + totalWidth, curY + rowH, altBgPaint)
            }
            cx = x
            layouts.forEachIndexed { col, layout ->
                canvas.save()
                canvas.translate(cx + padX, curY + padY)
                layout.draw(canvas)
                canvas.restore()
                canvas.drawRect(cx, curY, cx + finalWidths[col], curY + rowH, borderPaint)
                cx += finalWidths[col]
            }
            curY += rowH
        }
        return curY - y
    }

    private fun drawCitationPills(
        canvas: Canvas,
        citations: List<String>,
        palette: PaperPalette,
        startX: Float,
        y: Float,
        maxX: Float,
        scale: Float
    ) {
        val chipBg = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = palette.badgeBg }
        val chipText = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = palette.badgeText
            typeface = sansBold
            textSize = 6.8f * scale
        }
        var cx = startX
        for (cite in citations.take(10)) {
            val label = "[$cite]"
            val w = chipText.measureText(label) + 9f * scale
            if (cx + w > maxX) break
            canvas.drawRoundRect(
                RectF(cx, y, cx + w, y + 12f * scale),
                4f * scale,
                4f * scale,
                chipBg
            )
            canvas.drawText(label, cx + 4.5f * scale, y + 8.5f * scale, chipText)
            cx += w + 4f * scale
        }
    }

    private fun drawFooter(
        canvas: Canvas,
        document: NotebookDocument,
        palette: PaperPalette,
        pageWidth: Float,
        pageHeight: Float,
        marginLeft: Float,
        contentWidth: Float,
        scale: Float,
        config: ExportConfig,
        pageNumber: Int,
        totalPages: Int
    ) {
        if (!config.includeSourceFooter && !config.includePageNumbers) return
        val y = pageHeight - 16f * scale
        val linePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = palette.divider
            strokeWidth = 0.6f * scale
        }
        canvas.drawLine(marginLeft, pageHeight - 28f * scale, pageWidth - 36f * scale, pageHeight - 28f * scale, linePaint)

        val footerPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = palette.textSecondary
            typeface = monoMedium
            textSize = 7.2f * scale
        }
        if (config.includeSourceFooter) {
            val footerLeft = "NoteBridge  •  ${formatShortDate(document.updatedAt)}"
            canvas.drawText(footerLeft, marginLeft, y, footerPaint)
        }
        if (config.includePageNumbers) {
            val pageText = "Page $pageNumber / $totalPages"
            val tw = footerPaint.measureText(pageText)
            canvas.drawText(pageText, pageWidth - 36f * scale - tw, y, footerPaint)
        }
    }

    private fun buildStaticLayout(
        text: CharSequence,
        paint: TextPaint,
        widthPx: Int,
        lineMult: Float,
        alignment: Layout.Alignment = Layout.Alignment.ALIGN_NORMAL
    ): StaticLayout {
        val safeWidth = widthPx.coerceAtLeast(48)
        return StaticLayout.Builder.obtain(text, 0, text.length, paint, safeWidth)
            .setAlignment(alignment)
            .setLineSpacing(0f, lineMult)
            .setIncludePad(false)
            .build()
    }

    private fun formatShortDate(millis: Long): String {
        return SimpleDateFormat("MMM d, yyyy", Locale.getDefault()).format(Date(millis))
    }
}
