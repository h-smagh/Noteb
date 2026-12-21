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

    const val EXAMPLE_FORMAT_TEMPLATE = """# Electrochemistry & Thermal Drift Briefing

You: Summarize the thermal drift findings, governing equation, and cell reaction.

NotebookLM: Based on your uploaded lab reports, three major themes stand out:
- **Thermal drift** dropped by 18% with ceramic separators [1][3]:
  - Peak ΔT stayed below **4.2 °C** during 2C fast charge
    - Ambient baseline: 25 °C ± 0.5 °C
  - Impedance growth fell to `0.12 Ω·cm²` after 500 cycles
- **Modular clip-on sensors** cut swap time under 4 minutes [2].

| Separator | ΔT (°C) | Drift (μV/h) | Cycle Life |
| :--- | :---: | :---: | ---: |
| Standard PP | 9.4 | 142 | 380 |
| Ceramic Al_2O_3 | 4.2 | 61 | 820 |

Governing heat-flux approximation:
${'$'}${'$'}q = -k \nabla T + \frac{\Delta H}{\alpha \cdot \tau}${'$'}${'$'}

Balanced cathode equilibrium reaction:
\ce{Li_{1-x}CoO2 + xLi+ + xe- <=> LiCoO2}

> Key Takeaway: Validate cold-weather gasket compression down to -20 °C before regional pilot launch."""

    private val rolePrefixRegex = Regex(
        """^(?:\*{0,2}|#{1,3}\s*)(You|User|Me|Prompt|Question|Q|NotebookLM|Assistant|AI|Model|Answer|Response|A)(?:\*{0,2})\s*[:\-–]\s*(.*)$""",
        RegexOption.IGNORE_CASE
    )
    private val headingRegex = Regex("""^#{1,4}\s+(.+)$""")
    private val bulletRegex = Regex("""^[ \t]*[-*•◦▪‣]\s+(.+)$""")
    private val numberedRegex = Regex("""^[ \t]*(?:\d+|[a-zA-Z]|[ivxIVX]{1,4})[.)]\s+(.+)$""")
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

        // 2. Parse line-by-line Markdown / NotebookLM copy-paste while preserving indentation & rich syntax
        val lines = cleaned.replace("\r\n", "\n").replace("\r", "\n").split("\n")
        val blocks = mutableListOf<ContentBlock>()
        var detectedTitle: String? = null

        var activeRole: BlockRole? = null
        var activeBuffer = StringBuilder()
        var activeTimestamp: String? = null

        fun flushBuffer() {
            val body = activeBuffer.toString().trim('\n', '\r')
            if (body.isNotBlank()) {
                val role = activeRole ?: inferParagraphRole(body)
                val citations = extractCitations(body)
                blocks.add(
                    ContentBlock(
                        orderIndex = blocks.size,
                        role = role,
                        text = if (role == BlockRole.HEADING) cleanMarkdownForPlainTitle(body) else body.trimEnd(),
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

        var i = 0
        while (i < lines.size) {
            val line = lines[i].trimEnd()
            val trimmed = line.trim()

            if (trimmed.isEmpty()) {
                if (activeRole == BlockRole.USER || activeRole == BlockRole.ASSISTANT) {
                    if (activeBuffer.isNotEmpty() && !activeBuffer.endsWith("\n\n")) {
                        activeBuffer.append("\n\n")
                    }
                } else {
                    flushBuffer()
                }
                i++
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
                i++
                continue
            }

            // Markdown Heading
            val headingMatch = headingRegex.matchEntire(trimmed)
            if (headingMatch != null) {
                flushBuffer()
                val headingText = headingMatch.groupValues[1].trim()
                val plainHeading = cleanMarkdownForPlainTitle(headingText)
                if (detectedTitle == null && plainHeading.length <= 90) {
                    detectedTitle = plainHeading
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
                i++
                continue
            }

            // Multi-line display formula $$...$$ or \[...\]
            if (trimmed == "$$" || trimmed == "\\[" ||
                (trimmed.startsWith("$$") && !trimmed.drop(2).contains("$$")) ||
                (trimmed.startsWith("\\[") && !trimmed.contains("\\]"))
            ) {
                val closer = if (trimmed.startsWith("\\[")) "\\]" else "$$"
                val fLines = mutableListOf(line)
                i++
                while (i < lines.size) {
                    val fLine = lines[i].trimEnd()
                    fLines.add(fLine)
                    val fTrim = fLine.trim()
                    i++
                    if (fTrim == closer || fTrim.endsWith(closer)) break
                }
                val formulaText = fLines.joinToString("\n").trim()
                if (activeRole == BlockRole.USER || activeRole == BlockRole.ASSISTANT) {
                    if (activeBuffer.isNotEmpty() && !activeBuffer.endsWith("\n")) activeBuffer.append("\n")
                    activeBuffer.append(formulaText)
                } else {
                    flushBuffer()
                    blocks.add(
                        ContentBlock(
                            orderIndex = blocks.size,
                            role = BlockRole.FORMULA,
                            text = formulaText,
                            citations = extractCitations(formulaText),
                            isSelected = true
                        )
                    )
                }
                continue
            }

            // Markdown Table block: header row + separator row
            if (i + 1 < lines.size &&
                RichTextFormatter.looksLikeTableRow(lines[i]) &&
                RichTextFormatter.isTableSeparatorLine(lines[i + 1])
            ) {
                val tableLines = mutableListOf(lines[i].trim(), lines[i + 1].trim())
                i += 2
                while (i < lines.size && lines[i].trim().isNotEmpty() && lines[i].contains('|')) {
                    tableLines.add(lines[i].trim())
                    i++
                }
                val tableText = tableLines.joinToString("\n")
                if (activeRole == BlockRole.USER || activeRole == BlockRole.ASSISTANT) {
                    if (activeBuffer.isNotEmpty() && !activeBuffer.endsWith("\n\n")) {
                        activeBuffer.append(if (activeBuffer.endsWith("\n")) "\n" else "\n\n")
                    }
                    activeBuffer.append(tableText)
                } else {
                    flushBuffer()
                    blocks.add(
                        ContentBlock(
                            orderIndex = blocks.size,
                            role = BlockRole.TABLE,
                            text = tableText,
                            citations = extractCitations(tableText),
                            isSelected = true
                        )
                    )
                }
                continue
            }

            // Fenced code block ```...```
            if (trimmed.startsWith("```")) {
                val codeLines = mutableListOf(line)
                i++
                while (i < lines.size) {
                    val cLine = lines[i].trimEnd()
                    codeLines.add(cLine)
                    i++
                    if (cLine.trim().startsWith("```")) break
                }
                val codeText = codeLines.joinToString("\n")
                if (activeRole == BlockRole.USER || activeRole == BlockRole.ASSISTANT) {
                    if (activeBuffer.isNotEmpty() && !activeBuffer.endsWith("\n")) activeBuffer.append("\n")
                    activeBuffer.append(codeText)
                } else {
                    flushBuffer()
                    blocks.add(
                        ContentBlock(
                            orderIndex = blocks.size,
                            role = BlockRole.NOTE,
                            text = codeText,
                            isSelected = true
                        )
                    )
                }
                continue
            }

            // Single-line standalone formula / chemical reaction
            if (RichTextFormatter.isStandaloneFormulaOrReaction(line)) {
                if (activeRole == BlockRole.USER || activeRole == BlockRole.ASSISTANT) {
                    if (activeBuffer.isNotEmpty() && !activeBuffer.endsWith("\n")) activeBuffer.append("\n")
                    activeBuffer.append(trimmed)
                } else {
                    flushBuffer()
                    blocks.add(
                        ContentBlock(
                            orderIndex = blocks.size,
                            role = BlockRole.FORMULA,
                            text = trimmed,
                            citations = extractCitations(trimmed),
                            isSelected = true
                        )
                    )
                }
                i++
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
                i++
                continue
            }

            // List item (preserving leading indentation!)
            val isBullet = bulletRegex.matches(line) || numberedRegex.matches(line)
            if (isBullet && activeRole != BlockRole.ASSISTANT && activeRole != BlockRole.USER) {
                if (activeRole != BlockRole.LIST) {
                    flushBuffer()
                    activeRole = BlockRole.LIST
                }
                if (activeBuffer.isNotEmpty()) activeBuffer.append("\n")
                activeBuffer.append(line)
                i++
                continue
            }

            // Regular continuation line — preserve leading indentation for nested lines inside chat/lists
            if (activeBuffer.isNotEmpty() && !activeBuffer.endsWith("\n")) {
                activeBuffer.append("\n")
            }
            activeBuffer.append(line)
            i++
        }
        flushBuffer()

        val normalizedBlocks = blocks.mapIndexed { idx, block ->
            block.copy(
                orderIndex = idx,
                text = block.text.replace(Regex("\n{3,}"), "\n\n").trimEnd()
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
        if (looksLikeHtml(trimmed)) {
            var cleanedHtml = trimmed
                .replace(Regex("<script[\\s\\S]*?</script>", RegexOption.IGNORE_CASE), "")
                .replace(Regex("<style[\\s\\S]*?</style>", RegexOption.IGNORE_CASE), "")
            // Convert HTML tables to Markdown tables
            cleanedHtml = convertHtmlTablesToMarkdown(cleanedHtml)
            cleanedHtml = cleanedHtml
                .replace(Regex("<h[1-3][^>]*>", RegexOption.IGNORE_CASE), "\n\n## ")
                .replace(Regex("</h[1-3]>", RegexOption.IGNORE_CASE), "\n\n")
                .replace(Regex("<li[^>]*>", RegexOption.IGNORE_CASE), "\n- ")
                .replace(Regex("</li>", RegexOption.IGNORE_CASE), "")
                .replace(Regex("<blockquote[^>]*>", RegexOption.IGNORE_CASE), "\n\n> ")
                .replace(Regex("</blockquote>", RegexOption.IGNORE_CASE), "\n\n")
                .replace(Regex("</p>", RegexOption.IGNORE_CASE), "\n\n")
                .replace(Regex("<br\\s*/?>", RegexOption.IGNORE_CASE), "\n")
                .replace(Regex("<sup[^>]*>(.*?)</sup>", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL)), "^{$1}")
                .replace(Regex("<sub[^>]*>(.*?)</sub>", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL)), "_{$1}")
                .replace(Regex("<strong[^>]*>(.*?)</strong>", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL)), "**$1**")
                .replace(Regex("<b[^>]*>(.*?)</b>", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL)), "**$1**")
                .replace(Regex("<em[^>]*>(.*?)</em>", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL)), "*$1*")
                .replace(Regex("<code[^>]*>(.*?)</code>", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL)), "`$1`")
            return Html.fromHtml(cleanedHtml, Html.FROM_HTML_MODE_LEGACY).toString().trim()
        }
        return trimmed
    }

    private fun convertHtmlTablesToMarkdown(html: String): String {
        val tableRegex = Regex("<table[\\s\\S]*?</table>", RegexOption.IGNORE_CASE)
        val rowRegex = Regex("<tr[^>]*>([\\s\\S]*?)</tr>", RegexOption.IGNORE_CASE)
        val cellRegex = Regex("<t[hd][^>]*>([\\s\\S]*?)</t[hd]>", RegexOption.IGNORE_CASE)
        return tableRegex.replace(html) { tableMatch ->
            val rows = rowRegex.findAll(tableMatch.value).map { rowMatch ->
                cellRegex.findAll(rowMatch.groupValues[1]).map { cellMatch ->
                    Html.fromHtml(cellMatch.groupValues[1], Html.FROM_HTML_MODE_LEGACY)
                        .toString()
                        .replace("\n", " ")
                        .trim()
                }.toList()
            }.filter { it.isNotEmpty() }.toList()
            if (rows.isEmpty()) return@replace ""
            val colCount = rows.maxOf { it.size }
            buildString {
                append("\n\n")
                append("| ").append((0 until colCount).joinToString(" | ") { rows[0].getOrElse(it) { "" } }).append(" |\n")
                append("| ").append((0 until colCount).joinToString(" | ") { "---" }).append(" |\n")
                rows.drop(1).forEach { r ->
                    append("| ").append((0 until colCount).joinToString(" | ") { r.getOrElse(it) { "" } }).append(" |\n")
                }
                append("\n")
            }
        }
    }

    private fun looksLikeHtml(text: String): Boolean {
        return Regex("<(html|body|div|p|h[1-3]|ul|ol|li|table|tr|td|th|article|section|br)\\b", RegexOption.IGNORE_CASE)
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
                    .trimEnd()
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
                    roleRaw.contains("table") -> BlockRole.TABLE
                    roleRaw.contains("formula") || roleRaw.contains("equation") -> BlockRole.FORMULA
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
                        text = text,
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
        if (RichTextFormatter.isTableBlock(lines)) return BlockRole.TABLE
        if (lines.size == 1 && RichTextFormatter.isStandaloneFormulaOrReaction(lines[0])) return BlockRole.FORMULA
        if (lines.isNotEmpty() && lines.all { bulletRegex.matches(it) || numberedRegex.matches(it) }) {
            return BlockRole.LIST
        }
        return BlockRole.NOTE
    }

    private fun cleanMarkdownForPlainTitle(text: String): String {
        return RichTextFormatter.toPlainUnicodeText(text).trim()
    }

    private fun deriveTitle(blocks: List<ContentBlock>, category: DocumentCategory): String {
        val candidate = blocks.firstOrNull { it.role == BlockRole.HEADING }?.text
            ?: blocks.firstOrNull { it.role == BlockRole.USER }?.text
            ?: blocks.firstOrNull()?.text
            ?: return "Untitled ${category.label}"
        val singleLine = cleanMarkdownForPlainTitle(candidate.lines().firstOrNull()?.trim().orEmpty())
        return if (singleLine.length > 56) {
            singleLine.take(53).trimEnd() + "…"
        } else {
            singleLine.ifBlank { "Untitled ${category.label}" }
        }
    }
}
