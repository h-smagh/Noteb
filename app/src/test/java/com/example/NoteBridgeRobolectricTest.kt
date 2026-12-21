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
    fun `web capture validator allows only https notebooklm links`() {
        val valid = com.example.capture.WebCaptureHelper.validateNotebookUrl(
            "https://notebooklm.google.com/notebook/abc-123"
        )
        assertTrue(valid is com.example.capture.UrlValidationResult.Valid)

        val validNotebookDomain = com.example.capture.WebCaptureHelper.validateNotebookUrl(
            "https://notebook.google.com/notebook/138f4188-e70c-44a4-b32d-bcd1466bb45c."
        )
        assertTrue(validNotebookDomain is com.example.capture.UrlValidationResult.Valid)
        assertEquals(
            "https://notebook.google.com/notebook/138f4188-e70c-44a4-b32d-bcd1466bb45c",
            (validNotebookDomain as com.example.capture.UrlValidationResult.Valid).normalizedUrl
        )

        val httpRejected = com.example.capture.WebCaptureHelper.validateNotebookUrl(
            "http://notebooklm.google.com/notebook/abc-123"
        )
        assertTrue(httpRejected is com.example.capture.UrlValidationResult.Invalid)

        val jsRejected = com.example.capture.WebCaptureHelper.validateNotebookUrl(
            "javascript:alert(1)"
        )
        assertTrue(jsRejected is com.example.capture.UrlValidationResult.Invalid)

        val otherHostRejected = com.example.capture.WebCaptureHelper.validateNotebookUrl(
            "https://example.com/notebook/abc-123"
        )
        assertTrue(otherHostRejected is com.example.capture.UrlValidationResult.Invalid)
    }

    @Test
    fun `web capture parses extracted dom json and filters noise`() {
        val jsEncoded = org.json.JSONObject.quote(
            """
            {
              "title": "Climate Study Notes",
              "url": "https://notebooklm.google.com/notebook/xyz",
              "requiresLogin": false,
              "selectedText": "Selected paragraph [2].",
              "blocks": [
                {"role": "HEADING", "text": "Key Findings"},
                {"role": "NOTE", "text": "Copy"},
                {"role": "ASSISTANT", "text": "Solar capacity rose 22% [1]."}
              ],
              "fallbackText": ""
            }
            """.trimIndent()
        )
        val payload = com.example.capture.WebCaptureHelper.parseEvaluationResult(
            rawJsResult = jsEncoded,
            fallbackUrl = "https://notebooklm.google.com/notebook/xyz",
            selectionOnly = false
        )
        assertEquals("Climate Study Notes", payload?.title)
        assertEquals(2, payload?.blocks?.size)
        assertEquals(listOf("1"), payload?.blocks?.get(1)?.citations)

        val selectionPayload = com.example.capture.WebCaptureHelper.parseEvaluationResult(
            rawJsResult = jsEncoded,
            fallbackUrl = "https://notebooklm.google.com/notebook/xyz",
            selectionOnly = true
        )
        assertEquals(1, selectionPayload?.blocks?.size)
        assertEquals(listOf("2"), selectionPayload?.blocks?.first()?.citations)
    }
}
