package com.example

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.data.BlockRole
import com.example.data.DocumentCategory
import com.example.data.ExportConfig
import com.example.data.NotebookDocument
import com.example.data.PaperStylePreset
import com.example.data.SourceOrigin
import com.example.export.DocumentRenderer
import com.example.parser.NotebookLmParser
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class NoteBridgeRobolectricTest {

    @Test
    fun `parser handles notebooklm chat turns and citations`() {
        val result = NotebookLmParser.parse(NotebookLmParser.EXAMPLE_FORMAT_TEMPLATE)
        assertEquals(DocumentCategory.CHAT, result.suggestedCategory)
        assertTrue(result.blocks.any { it.role == BlockRole.HEADING })
        assertTrue(result.blocks.any { it.role == BlockRole.USER })
        assertTrue(result.blocks.any { it.role == BlockRole.ASSISTANT && it.citations.contains("1") })
        assertTrue(result.blocks.any { it.role == BlockRole.QUOTE })
    }

    @Test
    fun `parser handles json conversation import`() {
        val json = """
            {
              "title": "Energy Study",
              "messages": [
                {"role": "user", "text": "What changed in trial 2?"},
                {"role": "assistant", "text": "Efficiency rose 14% [2].", "citations": ["2", "4"]}
              ]
            }
        """.trimIndent()
        val parsed = NotebookLmParser.parse(json)
        assertEquals("Energy Study", parsed.suggestedTitle)
        assertEquals(DocumentCategory.CHAT, parsed.suggestedCategory)
        assertEquals(2, parsed.blocks.size)
        assertEquals(listOf("2", "4"), parsed.blocks[1].citations)
    }

    @Test
    fun `parser handles html report import`() {
        val html = """
            <html><body>
              <h1>Clinical Brief</h1>
              <p>Summary of Phase 2 outcomes [1].</p>
              <ul><li>Primary endpoint met</li><li>Zero severe events</li></ul>
            </body></html>
        """.trimIndent()
        val parsed = NotebookLmParser.parse(html)
        assertTrue(parsed.blocks.any { it.role == BlockRole.HEADING && it.text.contains("Clinical Brief") })
        assertTrue(parsed.blocks.any { it.citations.contains("1") })
    }

    @Test
    fun `renderer generates png previews long scroll and samsung text`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val renderer = DocumentRenderer(context)
        val parsed = NotebookLmParser.parse(NotebookLmParser.EXAMPLE_FORMAT_TEMPLATE)
        val doc = NotebookDocument(
            id = 1L,
            title = parsed.suggestedTitle,
            notebookName = "Q3 Research",
            category = parsed.suggestedCategory,
            rawText = NotebookLmParser.EXAMPLE_FORMAT_TEMPLATE,
            sourceOrigin = SourceOrigin.MANUAL,
            createdAt = 1_700_000_000_000L,
            updatedAt = 1_700_000_000_000L,
            isPinned = false,
            totalBlocks = parsed.blocks.size,
            selectedBlocks = parsed.blocks.size
        )
        val config = ExportConfig(stylePreset = PaperStylePreset.SPEN_MARGIN)

        val previews = renderer.renderPreviewBitmaps(doc, parsed.blocks, config)
        assertTrue(previews.isNotEmpty())
        assertTrue(previews.first().width > 0 && previews.first().height > 0)

        val longScroll = renderer.renderLongScrollPng(doc, parsed.blocks, config)
        assertTrue(longScroll.width == 1080 && longScroll.height >= 720)

        val text = renderer.buildPlainTextForSamsungNotes(doc, parsed.blocks, config)
        assertTrue(text.contains("PROMPT"))
        assertTrue(text.contains("NOTEBOOKLM"))
        assertTrue(text.contains("[1]"))
    }

    @Test
    fun `parser preserves nested indentation tables formulas and chemical reactions`() {
        val sample = """
            # Chemistry & Physics Notes

            - Parent point
              - Nested child with **bold** and `code`
                - Deep sub-point with α, β, ΔT and Ω

            | Material | Formula | Mass |
            | :--- | :---: | ---: |
            | Water | H_2O | 18.0 g/mol |
            | Sulfuric Acid | \ce{H2SO4} | 98.1 g/mol |

            ${'$'}${'$'}E = \frac{1}{2} m v^2 + \sum_{i=1}^{n} \Delta \phi_i${'$'}${'$'}

            \ce{2H2 + O2 -> 2H2O}
        """.trimIndent()

        val parsed = NotebookLmParser.parse(sample)
        assertTrue(parsed.blocks.any { it.role == BlockRole.HEADING })
        val listBlock = parsed.blocks.firstOrNull { it.role == BlockRole.LIST }
        assertTrue(listBlock != null && listBlock.text.contains("  - Nested child"))
        assertTrue(listBlock != null && listBlock.text.contains("    - Deep sub-point"))
        assertTrue(parsed.blocks.any { it.role == BlockRole.TABLE })
        assertTrue(parsed.blocks.count { it.role == BlockRole.FORMULA } >= 2)
    }

    @Test
    fun `rich formatter converts latex chemistry greek symbols and unicode subscripts`() {
        val mathPlain = com.example.parser.RichTextFormatter.toPlainUnicodeText(
            """${'$'}${'$'}\alpha + \beta = \frac{1}{2} \sqrt{x^2 + y^2} \approx \Delta \Omega${'$'}${'$'}"""
        )
        assertTrue(mathPlain.contains("α"))
        assertTrue(mathPlain.contains("β"))
        assertTrue(mathPlain.contains("½"))
        assertTrue(mathPlain.contains("√"))
        assertTrue(mathPlain.contains("x²"))
        assertTrue(mathPlain.contains("≈"))
        assertTrue(mathPlain.contains("Δ"))
        assertTrue(mathPlain.contains("Ω"))

        val chemPlain = com.example.parser.RichTextFormatter.toPlainUnicodeText(
            """\ce{2Fe^{3+} + SO4^{2-} <=> Fe2(SO4)3}"""
        )
        assertTrue(chemPlain.contains("⇌"))
        assertTrue(chemPlain.contains("³⁺"))
        assertTrue(chemPlain.contains("₄"))
        assertTrue(chemPlain.contains("²⁻"))
        assertTrue(chemPlain.contains("₂"))
        assertTrue(chemPlain.contains("₃"))

        val table = com.example.parser.RichTextFormatter.parseTable(
            """
            | Col A | Col B | Col C |
            | :--- | :---: | ---: |
            | \alpha | x^2 | H_2O |
            """.trimIndent()
        )
        assertEquals(3, table?.headers?.size)
        assertEquals(com.example.parser.TableAlignment.LEFT, table?.alignments?.get(0))
        assertEquals(com.example.parser.TableAlignment.CENTER, table?.alignments?.get(1))
        assertEquals(com.example.parser.TableAlignment.RIGHT, table?.alignments?.get(2))
        assertEquals(1, table?.rows?.size)
    }

    @Test
    fun `renderer draws tables formulas greek symbols and indented lists cleanly`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val renderer = DocumentRenderer(context)
        val parsed = NotebookLmParser.parse(NotebookLmParser.EXAMPLE_FORMAT_TEMPLATE)
        val doc = NotebookDocument(
            id = 2L,
            title = parsed.suggestedTitle,
            notebookName = "Electrochemistry",
            category = parsed.suggestedCategory,
            rawText = NotebookLmParser.EXAMPLE_FORMAT_TEMPLATE,
            sourceOrigin = SourceOrigin.MANUAL,
            createdAt = 1_700_000_000_000L,
            updatedAt = 1_700_000_000_000L,
            isPinned = false,
            totalBlocks = parsed.blocks.size,
            selectedBlocks = parsed.blocks.size
        )
        val config = ExportConfig(stylePreset = PaperStylePreset.EDITORIAL_IVORY)

        val previews = renderer.renderPreviewBitmaps(doc, parsed.blocks, config)
        assertTrue(previews.isNotEmpty())
        val plainText = renderer.buildPlainTextForSamsungNotes(doc, parsed.blocks, config)
        assertTrue(plainText.contains("│"))
        assertTrue(plainText.contains("◦"))
        assertTrue(plainText.contains("ΔT"))
        assertTrue(plainText.contains("∇"))
        assertTrue(plainText.contains("⇌"))
    }
}
