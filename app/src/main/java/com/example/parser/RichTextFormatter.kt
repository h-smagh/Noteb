package com.example.parser

import android.graphics.Typeface
import android.text.SpannableStringBuilder
import android.text.Spanned
import android.text.TextPaint
import android.text.style.BackgroundColorSpan
import android.text.style.ForegroundColorSpan
import android.text.style.MetricAffectingSpan
import android.text.style.RelativeSizeSpan
import android.text.style.StyleSpan
import android.text.style.SubscriptSpan
import android.text.style.SuperscriptSpan
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.BaselineShift
import androidx.compose.ui.unit.em

enum class TableAlignment { LEFT, CENTER, RIGHT }

data class ParsedTable(
    val headers: List<String>,
    val alignments: List<TableAlignment>,
    val rows: List<List<String>>
)

sealed class FormattedBodySegment {
    data class Paragraph(val text: String, val indentLevel: Int = 0) : FormattedBodySegment()
    data class ListItem(
        val level: Int,
        val marker: String,
        val isOrdered: Boolean,
        val text: String
    ) : FormattedBodySegment()
    data class FormulaBlock(val text: String) : FormattedBodySegment()
    data class TableBlock(val table: ParsedTable) : FormattedBodySegment()
    data class CodeBlock(val text: String) : FormattedBodySegment()
    data object Spacer : FormattedBodySegment()
}

private enum class SpanKind { NORMAL, BOLD, ITALIC, BOLD_ITALIC, CODE, SUB, SUP }

private data class RichRun(
    val text: String,
    val kind: SpanKind,
    val useMathFont: Boolean = false
)

private class CustomTypefaceSpan(private val typeface: Typeface) : MetricAffectingSpan() {
    override fun updateDrawState(tp: TextPaint) {
        apply(tp)
    }

    override fun updateMeasureState(tp: TextPaint) {
        apply(tp)
    }

    private fun apply(paint: TextPaint) {
        val oldStyle = paint.typeface?.style ?: Typeface.NORMAL
        val synthetic = oldStyle and typeface.style.inv()
        if (synthetic and Typeface.BOLD != 0) paint.isFakeBoldText = true
        if (synthetic and Typeface.ITALIC != 0) paint.textSkewX = -0.25f
        paint.typeface = typeface
    }
}

object RichTextFormatter {

    private val latexCommands = listOf(
        // Multi-letter chemical & math arrows (longest first)
        "\\longleftrightarrow" to "⟷",
        "\\Longleftrightarrow" to "⟺",
        "\\longrightarrow" to "⟶",
        "\\longleftarrow" to "⟵",
        "\\Longrightarrow" to "⟹",
        "\\Longleftarrow" to "⟸",
        "\\rightleftharpoons" to "⇌",
        "\\leftrightharpoons" to "⇋",
        "\\leftrightarrow" to "↔",
        "\\Leftrightarrow" to "⇔",
        "\\rightarrow" to "→",
        "\\leftarrow" to "←",
        "\\Rightarrow" to "⇒",
        "\\Leftarrow" to "⇐",
        "\\uparrow" to "↑",
        "\\downarrow" to "↓",
        "\\nearrow" to "↗",
        "\\searrow" to "↘",
        "\\mapsto" to "↦",
        "\\to" to "→",
        "\\gets" to "←",
        // Greek uppercase
        "\\Epsilon" to "Ε",
        "\\Upsilon" to "Υ",
        "\\Omicron" to "Ο",
        "\\Lambda" to "Λ",
        "\\Sigma" to "Σ",
        "\\Gamma" to "Γ",
        "\\Delta" to "Δ",
        "\\Theta" to "Θ",
        "\\Omega" to "Ω",
        "\\Alpha" to "Α",
        "\\Beta" to "Β",
        "\\Zeta" to "Ζ",
        "\\Kappa" to "Κ",
        "\\Iota" to "Ι",
        "\\Phi" to "Φ",
        "\\Psi" to "Ψ",
        "\\Chi" to "Χ",
        "\\Tau" to "Τ",
        "\\Rho" to "Ρ",
        "\\Eta" to "Η",
        "\\Mu" to "Μ",
        "\\Nu" to "Ν",
        "\\Xi" to "Ξ",
        "\\Pi" to "Π",
        // Greek lowercase (longer names first so \varepsilon precedes \epsilon, etc.)
        "\\varepsilon" to "ε",
        "\\vartheta" to "ϑ",
        "\\varphi" to "φ",
        "\\varrho" to "ϱ",
        "\\varsigma" to "ς",
        "\\varpi" to "ϖ",
        "\\upsilon" to "υ",
        "\\omicron" to "ο",
        "\\epsilon" to "ε",
        "\\lambda" to "λ",
        "\\alpha" to "α",
        "\\gamma" to "γ",
        "\\delta" to "δ",
        "\\theta" to "θ",
        "\\kappa" to "κ",
        "\\sigma" to "σ",
        "\\omega" to "ω",
        "\\beta" to "β",
        "\\zeta" to "ζ",
        "\\iota" to "ι",
        "\\phi" to "φ",
        "\\psi" to "ψ",
        "\\chi" to "χ",
        "\\tau" to "τ",
        "\\rho" to "ρ",
        "\\eta" to "η",
        "\\mu" to "μ",
        "\\nu" to "ν",
        "\\xi" to "ξ",
        "\\pi" to "π",
        // Operators & relations
        "\\approx" to "≈",
        "\\equiv" to "≡",
        "\\propto" to "∝",
        "\\simeq" to "≃",
        "\\cong" to "≅",
        "\\sim" to "∼",
        "\\notin" to "∉",
        "\\subseteq" to "⊆",
        "\\supseteq" to "⊇",
        "\\subset" to "⊂",
        "\\supset" to "⊃",
        "\\forall" to "∀",
        "\\exists" to "∃",
        "\\therefore" to "∴",
        "\\because" to "∵",
        "\\partial" to "∂",
        "\\nabla" to "∇",
        "\\infty" to "∞",
        "\\times" to "×",
        "\\cdot" to "·",
        "\\bullet" to "•",
        "\\div" to "÷",
        "\\pm" to "±",
        "\\mp" to "∓",
        "\\neq" to "≠",
        "\\ne" to "≠",
        "\\leq" to "≤",
        "\\le" to "≤",
        "\\geq" to "≥",
        "\\ge" to "≥",
        "\\ll" to "≪",
        "\\gg" to "≫",
        "\\iiint" to "∭",
        "\\iint" to "∬",
        "\\oint" to "∮",
        "\\int" to "∫",
        "\\sum" to "∑",
        "\\prod" to "∏",
        "\\bigcup" to "⋃",
        "\\bigcap" to "⋂",
        "\\cup" to "∪",
        "\\cap" to "∩",
        "\\emptyset" to "∅",
        "\\varnothing" to "∅",
        "\\angle" to "∠",
        "\\degree" to "°",
        "\\circ" to "°",
        "\\perp" to "⊥",
        "\\parallel" to "∥",
        "\\hbar" to "ℏ",
        "\\ell" to "ℓ",
        "\\Re" to "ℜ",
        "\\Im" to "ℑ",
        "\\aleph" to "ℵ",
        "\\in" to "∈",
        "\\neg" to "¬",
        "\\land" to "∧",
        "\\lor" to "∨",
        "\\oplus" to "⊕",
        "\\otimes" to "⊗",
        "\\cdots" to "⋯",
        "\\ldots" to "…",
        "\\dots" to "…",
        "\\quad" to "  ",
        "\\qquad" to "    ",
        "\\," to " ",
        "\\;" to " ",
        "\\!" to "",
        "\\left" to "",
        "\\right" to "",
        "\\displaystyle" to "",
        "\\textstyle" to "",
        "\\%" to "%",
        "\\$" to "$",
        "\\&" to "&"
    )

    private val unicodeSubToAscii = mapOf(
        '₀' to '0', '₁' to '1', '₂' to '2', '₃' to '3', '₄' to '4',
        '₅' to '5', '₆' to '6', '₇' to '7', '₈' to '8', '₉' to '9',
        '₊' to '+', '₋' to '-', '₌' to '=', '₍' to '(', '₎' to ')',
        'ₐ' to 'a', 'ₑ' to 'e', 'ₕ' to 'h', 'ᵢ' to 'i', 'ⱼ' to 'j',
        'ₖ' to 'k', 'ₗ' to 'l', 'ₘ' to 'm', 'ₙ' to 'n', 'ₒ' to 'o',
        'ₚ' to 'p', 'ᵣ' to 'r', 'ₛ' to 's', 'ₜ' to 't', 'ᵤ' to 'u',
        'ᵥ' to 'v', 'ₓ' to 'x'
    )

    private val unicodeSupToAscii = mapOf(
        '⁰' to '0', '¹' to '1', '²' to '2', '³' to '3', '⁴' to '4',
        '⁵' to '5', '⁶' to '6', '⁷' to '7', '⁸' to '8', '⁹' to '9',
        '⁺' to '+', '⁻' to '-', '⁼' to '=', '⁽' to '(', '⁾' to ')',
        'ⁿ' to 'n', 'ⁱ' to 'i'
    )

    private val asciiToUnicodeSub = mapOf(
        '0' to '₀', '1' to '₁', '2' to '₂', '3' to '₃', '4' to '₄',
        '5' to '₅', '6' to '₆', '7' to '₇', '8' to '₈', '9' to '₉',
        '+' to '₊', '-' to '₋', '=' to '₌', '(' to '₍', ')' to '₎',
        'a' to 'ₐ', 'e' to 'ₑ', 'h' to 'ₕ', 'i' to 'ᵢ', 'j' to 'ⱼ',
        'k' to 'ₖ', 'l' to 'ₗ', 'm' to 'ₘ', 'n' to 'ₙ', 'o' to 'ₒ',
        'p' to 'ₚ', 'r' to 'ᵣ', 's' to 'ₛ', 't' to 'ₜ', 'u' to 'ᵤ',
        'v' to 'ᵥ', 'x' to 'ₓ'
    )

    private val asciiToUnicodeSup = mapOf(
        '0' to '⁰', '1' to '¹', '2' to '²', '3' to '³', '4' to '⁴',
        '5' to '⁵', '6' to '⁶', '7' to '⁷', '8' to '⁸', '9' to '⁹',
        '+' to '⁺', '-' to '⁻', '=' to '⁼', '(' to '⁽', ')' to '⁾',
        'n' to 'ⁿ', 'i' to 'ⁱ'
    )

    private val simpleFractionMap = mapOf(
        ("1" to "2") to "½",
        ("1" to "4") to "¼",
        ("3" to "4") to "¾",
        ("1" to "3") to "⅓",
        ("2" to "3") to "⅔",
        ("1" to "5") to "⅕",
        ("2" to "5") to "⅖",
        ("3" to "5") to "⅗",
        ("4" to "5") to "⅘",
        ("1" to "6") to "⅙",
        ("5" to "6") to "⅚",
        ("1" to "8") to "⅛",
        ("3" to "8") to "⅜",
        ("5" to "8") to "⅝",
        ("7" to "8") to "⅞"
    )

    private val tableSeparatorRegex = Regex("""^\s*\|?\s*:?-{2,}:?\s*(\|\s*:?-{2,}:?\s*)+\|?\s*$""")
    private val bulletLineRegex = Regex("""^([ \t]*)([-*•◦▪‣])\s+(.+)$""")
    private val numberedLineRegex = Regex("""^([ \t]*)((?:\d+|[a-zA-Z]|[ivxIVX]{1,4})[.)])\s+(.+)$""")
    private val fencedFormulaLineRegex = Regex("""^\s*(\$\$|\\\[)(.*?)(\$\$|\\\])\s*$""")
    private val chemicalReactionRegex = Regex(
        """(?:[A-Z][a-z]?(?:_\{?\d+\}?|[₀-₉0-9]+)?|\b\d+\s*[A-Z][a-z]?)(?:\s*[+\-]\s*|\s*)(?:.*)(?:→|⇌|↔|<=>|-->|->|\\rightarrow|\\rightleftharpoons|\\xrightarrow)(?:.*)"""
    )

    fun computeIndentLevel(leadingWhitespace: String): Int {
        if (leadingWhitespace.isEmpty()) return 0
        val expandedWidth = leadingWhitespace.fold(0) { acc, c ->
            when (c) {
                '\t' -> acc + 2
                else -> acc + 1
            }
        }
        return (expandedWidth / 2).coerceIn(0, 6)
    }

    fun bulletGlyphForLevel(level: Int): String = when (level % 3) {
        0 -> "•"
        1 -> "◦"
        else -> "▪"
    }

    fun isTableSeparatorLine(line: String): Boolean {
        return tableSeparatorRegex.matches(line)
    }

    fun looksLikeTableRow(line: String): Boolean {
        val trimmed = line.trim()
        return trimmed.count { it == '|' } >= 2 || (trimmed.startsWith("|") && trimmed.endsWith("|") && trimmed.length >= 3)
    }

    fun isTableBlock(rawLines: List<String>): Boolean {
        val nonBlank = rawLines.map { it.trim() }.filter { it.isNotEmpty() }
        return nonBlank.size >= 2 && looksLikeTableRow(nonBlank[0]) && isTableSeparatorLine(nonBlank[1])
    }

    fun parseTable(rawText: String): ParsedTable? {
        val lines = rawText.lines().map { it.trim() }.filter { it.isNotEmpty() }
        if (lines.size < 2) return null
        if (!isTableSeparatorLine(lines[1])) return null

        val headers = splitTableRow(lines[0])
        if (headers.isEmpty()) return null

        val rawAlignments = splitTableRow(lines[1])
        val colCount = maxOf(headers.size, rawAlignments.size)

        val alignments = (0 until colCount).map { idx ->
            val token = rawAlignments.getOrNull(idx)?.trim().orEmpty()
            when {
                token.startsWith(":") && token.endsWith(":") -> TableAlignment.CENTER
                token.endsWith(":") -> TableAlignment.RIGHT
                else -> TableAlignment.LEFT
            }
        }

        val normalizedHeaders = (0 until colCount).map { headers.getOrNull(it).orEmpty() }
        val rows = lines.drop(2)
            .filter { it.contains('|') }
            .map { rowLine ->
                val cells = splitTableRow(rowLine)
                (0 until colCount).map { cells.getOrNull(it).orEmpty() }
            }

        return ParsedTable(
            headers = normalizedHeaders,
            alignments = alignments,
            rows = rows
        )
    }

    private fun splitTableRow(line: String): List<String> {
        var working = line.trim()
        if (working.startsWith("|")) working = working.substring(1)
        if (working.endsWith("|") && !working.endsWith("\\|")) {
            working = working.substring(0, working.length - 1)
        }
        val cells = mutableListOf<String>()
        val current = StringBuilder()
        var i = 0
        while (i < working.length) {
            val ch = working[i]
            if (ch == '\\' && i + 1 < working.length && working[i + 1] == '|') {
                current.append('|')
                i += 2
            } else if (ch == '|') {
                cells.add(current.toString().trim())
                current.clear()
                i++
            } else {
                current.append(ch)
                i++
            }
        }
        cells.add(current.toString().trim())
        return cells
    }

    fun isStandaloneFormulaOrReaction(rawLine: String): Boolean {
        val trimmed = rawLine.trim()
        if (trimmed.isEmpty()) return false
        if (fencedFormulaLineRegex.matches(trimmed)) return true
        if (trimmed.startsWith("\\ce{") && trimmed.endsWith("}")) return true
        if (trimmed.startsWith("$$") || trimmed.startsWith("\\[")) return true
        if (trimmed.startsWith("$") && trimmed.endsWith("$") && trimmed.length > 2 && trimmed.count { it == '$' } == 2) {
            return true
        }
        // Standalone un-wrapped chemical reaction (short-to-medium line with reaction arrow)
        if (trimmed.length <= 160 && !trimmed.startsWith("-") && !trimmed.startsWith("*") && !trimmed.startsWith("•")) {
            val hasReactionArrow = trimmed.contains("→") ||
                trimmed.contains("⇌") ||
                trimmed.contains("<=>") ||
                trimmed.contains("\\rightarrow") ||
                trimmed.contains("\\rightleftharpoons") ||
                trimmed.contains("\\xrightarrow")
            if (hasReactionArrow && chemicalReactionRegex.containsMatchIn(trimmed)) {
                return true
            }
        }
        return false
    }

    fun segmentBlockBody(rawText: String): List<FormattedBodySegment> {
        val lines = rawText.replace("\r\n", "\n").replace("\r", "\n").split("\n")
        val segments = mutableListOf<FormattedBodySegment>()
        var i = 0
        while (i < lines.size) {
            val rawLine = lines[i]
            val trimmed = rawLine.trim()
            if (trimmed.isEmpty()) {
                if (segments.isNotEmpty() && segments.last() !is FormattedBodySegment.Spacer) {
                    segments.add(FormattedBodySegment.Spacer)
                }
                i++
                continue
            }

            // Fenced code block ```...```
            if (trimmed.startsWith("```")) {
                val codeLines = mutableListOf<String>()
                i++
                while (i < lines.size && !lines[i].trim().startsWith("```")) {
                    codeLines.add(lines[i])
                    i++
                }
                if (i < lines.size) i++
                segments.add(FormattedBodySegment.CodeBlock(codeLines.joinToString("\n")))
                continue
            }

            // Embedded Markdown table inside a chat/assistant turn
            if (i + 1 < lines.size && looksLikeTableRow(lines[i]) && isTableSeparatorLine(lines[i + 1])) {
                val tableLines = mutableListOf(lines[i], lines[i + 1])
                i += 2
                while (i < lines.size && lines[i].trim().isNotEmpty() && lines[i].contains('|')) {
                    tableLines.add(lines[i])
                    i++
                }
                val parsed = parseTable(tableLines.joinToString("\n"))
                if (parsed != null) {
                    segments.add(FormattedBodySegment.TableBlock(parsed))
                    continue
                }
            }

            // Multi-line $$...$$ or \[...\] formula block
            if (trimmed == "$$" || trimmed == "\\[" ||
                ((trimmed.startsWith("$$") && !trimmed.drop(2).contains("$$")) ||
                    (trimmed.startsWith("\\[") && !trimmed.contains("\\]")))
            ) {
                val closer = if (trimmed.startsWith("\\[")) "\\]" else "$$"
                val fLines = mutableListOf<String>()
                val firstRemainder = trimmed.removePrefix("$$").removePrefix("\\[").trim()
                if (firstRemainder.isNotEmpty()) fLines.add(firstRemainder)
                i++
                while (i < lines.size) {
                    val fTrim = lines[i].trim()
                    if (fTrim == closer) {
                        i++
                        break
                    } else if (fTrim.endsWith(closer)) {
                        fLines.add(fTrim.removeSuffix(closer).trim())
                        i++
                        break
                    } else {
                        fLines.add(fTrim)
                        i++
                    }
                }
                segments.add(FormattedBodySegment.FormulaBlock(fLines.joinToString("\n").trim()))
                continue
            }

            // Single-line formula / chemical reaction
            if (isStandaloneFormulaOrReaction(rawLine)) {
                segments.add(FormattedBodySegment.FormulaBlock(trimmed))
                i++
                continue
            }

            // Bullet list item (preserves indentation)
            val bulletMatch = bulletLineRegex.matchEntire(rawLine)
            if (bulletMatch != null) {
                val level = computeIndentLevel(bulletMatch.groupValues[1])
                segments.add(
                    FormattedBodySegment.ListItem(
                        level = level,
                        marker = bulletGlyphForLevel(level),
                        isOrdered = false,
                        text = bulletMatch.groupValues[3].trim()
                    )
                )
                i++
                continue
            }

            // Ordered list item (preserves indentation)
            val numMatch = numberedLineRegex.matchEntire(rawLine)
            if (numMatch != null) {
                val level = computeIndentLevel(numMatch.groupValues[1])
                segments.add(
                    FormattedBodySegment.ListItem(
                        level = level,
                        marker = numMatch.groupValues[2],
                        isOrdered = true,
                        text = numMatch.groupValues[3].trim()
                    )
                )
                i++
                continue
            }

            // Regular line (preserving optional indentation)
            val leading = rawLine.takeWhile { it == ' ' || it == '\t' }
            segments.add(
                FormattedBodySegment.Paragraph(
                    text = trimmed,
                    indentLevel = computeIndentLevel(leading)
                )
            )
            i++
        }
        if (segments.lastOrNull() is FormattedBodySegment.Spacer) {
            segments.removeAt(segments.lastIndex)
        }
        return segments
    }

    /**
     * Converts LaTeX math, `\ce{...}` chemistry, Greek commands, and math delimiters into a
     * structured intermediate string where `_{...}` and `^{...}` remain explicitly marked so
     * Compose and StaticLayout can apply true baseline-shifted sub/superscript spans.
     */
    fun normalizeLatexAndChemistry(raw: String): String {
        if (raw.isEmpty()) return ""
        var text = raw

        // 1. Expand display & inline math delimiters cleanly (keeping inner content)
        text = text.replace("$$", "")
            .replace("\\[", "")
            .replace("\\]", "")
            .replace("\\(", "")
            .replace("\\)", "")

        // 2. Replace \ce{...} blocks with chemistry-aware conversion
        text = replaceCommandWithBraces(text, "\\ce") { inner ->
            convertChemistryExpression(inner)
        }

        // 3. Replace labeled chemical arrows: \xrightarrow[below]{above}, \xrightleftharpoons{above}
        text = Regex("""\\xrightarrow(?:\[([^\]]*)\])?\{([^}]*)\}""").replace(text) { m ->
            val below = m.groupValues[1].trim()
            val above = m.groupValues[2].trim()
            when {
                above.isNotEmpty() && below.isNotEmpty() -> " —[$above / $below]→ "
                above.isNotEmpty() -> " —[$above]→ "
                else -> " → "
            }
        }
        text = Regex("""\\xrightleftharpoons(?:\[([^\]]*)\])?\{([^}]*)\}""").replace(text) { m ->
            val above = m.groupValues[2].trim()
            if (above.isNotEmpty()) " ⇌[$above] " else " ⇌ "
        }

        // 4. Unwrap text styling commands
        for (cmd in listOf("\\text", "\\mathrm", "\\mathbf", "\\mathit", "\\mathsf", "\\operatorname", "\\boldsymbol", "\\textbf", "\\textit")) {
            text = replaceCommandWithBraces(text, cmd) { it }
        }

        // 5. Convert \frac{a}{b} and \dfrac{a}{b}
        text = replaceTwoArgCommand(text, "\\dfrac") { num, den -> formatFraction(num, den) }
        text = replaceTwoArgCommand(text, "\\frac") { num, den -> formatFraction(num, den) }

        // 6. Convert \sqrt[n]{x} and \sqrt{x}
        text = Regex("""\\sqrt\[([^\]]+)\]\{([^}]*)\}""").replace(text) { m ->
            "^{${m.groupValues[1]}}√(${m.groupValues[2]})"
        }
        text = replaceCommandWithBraces(text, "\\sqrt") { inner ->
            if (inner.length == 1) "√$inner" else "√($inner)"
        }

        // 7. Convert \vec{x}, \hat{x}, \bar{x}, \tilde{x}, \dot{x}
        text = replaceCommandWithBraces(text, "\\vec") { "$it\u20D7" }
        text = replaceCommandWithBraces(text, "\\hat") { "$it\u0302" }
        text = replaceCommandWithBraces(text, "\\bar") { "$it\u0304" }
        text = replaceCommandWithBraces(text, "\\tilde") { "$it\u0303" }
        text = replaceCommandWithBraces(text, "\\dot") { "$it\u0307" }
        text = replaceCommandWithBraces(text, "\\overline") { "$it\u0304" }

        // 8. Unwrap inline $...$ without breaking currency like "$50 and $60"
        text = Regex("""\$(?!\s)([^$\n]+?)(?<!\s)\$""").replace(text) { m ->
            val inner = m.groupValues[1]
            // Only unwrap if it doesn't look like a standalone price like "$50 to $100"
            if (inner.matches(Regex("""\d+(?:[.,]\d+)?(?:\s*(?:to|and|-|–)\s*\$?\d+(?:[.,]\d+)?)?"""))) {
                m.value
            } else {
                inner
            }
        }

        // 9. Replace Greek letters, operators, arrows, symbols
        for ((cmd, symbol) in latexCommands) {
            if (text.contains(cmd)) {
                text = if (cmd.last().isLetter()) {
                    text.replace(Regex(Regex.escape(cmd) + "(?![a-zA-Z])"), symbol)
                } else {
                    text.replace(cmd, symbol)
                }
            }
        }

        // 10. Clean common ASCII chemical arrows when surrounded by spaces or formulas
        text = text.replace("<=>", "⇌")
            .replace("-->", "→")
            .replace("<->", "↔")
            .replace(Regex("""(?<=\s)->(?=\s)"""), "→")
            .replace(Regex("""(?<=\s)<-(?=\s)"""), "←")
            .replace("^\u00B0", "°")
            .replace("^{°}", "°")

        // 11. Convert Unicode subscript/superscript chars to explicit _{...}/^{...} so renderer
        //     draws real baseline-shifted glyphs using standard ASCII digits/letters (no tofu boxes!)
        text = expandUnicodeScriptsToMarkers(text)

        return text
    }

    private fun convertChemistryExpression(raw: String): String {
        var chem = raw.trim()
        chem = chem.replace("<=>", " ⇌ ")
            .replace("<->", " ↔ ")
            .replace("->", " → ")
            .replace("-->", " → ")
            .replace("<-", " ← ")
            .replace("\\rightleftharpoons", " ⇌ ")
            .replace("\\rightarrow", " → ")
            .replace("\\leftrightarrow", " ↔ ")
            .replace("^", "^")

        // Replace chemical formulas token by token so H2SO4 -> H_{2}SO_{4}, SO4^2- -> SO_{4}^{2-}
        val tokens = chem.split(Regex("""\s+"""))
        val converted = tokens.map { token ->
            if (token in listOf("+", "-", "=", "→", "←", "⇌", "↔", "↑", "↓")) {
                token
            } else if (token.startsWith("(") && token.endsWith(")")) {
                token
            } else {
                formatChemicalToken(token)
            }
        }
        return converted.joinToString(" ").replace(Regex("""\s{2,}"""), " ").trim()
    }

    private fun formatChemicalToken(token: String): String {
        // Keep phase annotations like (aq), (s), (l), (g)
        val out = StringBuilder()
        var i = 0
        while (i < token.length) {
            val ch = token[i]
            when {
                // Skip leading stoichiometric coefficient (e.g. "2" in "2H2O")
                i == 0 && ch.isDigit() -> {
                    while (i < token.length && token[i].isDigit()) {
                        out.append(token[i])
                        i++
                    }
                }
                ch == '^' -> {
                    out.append('^')
                    i++
                    if (i < token.length && token[i] == '{') {
                        val end = token.indexOf('}', i + 1)
                        if (end != -1) {
                            out.append(token.substring(i, end + 1))
                            i = end + 1
                        }
                    } else {
                        val start = i
                        while (i < token.length && (token[i].isDigit() || token[i] == '+' || token[i] == '-')) {
                            i++
                        }
                        val exp = token.substring(start, i)
                        if (exp.length > 1) out.append("{").append(exp).append("}") else out.append(exp)
                    }
                }
                ch == '_' -> {
                    out.append('_')
                    i++
                    if (i < token.length && token[i] == '{') {
                        val end = token.indexOf('}', i + 1)
                        if (end != -1) {
                            out.append(token.substring(i, end + 1))
                            i = end + 1
                        }
                    } else if (i < token.length) {
                        out.append(token[i])
                        i++
                    }
                }
                // Auto-subscript trailing digits after element letters or closing paren
                ch.isDigit() && i > 0 && (token[i - 1].isLetter() || token[i - 1] == ')' || token[i - 1] == ']') -> {
                    val start = i
                    while (i < token.length && token[i].isDigit()) i++
                    val digits = token.substring(start, i)
                    out.append("_{").append(digits).append("}")
                }
                // Ion charge at end of token like Fe3+, SO42-, Na+, Cl-
                (ch == '+' || ch == '-') && i == token.lastIndex && out.isNotEmpty() -> {
                    out.append("^{").append(ch).append("}")
                    i++
                }
                else -> {
                    out.append(ch)
                    i++
                }
            }
        }
        return out.toString()
    }

    private fun formatFraction(num: String, den: String): String {
        val cleanNum = num.trim()
        val cleanDen = den.trim()
        simpleFractionMap[cleanNum to cleanDen]?.let { return it }
        val numPart = if (cleanNum.length <= 2 && cleanNum.all { it.isLetterOrDigit() }) cleanNum else "($cleanNum)"
        val denPart = if (cleanDen.length <= 2 && cleanDen.all { it.isLetterOrDigit() }) cleanDen else "($cleanDen)"
        return "$numPart/$denPart"
    }

    private fun replaceCommandWithBraces(
        input: String,
        command: String,
        transform: (String) -> String
    ): String {
        var result = input
        var searchFrom = 0
        while (true) {
            val idx = result.indexOf(command, searchFrom)
            if (idx == -1) break
            var braceStart = idx + command.length
            while (braceStart < result.length && result[braceStart] == ' ') braceStart++
            if (braceStart >= result.length || result[braceStart] != '{') {
                searchFrom = idx + command.length
                continue
            }
            val braceEnd = findMatchingBrace(result, braceStart)
            if (braceEnd == -1) {
                searchFrom = idx + command.length
                continue
            }
            val inner = result.substring(braceStart + 1, braceEnd)
            val replacement = transform(inner)
            result = result.substring(0, idx) + replacement + result.substring(braceEnd + 1)
            searchFrom = idx + replacement.length
        }
        return result
    }

    private fun replaceTwoArgCommand(
        input: String,
        command: String,
        transform: (String, String) -> String
    ): String {
        var result = input
        var searchFrom = 0
        while (true) {
            val idx = result.indexOf(command, searchFrom)
            if (idx == -1) break
            var firstStart = idx + command.length
            while (firstStart < result.length && result[firstStart] == ' ') firstStart++
            if (firstStart >= result.length || result[firstStart] != '{') {
                searchFrom = idx + command.length
                continue
            }
            val firstEnd = findMatchingBrace(result, firstStart)
            if (firstEnd == -1) break
            var secondStart = firstEnd + 1
            while (secondStart < result.length && result[secondStart] == ' ') secondStart++
            if (secondStart >= result.length || result[secondStart] != '{') {
                searchFrom = firstEnd + 1
                continue
            }
            val secondEnd = findMatchingBrace(result, secondStart)
            if (secondEnd == -1) break

            val arg1 = replaceTwoArgCommand(result.substring(firstStart + 1, firstEnd), command, transform)
            val arg2 = replaceTwoArgCommand(result.substring(secondStart + 1, secondEnd), command, transform)
            val replacement = transform(arg1, arg2)
            result = result.substring(0, idx) + replacement + result.substring(secondEnd + 1)
            searchFrom = idx + replacement.length
        }
        return result
    }

    private fun findMatchingBrace(s: String, openIndex: Int): Int {
        var depth = 0
        for (i in openIndex until s.length) {
            when (s[i]) {
                '{' -> depth++
                '}' -> {
                    depth--
                    if (depth == 0) return i
                }
            }
        }
        return -1
    }

    private fun expandUnicodeScriptsToMarkers(input: String): String {
        val out = StringBuilder(input.length)
        var i = 0
        while (i < input.length) {
            val sub = unicodeSubToAscii[input[i]]
            val sup = unicodeSupToAscii[input[i]]
            when {
                sub != null -> {
                    val buf = StringBuilder()
                    while (i < input.length) {
                        val mapped = unicodeSubToAscii[input[i]] ?: break
                        buf.append(mapped)
                        i++
                    }
                    out.append("_{").append(buf).append("}")
                }
                sup != null -> {
                    val buf = StringBuilder()
                    while (i < input.length) {
                        val mapped = unicodeSupToAscii[input[i]] ?: break
                        buf.append(mapped)
                        i++
                    }
                    out.append("^{").append(buf).append("}")
                }
                else -> {
                    out.append(input[i])
                    i++
                }
            }
        }
        return out.toString()
    }

    private fun parseInlineRuns(raw: String): List<RichRun> {
        val normalized = normalizeLatexAndChemistry(raw)
        val rawRuns = mutableListOf<RichRun>()
        var i = 0
        val buf = StringBuilder()

        fun flush(kind: SpanKind = SpanKind.NORMAL) {
            if (buf.isNotEmpty()) {
                rawRuns.add(RichRun(buf.toString(), kind))
                buf.clear()
            }
        }

        while (i < normalized.length) {
            val c = normalized[i]

            // Inline code `...`
            if (c == '`') {
                val end = normalized.indexOf('`', i + 1)
                if (end != -1) {
                    flush()
                    rawRuns.add(RichRun(normalized.substring(i + 1, end), SpanKind.CODE))
                    i = end + 1
                    continue
                }
            }

            // Bold + italic ***...***
            if (normalized.startsWith("***", i)) {
                val end = normalized.indexOf("***", i + 3)
                if (end != -1) {
                    flush()
                    rawRuns.add(RichRun(normalized.substring(i + 3, end), SpanKind.BOLD_ITALIC))
                    i = end + 3
                    continue
                }
            }

            // Bold **...** or __...__
            if (normalized.startsWith("**", i)) {
                val end = normalized.indexOf("**", i + 2)
                if (end != -1) {
                    flush()
                    rawRuns.add(RichRun(normalized.substring(i + 2, end), SpanKind.BOLD))
                    i = end + 2
                    continue
                }
            }
            if (normalized.startsWith("__", i)) {
                val end = normalized.indexOf("__", i + 2)
                if (end != -1) {
                    flush()
                    rawRuns.add(RichRun(normalized.substring(i + 2, end), SpanKind.BOLD))
                    i = end + 2
                    continue
                }
            }

            // Italic *...*
            if (c == '*' && i + 1 < normalized.length && !normalized[i + 1].isWhitespace()) {
                val end = normalized.indexOf('*', i + 1)
                if (end != -1 && end > i + 1 && !normalized[end - 1].isWhitespace()) {
                    flush()
                    rawRuns.add(RichRun(normalized.substring(i + 1, end), SpanKind.ITALIC))
                    i = end + 1
                    continue
                }
            }

            // Subscript _{...} or _x (single token like H_2O, x_i, a_1)
            if (c == '_') {
                if (i + 1 < normalized.length && normalized[i + 1] == '{') {
                    val end = findMatchingBrace(normalized, i + 1)
                    if (end != -1) {
                        flush()
                        rawRuns.add(RichRun(normalized.substring(i + 2, end), SpanKind.SUB))
                        i = end + 1
                        continue
                    }
                } else if (i > 0 && (normalized[i - 1].isLetterOrDigit() || normalized[i - 1] == ')' || normalized[i - 1] == ']') &&
                    i + 1 < normalized.length && normalized[i + 1].isLetterOrDigit() &&
                    (i + 2 >= normalized.length || !normalized[i + 2].isLetter() || normalized[i + 1].isDigit())
                ) {
                    flush()
                    val start = i + 1
                    var end = start + 1
                    // Consume multi-digit subscript like CO_20
                    if (normalized[start].isDigit()) {
                        while (end < normalized.length && normalized[end].isDigit()) end++
                    }
                    rawRuns.add(RichRun(normalized.substring(start, end), SpanKind.SUB))
                    i = end
                    continue
                }
            }

            // Superscript ^{...} or ^x
            if (c == '^') {
                if (i + 1 < normalized.length && normalized[i + 1] == '{') {
                    val end = findMatchingBrace(normalized, i + 1)
                    if (end != -1) {
                        flush()
                        rawRuns.add(RichRun(normalized.substring(i + 2, end), SpanKind.SUP))
                        i = end + 1
                        continue
                    }
                } else if (i + 1 < normalized.length && (normalized[i + 1].isLetterOrDigit() || normalized[i + 1] == '+' || normalized[i + 1] == '-')) {
                    flush()
                    val start = i + 1
                    var end = start + 1
                    while (end < normalized.length && (normalized[end].isDigit() || normalized[end] == '+' || normalized[end] == '-')) {
                        if ((normalized[end] == '+' || normalized[end] == '-') && end > start && normalized[end - 1].isLetter()) break
                        end++
                    }
                    rawRuns.add(RichRun(normalized.substring(start, end), SpanKind.SUP))
                    i = end
                    continue
                }
            }

            buf.append(c)
            i++
        }
        flush()

        // Split every run into font-safe sub-runs so Greek/math/arrow glyphs render from Noto Sans Math
        val splitRuns = mutableListOf<RichRun>()
        for (run in rawRuns) {
            if (run.kind == SpanKind.CODE || run.text.isEmpty()) {
                splitRuns.add(run)
                continue
            }
            var currentMath = needsMathFont(run.text[0])
            val part = StringBuilder()
            for (ch in run.text) {
                val math = needsMathFont(ch)
                if (math != currentMath && part.isNotEmpty()) {
                    splitRuns.add(RichRun(part.toString(), run.kind, useMathFont = currentMath))
                    part.clear()
                    currentMath = math
                }
                part.append(ch)
            }
            if (part.isNotEmpty()) {
                splitRuns.add(RichRun(part.toString(), run.kind, useMathFont = currentMath))
            }
        }
        return splitRuns
    }

    /**
     * Returns true for glyphs absent from Lora / Plus Jakarta Sans / JetBrains Mono that ARE
     * present in bundled `noto_sans_math.ttf` (Greek letters, arrows, calculus, relations, bullets).
     */
    fun needsMathFont(ch: Char): Boolean {
        val code = ch.code
        return code in 0x0370..0x03FF || // Greek and Coptic
            code in 0x20D0..0x20FF ||    // Combining Diacritical Marks for Symbols (vectors)
            code in 0x2100..0x214F ||    // Letterlike Symbols (ℏ, ℓ, ℜ, ℑ, ℵ)
            code in 0x2190..0x21FF ||    // Arrows (→, ←, ↔, ⇌, ⇒, ↑, ↓)
            code in 0x2200..0x22FF ||    // Mathematical Operators (∀, ∃, ∂, ∇, ∈, ∑, ∏, √, ∞, ∫, ≈, ≠, ≤, ≥)
            code in 0x27C0..0x27EF ||    // Misc Mathematical Symbols-A (⟷, ⟶, ⟺)
            code in 0x27F0..0x27FF ||    // Supplemental Arrows-A
            code in 0x2900..0x297F ||    // Supplemental Arrows-B
            ch == '◦' || ch == '▪' || ch == '‣' || ch == '•' || ch == '°' || ch == '·'
    }

    fun buildRichAnnotatedString(
        raw: String,
        mathFontFamily: FontFamily,
        codeFontFamily: FontFamily,
        codeBgColor: Color,
        codeTextColor: Color
    ): AnnotatedString {
        val runs = parseInlineRuns(raw)
        return buildAnnotatedString {
            for (run in runs) {
                val start = length
                append(run.text)
                val end = length
                when (run.kind) {
                    SpanKind.BOLD -> addStyle(
                        SpanStyle(
                            fontWeight = FontWeight.Bold,
                            fontFamily = if (run.useMathFont) mathFontFamily else null
                        ),
                        start,
                        end
                    )
                    SpanKind.ITALIC -> addStyle(
                        SpanStyle(
                            fontStyle = FontStyle.Italic,
                            fontFamily = if (run.useMathFont) mathFontFamily else null
                        ),
                        start,
                        end
                    )
                    SpanKind.BOLD_ITALIC -> addStyle(
                        SpanStyle(
                            fontWeight = FontWeight.Bold,
                            fontStyle = FontStyle.Italic,
                            fontFamily = if (run.useMathFont) mathFontFamily else null
                        ),
                        start,
                        end
                    )
                    SpanKind.CODE -> addStyle(
                        SpanStyle(
                            fontFamily = codeFontFamily,
                            fontSize = 0.90.em,
                            background = codeBgColor,
                            color = codeTextColor
                        ),
                        start,
                        end
                    )
                    SpanKind.SUB -> addStyle(
                        SpanStyle(
                            baselineShift = BaselineShift.Subscript,
                            fontSize = 0.72.em,
                            fontFamily = if (run.useMathFont) mathFontFamily else null
                        ),
                        start,
                        end
                    )
                    SpanKind.SUP -> addStyle(
                        SpanStyle(
                            baselineShift = BaselineShift.Superscript,
                            fontSize = 0.72.em,
                            fontFamily = if (run.useMathFont) mathFontFamily else null
                        ),
                        start,
                        end
                    )
                    SpanKind.NORMAL -> if (run.useMathFont) {
                        addStyle(SpanStyle(fontFamily = mathFontFamily), start, end)
                    }
                }
            }
        }
    }

    fun buildRichSpannable(
        raw: String,
        mathTypeface: Typeface,
        monoTypeface: Typeface,
        codeBgColor: Int,
        codeTextColor: Int
    ): SpannableStringBuilder {
        val runs = parseInlineRuns(raw)
        val ssb = SpannableStringBuilder()
        for (run in runs) {
            val start = ssb.length
            ssb.append(run.text)
            val end = ssb.length
            if (start == end) continue

            if (run.useMathFont && run.kind != SpanKind.CODE) {
                ssb.setSpan(CustomTypefaceSpan(mathTypeface), start, end, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
            }
            when (run.kind) {
                SpanKind.BOLD -> {
                    ssb.setSpan(StyleSpan(Typeface.BOLD), start, end, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
                }
                SpanKind.ITALIC -> {
                    ssb.setSpan(StyleSpan(Typeface.ITALIC), start, end, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
                }
                SpanKind.BOLD_ITALIC -> {
                    ssb.setSpan(StyleSpan(Typeface.BOLD_ITALIC), start, end, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
                }
                SpanKind.CODE -> {
                    ssb.setSpan(CustomTypefaceSpan(monoTypeface), start, end, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
                    ssb.setSpan(RelativeSizeSpan(0.88f), start, end, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
                    ssb.setSpan(BackgroundColorSpan(codeBgColor), start, end, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
                    ssb.setSpan(ForegroundColorSpan(codeTextColor), start, end, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
                }
                SpanKind.SUB -> {
                    ssb.setSpan(SubscriptSpan(), start, end, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
                    ssb.setSpan(RelativeSizeSpan(0.74f), start, end, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
                }
                SpanKind.SUP -> {
                    ssb.setSpan(SuperscriptSpan(), start, end, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
                    ssb.setSpan(RelativeSizeSpan(0.74f), start, end, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
                }
                SpanKind.NORMAL -> Unit
            }
        }
        return ssb
    }

    /**
     * Converts rich text to crisp plain Unicode for Samsung Notes export (retaining Greek letters,
     * arrows, Unicode sub/superscripts, indented bullets, and clean text without raw LaTeX/markdown).
     */
    fun toPlainUnicodeText(raw: String): String {
        val runs = parseInlineRuns(raw)
        val sb = StringBuilder()
        for (run in runs) {
            when (run.kind) {
                SpanKind.SUB -> sb.append(run.text.map { asciiToUnicodeSub[it] ?: it }.joinToString(""))
                SpanKind.SUP -> sb.append(run.text.map { asciiToUnicodeSup[it] ?: it }.joinToString(""))
                else -> sb.append(run.text)
            }
        }
        return sb.toString()
    }

    fun formatTablePlainText(table: ParsedTable): String {
        val colCount = table.headers.size
        val plainHeaders = table.headers.map { toPlainUnicodeText(it) }
        val plainRows = table.rows.map { row -> row.map { toPlainUnicodeText(it) } }
        val widths = (0 until colCount).map { col ->
            val maxRow = plainRows.maxOfOrNull { it.getOrNull(col)?.length ?: 0 } ?: 0
            maxOf(plainHeaders.getOrNull(col)?.length ?: 0, maxRow, 3).coerceAtMost(28)
        }
        fun formatRow(cells: List<String>): String {
            return cells.mapIndexed { idx, cell ->
                val clipped = if (cell.length > 28) cell.take(27) + "…" else cell
                clipped.padEnd(widths[idx])
            }.joinToString(" │ ")
        }
        val sep = widths.joinToString("─┼─") { "─".repeat(it) }
        return buildString {
            appendLine(formatRow(plainHeaders))
            appendLine(sep)
            plainRows.forEach { appendLine(formatRow(it)) }
        }.trimEnd()
    }

    fun formatBodyForPlainText(rawBody: String): String {
        val segments = segmentBlockBody(rawBody)
        val sb = StringBuilder()
        segments.forEach { seg ->
            when (seg) {
                is FormattedBodySegment.Paragraph -> {
                    val indent = "  ".repeat(seg.indentLevel)
                    sb.appendLine(indent + toPlainUnicodeText(seg.text))
                }
                is FormattedBodySegment.ListItem -> {
                    val indent = "  ".repeat(seg.level)
                    sb.appendLine("$indent${seg.marker} ${toPlainUnicodeText(seg.text)}")
                }
                is FormattedBodySegment.FormulaBlock -> {
                    sb.appendLine("  ${toPlainUnicodeText(seg.text)}")
                }
                is FormattedBodySegment.TableBlock -> {
                    sb.appendLine(formatTablePlainText(seg.table))
                }
                is FormattedBodySegment.CodeBlock -> {
                    seg.text.lines().forEach { sb.appendLine("  $it") }
                }
                FormattedBodySegment.Spacer -> sb.appendLine()
            }
        }
        return sb.toString().trimEnd()
    }
}
