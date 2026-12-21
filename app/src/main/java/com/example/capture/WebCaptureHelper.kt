package com.example.capture

import android.net.Uri
import com.example.data.BlockRole
import com.example.data.ContentBlock
import com.example.data.DocumentCategory
import com.example.parser.NotebookLmParser
import com.example.parser.ParsedDocumentResult
import org.json.JSONArray
import org.json.JSONObject
import org.json.JSONTokener
import java.util.Locale

sealed interface UrlValidationResult {
    data class Valid(val normalizedUrl: String) : UrlValidationResult
    data class Invalid(val reason: String) : UrlValidationResult
}

data class CapturedPagePayload(
    val title: String,
    val sourceUrl: String,
    val requiresLogin: Boolean,
    val selectedText: String,
    val blocks: List<ContentBlock>,
    val rawText: String
)

object WebCaptureHelper {

    private val allowedHostSuffixes = listOf(
        "notebooklm.google.com",
        "notebooklm.google",
        "notebook.google.com",
        "notebook.google"
    )

    private val uiNoiseExact = setOf(
        "copy", "share", "save to note", "good response", "bad response",
        "pin", "refresh", "close", "menu", "more", "settings", "sign in",
        "thumb_up", "thumb_down", "content_copy", "add", "search",
        "sources", "chat", "studio", "notes", "audio overview", "briefing doc"
    )

    fun validateNotebookUrl(input: String): UrlValidationResult {
        val trimmed = input.trim().trimEnd('.', ',', ';', ')')
        if (trimmed.isEmpty()) {
            return UrlValidationResult.Invalid("Paste a public NotebookLM link first.")
        }
        val candidate = if (!trimmed.contains("://")) "https://$trimmed" else trimmed
        val uri = runCatching { Uri.parse(candidate) }.getOrNull()
            ?: return UrlValidationResult.Invalid("That doesn't look like a valid link.")

        val scheme = uri.scheme?.lowercase(Locale.ROOT).orEmpty()
        if (scheme != "https") {
            return UrlValidationResult.Invalid("Only secure https:// NotebookLM links are supported.")
        }
        val host = uri.host?.lowercase(Locale.ROOT).orEmpty()
        if (!isAllowedHost(host)) {
            return UrlValidationResult.Invalid("Please enter a notebooklm.google.com or notebook.google.com link.")
        }
        return UrlValidationResult.Valid(uri.toString())
    }

    fun isAllowedHost(host: String?): Boolean {
        if (host.isNullOrBlank()) return false
        val lower = host.lowercase(Locale.ROOT)
        return allowedHostSuffixes.any { suffix ->
            lower == suffix || lower.endsWith(".$suffix")
        }
    }

    fun isSignInHost(host: String?): Boolean {
        if (host.isNullOrBlank()) return false
        val lower = host.lowercase(Locale.ROOT)
        return lower == "accounts.google.com" || lower.endsWith(".accounts.google.com")
    }

    fun isConsentHost(host: String?): Boolean {
        if (host.isNullOrBlank()) return false
        val lower = host.lowercase(Locale.ROOT)
        return lower == "consent.google.com" || lower == "consent.youtube.com"
    }

    fun extractUrlIfSoleLink(text: String): String? {
        val trimmed = text.trim()
        if (trimmed.contains('\n') || trimmed.contains(' ')) return null
        return when (val result = validateNotebookUrl(trimmed)) {
            is UrlValidationResult.Valid -> result.normalizedUrl
            is UrlValidationResult.Invalid -> null
        }
    }

    /**
     * Read-only JavaScript extractor executed only on explicit user tap.
     * Avoids addJavascriptInterface and returns a JSON string safely parsed in Kotlin.
     */
    val DOM_EXTRACTION_SCRIPT: String = """
        (function() {
          try {
            var host = (window.location.hostname || '').toLowerCase();
            var requiresLogin = host.indexOf('accounts.google.com') !== -1 ||
              !!document.querySelector('input[type="password"]');

            var rawTitle = (document.title || '').replace(/\s*[-|•]\s*(?:NotebookLM|Notebook)\s*$/i, '').trim();
            var h1 = document.querySelector('main h1, [role="main"] h1, h1');
            var title = (h1 && h1.innerText ? h1.innerText.trim() : '') || rawTitle || 'NotebookLM Capture';

            var selection = '';
            try {
              selection = (window.getSelection() ? window.getSelection().toString() : '').trim();
            } catch (e) {}

            var root = document.querySelector('main, [role="main"], article') || document.body;
            var blocks = [];
            var seen = {};

            function isVisible(el) {
              if (!el || el.nodeType !== 1) return false;
              var style = window.getComputedStyle(el);
              if (style.display === 'none' || style.visibility === 'hidden' || style.opacity === '0') return false;
              return true;
            }

            function cleanText(str) {
              return (str || '').replace(/\u00a0/g, ' ').replace(/[ \t]+/g, ' ').replace(/\n{3,}/g, '\n\n').trim();
            }

            function pushBlock(role, text) {
              var t = cleanText(text);
              if (!t || t.length < 3) return;
              var key = role + '::' + t.substring(0, 120);
              if (seen[key]) return;
              seen[key] = true;
              blocks.push({ role: role, text: t });
            }

            function detectRole(el) {
              var cls = ((el.className || '') + ' ' + (el.getAttribute('data-testid') || '') + ' ' +
                (el.getAttribute('data-role') || '') + ' ' + (el.getAttribute('aria-label') || '')).toLowerCase();
              if (cls.indexOf('from-user') !== -1 || cls.indexOf('user-query') !== -1 ||
                  cls.indexOf('user-message') !== -1 || cls.indexOf('query-text') !== -1) {
                return 'USER';
              }
              if (cls.indexOf('to-user') !== -1 || cls.indexOf('model-response') !== -1 ||
                  cls.indexOf('assistant') !== -1 || cls.indexOf('response-text') !== -1 ||
                  cls.indexOf('chat-message') !== -1) {
                return 'ASSISTANT';
              }
              var tag = el.tagName.toLowerCase();
              if (tag === 'h1' || tag === 'h2' || tag === 'h3' || tag === 'h4') return 'HEADING';
              if (tag === 'blockquote') return 'QUOTE';
              if (tag === 'li') return 'LIST';
              return 'NOTE';
            }

            // First try explicit chat turn containers if present
            var chatSelectors = [
              '.from-user-container', '.to-user-container',
              '[class*="user-query"]', '[class*="model-response"]',
              '[data-message-author-role]', '.chat-message', '.message-content'
            ].join(',');
            var chatNodes = root.querySelectorAll(chatSelectors);

            if (chatNodes && chatNodes.length > 0) {
              for (var i = 0; i < chatNodes.length; i++) {
                var cNode = chatNodes[i];
                if (!isVisible(cNode)) continue;
                var attrRole = (cNode.getAttribute('data-message-author-role') || '').toLowerCase();
                var role = attrRole === 'user' ? 'USER' : (attrRole === 'assistant' || attrRole === 'model' ? 'ASSISTANT' : detectRole(cNode));
                pushBlock(role, cNode.innerText);
              }
            }

            // Also grab structured report/note sections
            var docNodes = root.querySelectorAll('h1, h2, h3, h4, p, blockquote, li');
            for (var j = 0; j < docNodes.length; j++) {
              var node = docNodes[j];
              if (!isVisible(node)) continue;
              if (node.closest('nav, header, footer, button, [role="navigation"], [role="toolbar"]')) continue;
              var r = detectRole(node);
              var txt = node.innerText || '';
              if (r === 'LIST') txt = '• ' + cleanText(txt);
              pushBlock(r, txt);
              if (blocks.length >= 250) break;
            }

            // Fallback to visible main innerText if structured query returned almost nothing
            var fullText = '';
            if (blocks.length < 2 && root && root.innerText) {
              fullText = cleanText(root.innerText).substring(0, 40000);
            }

            return JSON.stringify({
              title: title,
              url: window.location.href,
              requiresLogin: requiresLogin,
              selectedText: selection,
              blocks: blocks,
              fallbackText: fullText
            });
          } catch (err) {
            return JSON.stringify({ error: String(err) });
          }
        })();
    """.trimIndent()

    fun parseEvaluationResult(
        rawJsResult: String?,
        fallbackUrl: String,
        selectionOnly: Boolean
    ): CapturedPagePayload? {
        if (rawJsResult.isNullOrBlank() || rawJsResult == "null") return null
        val jsonString = runCatching {
            val decoded = JSONTokener(rawJsResult).nextValue()
            if (decoded is String) decoded else rawJsResult
        }.getOrNull() ?: return null

        val obj = runCatching { JSONObject(jsonString) }.getOrNull() ?: return null
        if (obj.has("error")) return null

        val title = obj.optString("title").trim().ifBlank { "NotebookLM Capture" }
        val sourceUrl = obj.optString("url").trim().ifBlank { fallbackUrl }
        val requiresLogin = obj.optBoolean("requiresLogin", false)
        val selectedText = obj.optString("selectedText").trim()

        if (selectionOnly) {
            if (selectedText.isBlank()) {
                return CapturedPagePayload(
                    title = title,
                    sourceUrl = sourceUrl,
                    requiresLogin = requiresLogin,
                    selectedText = "",
                    blocks = emptyList(),
                    rawText = ""
                )
            }
            val parsedSelection = NotebookLmParser.parse(selectedText)
            return CapturedPagePayload(
                title = title,
                sourceUrl = sourceUrl,
                requiresLogin = requiresLogin,
                selectedText = selectedText,
                blocks = parsedSelection.blocks,
                rawText = selectedText
            )
        }

        val parsedBlocks = mutableListOf<ContentBlock>()
        val array: JSONArray? = obj.optJSONArray("blocks")
        if (array != null) {
            for (i in 0 until array.length()) {
                val item = array.optJSONObject(i) ?: continue
                val text = item.optString("text").trim()
                if (isNoiseText(text)) continue
                val roleStr = item.optString("role").uppercase(Locale.ROOT)
                val role = runCatching { BlockRole.valueOf(roleStr) }.getOrDefault(BlockRole.NOTE)
                parsedBlocks.add(
                    ContentBlock(
                        orderIndex = parsedBlocks.size,
                        role = role,
                        text = text,
                        citations = NotebookLmParser.extractCitations(text),
                        isSelected = true
                    )
                )
            }
        }

        val fallbackText = obj.optString("fallbackText").trim()
        val finalBlocks = if (parsedBlocks.isNotEmpty()) {
            parsedBlocks
        } else if (fallbackText.isNotBlank()) {
            NotebookLmParser.parse(fallbackText).blocks
        } else {
            emptyList()
        }

        val rawText = buildString {
            finalBlocks.forEach { block ->
                when (block.role) {
                    BlockRole.HEADING -> appendLine("## ${block.text}")
                    BlockRole.USER -> appendLine("You: ${block.text}")
                    BlockRole.ASSISTANT -> appendLine("NotebookLM: ${block.text}")
                    BlockRole.QUOTE -> appendLine("> ${block.text}")
                    else -> appendLine(block.text)
                }
                appendLine()
            }
        }.trim()

        return CapturedPagePayload(
            title = title,
            sourceUrl = sourceUrl,
            requiresLogin = requiresLogin,
            selectedText = selectedText,
            blocks = finalBlocks,
            rawText = rawText
        )
    }

    fun inferCategory(blocks: List<ContentBlock>): DocumentCategory {
        val chatCount = blocks.count { it.role == BlockRole.USER || it.role == BlockRole.ASSISTANT }
        val headingCount = blocks.count { it.role == BlockRole.HEADING }
        return when {
            chatCount >= 2 -> DocumentCategory.CHAT
            headingCount >= 2 || blocks.sumOf { it.text.length } > 700 -> DocumentCategory.REPORT
            else -> DocumentCategory.NOTE
        }
    }

    fun toParsedResult(payload: CapturedPagePayload): ParsedDocumentResult {
        return ParsedDocumentResult(
            suggestedTitle = payload.title,
            suggestedCategory = inferCategory(payload.blocks),
            blocks = payload.blocks
        )
    }

    private fun isNoiseText(text: String): Boolean {
        if (text.length < 3) return true
        val lower = text.lowercase(Locale.ROOT).trim()
        return lower in uiNoiseExact
    }
}
