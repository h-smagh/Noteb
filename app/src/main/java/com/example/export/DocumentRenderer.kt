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
    val textPrimary: Int,
    val textSecondary: Int,
    val accent: Int,
    val accentUser: Int,
    val accentQuote: Int,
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
        textPrimary = Color.parseColor("#171C26"),
        textSecondary = Color.parseColor("#586274"),
        accent = Color.parseColor("#192B51"),
        accentUser = Color.parseColor("#2E54A3"),
        accentQuote = Color.parseColor("#A65E18"),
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
        textPrimary = Color.parseColor("#111622"),
        textSecondary = Color.parseColor("#525D70"),
        accent = Color.parseColor("#1F4391"),
        accentUser = Color.parseColor("#2E7459"),
        accentQuote = Color.parseColor("#9E5C1B"),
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
        textPrimary = Color.parseColor("#161C27"),
        textSecondary = Color.parseColor("#5B6577"),
        accent = Color.parseColor("#192B51"),
        accentUser = Color.parseColor("#2E54A3"),
        accentQuote = Color.parseColor("#A65E18"),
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
        textPrimary = Color.parseColor("#EEECE6"),
        textSecondary = Color.parseColor("#9FA9BC"),
        accent = Color.parseColor("#739BF0"),
        accentUser = Color.parseColor("#77C8A6"),
        accentQuote = Color.parseColor("#F0B473"),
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
                    sb.appendLine("## ${block.text}")
                    sb.appendLine()
                }
                BlockRole.USER -> {
                    val ts = if (config.includeTimestamps && !block.timestampLabel.isNullOrBlank()) {
                        " (${block.timestampLabel})"
                    } else ""
                    sb.appendLine("PROMPT$ts:")
                    sb.appendLine(block.text)
                    sb.appendLine()
                }
                BlockRole.ASSISTANT -> {
                    val ts = if (config.includeTimestamps && !block.timestampLabel.isNullOrBlank()) {
                        " (${block.timestampLabel})"
                    } else ""
                    sb.appendLine("NOTEBOOKLM$ts:")
                    sb.appendLine(block.text)
                    if (config.includeCitations && block.citations.isNotEmpty()) {
                        sb.appendLine("Sources: ${block.citations.joinToString(" ") { "[$it]" }}")
                    }
                    sb.appendLine()
                }
                BlockRole.QUOTE -> {
                    block.text.lines().forEach { line -> sb.appendLine("│ $line") }
                    sb.appendLine()
                }
                BlockRole.LIST -> {
                    sb.appendLine(block.text)
                    sb.appendLine()
                }
                BlockRole.NOTE -> {
                    sb.appendLine(block.text)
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
        val paragraphs = block.text.split(Regex("\n+")).filter { it.isNotBlank() }
        if (paragraphs.size <= 1) {
            // Chunk by approximate sentence/character count
            val chunkSize = 520
            return block.text.chunked(chunkSize).mapIndexed { index, chunk ->
                block.copy(
                    text = chunk.trim(),
                    citations = if (index == 0) block.citations else emptyList()
                )
            }
        }
        val chunks = mutableListOf<ContentBlock>()
        val builder = StringBuilder()
        var first = true
        for (p in paragraphs) {
            val candidate = if (builder.isEmpty()) p else "$builder\n\n$p"
            val testH = measureBlockHeight(block.copy(text = candidate), contentWidth, scale, config)
            if (builder.isNotEmpty() && testH > maxHeight) {
                chunks.add(
                    block.copy(
                        text = builder.toString().trim(),
                        citations = if (first) block.citations else emptyList()
                    )
                )
                first = false
                builder.clear()
                builder.append(p)
            } else {
                if (builder.isNotEmpty()) builder.append("\n\n")
                builder.append(p)
            }
        }
        if (builder.isNotEmpty()) {
            chunks.add(
                block.copy(
                    text = builder.toString().trim(),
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
        return when (block.role) {
            BlockRole.HEADING -> {
                val paint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                    typeface = serifBold
                    textSize = 13.5f * scale
                }
                val layout = buildStaticLayout(block.text, paint, contentWidth.toInt().coerceAtLeast(100), 1.22f)
                8f * scale + layout.height + 8f * scale
            }
            BlockRole.USER, BlockRole.ASSISTANT -> {
                val innerWidth = (contentWidth - 28f * scale).toInt().coerceAtLeast(80)
                val bodyPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                    typeface = sansBase
                    textSize = 9.8f * scale
                }
                val layout = buildStaticLayout(block.text, bodyPaint, innerWidth, 1.38f)
                val citationsH = if (config.includeCitations && block.citations.isNotEmpty()) 18f * scale else 0f
                10f * scale + 15f * scale + layout.height + citationsH + 11f * scale
            }
            BlockRole.QUOTE -> {
                val innerWidth = (contentWidth - 24f * scale).toInt().coerceAtLeast(80)
                val bodyPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                    typeface = Typeface.create(serifBase, Typeface.ITALIC)
                    textSize = 10f * scale
                }
                val layout = buildStaticLayout(block.text, bodyPaint, innerWidth, 1.38f)
                10f * scale + layout.height + 10f * scale
            }
            BlockRole.LIST, BlockRole.NOTE -> {
                val bodyPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                    typeface = sansBase
                    textSize = 9.8f * scale
                }
                val layout = buildStaticLayout(block.text, bodyPaint, (contentWidth - 4f * scale).toInt().coerceAtLeast(80), 1.40f)
                val citationsH = if (config.includeCitations && block.citations.isNotEmpty()) 18f * scale else 0f
                4f * scale + layout.height + citationsH + 4f * scale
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
                val layout = buildStaticLayout(block.text, paint, contentWidth.toInt().coerceAtLeast(100), 1.22f)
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

                val bodyPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = palette.textPrimary
                    typeface = sansBase
                    textSize = 9.8f * scale
                }
                val innerWidth = (contentWidth - 28f * scale).toInt().coerceAtLeast(80)
                val bodyLayout = buildStaticLayout(block.text, bodyPaint, innerWidth, 1.38f)
                canvas.save()
                canvas.translate(x + 13f * scale, y + 23f * scale)
                bodyLayout.draw(canvas)
                canvas.restore()

                if (config.includeCitations && block.citations.isNotEmpty()) {
                    drawCitationPills(
                        canvas = canvas,
                        citations = block.citations,
                        palette = palette,
                        startX = x + 13f * scale,
                        y = y + 28f * scale + bodyLayout.height,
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

                val bodyPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = palette.textPrimary
                    typeface = Typeface.create(serifBase, Typeface.ITALIC)
                    textSize = 10f * scale
                }
                val layout = buildStaticLayout(block.text, bodyPaint, (contentWidth - 24f * scale).toInt().coerceAtLeast(80), 1.38f)
                canvas.save()
                canvas.translate(x + 13f * scale, y + 9f * scale)
                layout.draw(canvas)
                canvas.restore()
            }

            BlockRole.LIST, BlockRole.NOTE -> {
                val bodyPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = palette.textPrimary
                    typeface = sansBase
                    textSize = 9.8f * scale
                }
                val layout = buildStaticLayout(block.text, bodyPaint, (contentWidth - 4f * scale).toInt().coerceAtLeast(80), 1.40f)
                canvas.save()
                canvas.translate(x, y + 3f * scale)
                layout.draw(canvas)
                canvas.restore()

                if (config.includeCitations && block.citations.isNotEmpty()) {
                    drawCitationPills(
                        canvas = canvas,
                        citations = block.citations,
                        palette = palette,
                        startX = x,
                        y = y + 8f * scale + layout.height,
                        maxX = x + contentWidth,
                        scale = scale
                    )
                }
            }
        }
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

    private fun buildStaticLayout(text: String, paint: TextPaint, widthPx: Int, lineMult: Float): StaticLayout {
        val safeWidth = widthPx.coerceAtLeast(48)
        return StaticLayout.Builder.obtain(text, 0, text.length, paint, safeWidth)
            .setAlignment(Layout.Alignment.ALIGN_NORMAL)
            .setLineSpacing(0f, lineMult)
            .setIncludePad(false)
            .build()
    }

    private fun formatShortDate(millis: Long): String {
        return SimpleDateFormat("MMM d, yyyy", Locale.getDefault()).format(Date(millis))
    }
}
