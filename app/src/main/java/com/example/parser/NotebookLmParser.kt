package com.example.parser

import android.text.Html
import com.example.data.BlockRole
import com.example.data.ContentBlock
import com.example.data.DocumentCategory
import org.json.JSONArray
import org.json.JSONObject

data class ParsedDocumentResult(
    val suggestedTitle: String,
    val suggestedCategory: DocumentCategory,
    val blocks: List<ContentBlock>
)

object NotebookLmParser {

    const val EXAMPLE_FORMAT_TEMPLATE = """# Q3 Research Synthesis Briefing

You: What are the three most important findings from the uploaded field studies?

NotebookLM: Based on your uploaded sources, three major themes stand out:
- Battery thermal drift decreased by 18% when ceramic separators were introduced [1][3].
- Field technicians preferred modular clip-on sensors over soldered arrays because replacement took under 4 minutes [2].
- Nighttime calibration logs showed noticeably fewer false positives in humid coastal sites [4].

You: Summarize the open risks we should review before pilot launch.

NotebookLM: Two risks remain unresolved across the design reviews [2][5]:
1. Cold-weather gasket compression has only been tested down to -5°C rather than the target -20°C spec.
2. Firmware rollout scripts still lack automatic rollback checks during intermittent cellular drops.

> Key Takeaway: Prioritize thermal gasket validation and offline-safe firmware updates ahead of the regional pilot."""

    private val rolePrefixRegex = Regex(
        """^(?:\*{0,2}|#{1,3}\s*)(You|User|Me|Prompt|Question|Q|NotebookLM|Assistant|AI|Model|Answer|Response|A)(?:\*{0,2})\s*[:\-–]\s*(.*)$""",
        RegexOption.IGNORE_CASE
    )
    private val headingRegex = Regex("""^#{1,4}\s+(.+)$""")
    private val bulletRegex = Regex("""^[-*•]\s+(.+)$""")
    private val numberedRegex = Regex("""^\d+[.)]\s+(.+)$""")
    private val quoteRegex = Regex("""^>\s*(.+)$""")
    private val citationRegex = Regex("""\[(\d+(?:\s*,\s*\d+)*)]""")
    private val timestampInlineRegex = Regex("""\((\d{1,2}:\d{2}(?:\s?[APMapm]{2})?)\)""")

    fun parse(rawInput: String, preferredCategory: DocumentCategory? = null): ParsedDocumentResult {
        val cleaned = preprocessInput(rawInput)
        if (cleaned.isBlank()) {
            return ParsedDocumentResult(
                suggestedTitle = "Untitled Import",
                suggestedCategory = preferredCategory ?: DocumentCategory.NOTE,
                blocks = emptyList()
            )
        }

        // 1. Try structured JSON import first
        if (cleaned.startsWith("{") || cleaned.startsWith("[")) {
            val jsonParsed = tryParseJson(cleaned)
            if (jsonParsed != null && jsonParsed.blocks.isNotEmpty()) {
                return if (preferredCategory != null) {
                    jsonParsed.copy(suggestedCategory = preferredCategory)
                } else {
                    jsonParsed
                }
            }
        }

        // 2. Parse line-by-line Markdown / NotebookLM copy-paste
        val lines = cleaned.replace("\r\n", "\n").replace("\r", "\n").split("\n")
        val blocks = mutableListOf<ContentBlock>()
        var detectedTitle: String? = null

        var activeRole: BlockRole? = null
        var activeBuffer = StringBuilder()
        var activeTimestamp: String? = null

        fun flushBuffer() {
            val body = activeBuffer.toString().trim()
            if (body.isNotEmpty()) {
                val role = activeRole ?: inferParagraphRole(body)
                val citations = extractCitations(body)
                blocks.add(
                    ContentBlock(
                        orderIndex = blocks.size,
                        role = role,
                        text = cleanMarkdownEmphasis(body),
                        citations = citations,
                        timestampLabel = activeTimestamp,
                        isSelected = true
                    )
                )
            }
            activeBuffer = StringBuilder()
            activeRole = null
            activeTimestamp = null
        }

        for (rawLine in lines) {
            val line = rawLine.trimEnd()
            val trimmed = line.trim()

            if (trimmed.isEmpty()) {
                if (activeRole == BlockRole.USER || activeRole == BlockRole.ASSISTANT || activeRole == BlockRole.LIST) {
                    // Keep paragraphs within the same turn if separated by one blank line only when role was explicitly tagged
                    if (activeBuffer.isNotEmpty() && !activeBuffer.endsWith("\n\n")) {
                        activeBuffer.append("\n\n")
                    }
                } else {
                    flushBuffer()
                }
                continue
            }

            // Explicit turn marker: You: / NotebookLM: / Q: / A:
            val roleMatch = rolePrefixRegex.matchEntire(trimmed)
            if (roleMatch != null) {
                flushBuffer()
                val speaker = roleMatch.groupValues[1].lowercase()
                val rest = roleMatch.groupValues[2].trim()
                val tsMatch = timestampInlineRegex.find(rest)
                activeTimestamp = tsMatch?.groupValues?.get(1)
                activeRole = when (speaker) {
                    "you", "user", "me", "prompt", "question", "q" -> BlockRole.USER
                    else -> BlockRole.ASSISTANT
                }
                if (rest.isNotEmpty()) {
                    activeBuffer.append(rest.replace(timestampInlineRegex, "").trim())
                }
                continue
            }

            // Markdown Heading
            val headingMatch = headingRegex.matchEntire(trimmed)
            if (headingMatch != null) {
                flushBuffer()
                val headingText = cleanMarkdownEmphasis(headingMatch.groupValues[1].trim())
                if (detectedTitle == null && headingText.length <= 90) {
                    detectedTitle = headingText
                }
                blocks.add(
                    ContentBlock(
                        orderIndex = blocks.size,
                        role = BlockRole.HEADING,
                        text = headingText,
                        citations = extractCitations(headingText),
                        isSelected = true
                    )
                )
                continue
            }

            // Blockquote
            val quoteMatch = quoteRegex.matchEntire(trimmed)
            if (quoteMatch != null) {
                if (activeRole == BlockRole.QUOTE) {
                    activeBuffer.append("\n").append(quoteMatch.groupValues[1].trim())
                } else {
                    flushBuffer()
                    activeRole = BlockRole.QUOTE
                    activeBuffer.append(quoteMatch.groupValues[1].trim())
                }
                continue
            }

            // List item
            val isBullet = bulletRegex.matches(trimmed) || numberedRegex.matches(trimmed)
            if (isBullet && activeRole != BlockRole.ASSISTANT && activeRole != BlockRole.USER) {
                if (activeRole != BlockRole.LIST) {
                    flushBuffer()
                    activeRole = BlockRole.LIST
                }
                if (activeBuffer.isNotEmpty()) activeBuffer.append("\n")
                activeBuffer.append(trimmed)
                continue
            }

            // Regular continuation line
            if (activeBuffer.isNotEmpty() && !activeBuffer.endsWith("\n")) {
                activeBuffer.append("\n")
            }
            activeBuffer.append(trimmed)
        }
        flushBuffer()

        // Trim any accidental trailing blank newlines inside block text
        val normalizedBlocks = blocks.mapIndexed { idx, block ->
            block.copy(
                orderIndex = idx,
                text = block.text.replace(Regex("\n{3,}"), "\n\n").trim()
            )
        }.filter { it.text.isNotBlank() }

        val chatTurns = normalizedBlocks.count { it.role == BlockRole.USER || it.role == BlockRole.ASSISTANT }
        val headingCount = normalizedBlocks.count { it.role == BlockRole.HEADING }

        val inferredCategory = preferredCategory ?: when {
            chatTurns >= 2 -> DocumentCategory.CHAT
            headingCount >= 2 || normalizedBlocks.sumOf { it.text.length } > 700 -> DocumentCategory.REPORT
            else -> DocumentCategory.NOTE
        }

        val finalTitle = detectedTitle ?: deriveTitle(normalizedBlocks, inferredCategory)

        return ParsedDocumentResult(
            suggestedTitle = finalTitle,
            suggestedCategory = inferredCategory,
            blocks = normalizedBlocks
        )
    }

    fun extractCitations(text: String): List<String> {
        val found = linkedSetOf<String>()
        citationRegex.findAll(text).forEach { match ->
            match.groupValues[1]
                .split(",")
                .map { it.trim() }
                .filter { it.isNotEmpty() }
                .forEach { found.add(it) }
        }
        return found.toList()
    }

    private fun preprocessInput(raw: String): String {
        val trimmed = raw.trim()
        // If HTML document or markup snippet, convert cleanly to structured text
        if (looksLikeHtml(trimmed)) {
            val cleanedHtml = trimmed
                .replace(Regex("<script[\\s\\S]*?</script>", RegexOption.IGNORE_CASE), "")
                .replace(Regex("<style[\\s\\S]*?</style>", RegexOption.IGNORE_CASE), "")
                .replace(Regex("<h[1-3][^>]*>", RegexOption.IGNORE_CASE), "\n\n## ")
                .replace(Regex("</h[1-3]>", RegexOption.IGNORE_CASE), "\n\n")
                .replace(Regex("<li[^>]*>", RegexOption.IGNORE_CASE), "\n- ")
                .replace(Regex("</li>", RegexOption.IGNORE_CASE), "")
                .replace(Regex("<blockquote[^>]*>", RegexOption.IGNORE_CASE), "\n\n> ")
                .replace(Regex("</blockquote>", RegexOption.IGNORE_CASE), "\n\n")
                .replace(Regex("</p>", RegexOption.IGNORE_CASE), "\n\n")
                .replace(Regex("<br\\s*/?>", RegexOption.IGNORE_CASE), "\n")
            return Html.fromHtml(cleanedHtml, Html.FROM_HTML_MODE_LEGACY).toString().trim()
        }
        return trimmed
    }

    private fun looksLikeHtml(text: String): Boolean {
        return Regex("<(html|body|div|p|h[1-3]|ul|ol|li|article|section|br)\\b", RegexOption.IGNORE_CASE)
            .containsMatchIn(text)
    }

    private fun tryParseJson(jsonText: String): ParsedDocumentResult? {
        return runCatching {
            val blocks = mutableListOf<ContentBlock>()
            var title: String? = null
            val array = when {
                jsonText.startsWith("[") -> JSONArray(jsonText)
                else -> {
                    val obj = JSONObject(jsonText)
                    title = obj.optString("title").takeIf { it.isNotBlank() }
                        ?: obj.optString("name").takeIf { it.isNotBlank() }
                    obj.optJSONArray("messages")
                        ?: obj.optJSONArray("conversation")
                        ?: obj.optJSONArray("turns")
                        ?: obj.optJSONArray("notes")
                        ?: obj.optJSONArray("sections")
                        ?: obj.optJSONArray("items")
                        ?: JSONArray().apply { put(obj) }
                }
            }

            for (i in 0 until array.length()) {
                val item = array.optJSONObject(i) ?: continue
                val text = item.optString("text")
                    .ifBlank { item.optString("content") }
                    .ifBlank { item.optString("body") }
                    .ifBlank { item.optString("message") }
                    .ifBlank { item.optString("response") }
                    .trim()
                if (text.isBlank()) continue

                val roleRaw = item.optString("role")
                    .ifBlank { item.optString("speaker") }
                    .ifBlank { item.optString("author") }
                    .ifBlank { item.optString("type") }
                    .lowercase()

                val role = when {
                    roleRaw.contains("user") || roleRaw.contains("human") || roleRaw == "you" || roleRaw == "prompt" -> BlockRole.USER
                    roleRaw.contains("assistant") || roleRaw.contains("model") || roleRaw.contains("ai") || roleRaw.contains("notebook") -> BlockRole.ASSISTANT
                    roleRaw.contains("head") || roleRaw.contains("title") -> BlockRole.HEADING
                    roleRaw.contains("quote") -> BlockRole.QUOTE
                    else -> BlockRole.NOTE
                }

                val jsonCitations = mutableListOf<String>()
                item.optJSONArray("citations")?.let { cArr ->
                    for (c in 0 until cArr.length()) {
                        cArr.optString(c).takeIf { it.isNotBlank() }?.let { jsonCitations.add(it) }
                    }
                }
                val combinedCitations = (jsonCitations + extractCitations(text)).distinct()
                val ts = item.optString("timestamp").takeIf { it.isNotBlank() }

                blocks.add(
                    ContentBlock(
                        orderIndex = blocks.size,
                        role = role,
                        text = cleanMarkdownEmphasis(text),
                        citations = combinedCitations,
                        timestampLabel = ts,
                        isSelected = true
                    )
                )
            }

            val hasChat = blocks.any { it.role == BlockRole.USER || it.role == BlockRole.ASSISTANT }
            val category = if (hasChat) DocumentCategory.CHAT else DocumentCategory.REPORT
            ParsedDocumentResult(
                suggestedTitle = title ?: deriveTitle(blocks, category),
                suggestedCategory = category,
                blocks = blocks
            )
        }.getOrNull()
    }

    private fun inferParagraphRole(body: String): BlockRole {
        val lines = body.lines().filter { it.isNotBlank() }
        if (lines.size >= 2 && lines.all { bulletRegex.matches(it.trim()) || numberedRegex.matches(it.trim()) }) {
            return BlockRole.LIST
        }
        return BlockRole.NOTE
    }

    private fun cleanMarkdownEmphasis(text: String): String {
        return text
            .replace(Regex("""\*\*(.+?)\*\*"""), "$1")
            .replace(Regex("""__(.+?)__"""), "$1")
            .replace(Regex("""`([^`]+)`"""), "$1")
            .trim()
    }

    private fun deriveTitle(blocks: List<ContentBlock>, category: DocumentCategory): String {
        val candidate = blocks.firstOrNull { it.role == BlockRole.HEADING }?.text
            ?: blocks.firstOrNull { it.role == BlockRole.USER }?.text
            ?: blocks.firstOrNull()?.text
            ?: return "Untitled ${category.label}"
        val singleLine = candidate.lines().firstOrNull()?.trim().orEmpty()
        return if (singleLine.length > 56) {
            singleLine.take(53).trimEnd() + "…"
        } else {
            singleLine.ifBlank { "Untitled ${category.label}" }
        }
    }
}
