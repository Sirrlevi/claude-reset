package com.sirrlevi.claudereset.automation

import android.graphics.Rect
import android.view.accessibility.AccessibilityNodeInfo
import java.util.Locale

data class ConversationIdentity(
    val title: String,
    val anchor: String
) {
    fun matches(currentText: String): Boolean {
        val normalized = normalize(currentText)
        return title.isNotBlank() &&
            anchor.isNotBlank() &&
            normalized.contains(normalize(title)) &&
            normalized.contains(normalize(anchor))
    }

    companion object {
        private val ignoredExact = setOf(
            "claude", "new chat", "search", "chats", "projects", "artifacts",
            "settings", "share", "more", "menu", "recent", "today", "yesterday",
            "thinking", "opus", "sonnet", "haiku", "upgrade", "reply to claude"
        )

        private fun isUiText(value: String): Boolean {
            val lower = value.lowercase(Locale.ROOT)
            return normalize(value) in ignoredExact ||
                lower.contains("limit reached") ||
                lower.contains("usage limit") ||
                lower.startsWith("resets ") ||
                lower.startsWith("reply to ") ||
                lower == "upgrade" ||
                lower == "continue" ||
                lower == "retry"
        }

        fun capture(root: AccessibilityNodeInfo, currentText: String): ConversationIdentity? {
            val lines = currentText.lines()
                .map { it.trim() }
                .filter { it.length in 3..260 }
                .distinct()

            val titleFromViewId = findTitleByViewId(root)
            val titleFromTop = findTopBarCandidate(root)
            val title = (titleFromViewId ?: titleFromTop
                ?: lines.firstOrNull { it.length in 4..100 && !isUiText(it) })
                ?.take(100)
                ?.trim()
                ?: return null

            val anchor = lines.firstOrNull { line ->
                line.length in 36..260 &&
                    normalize(line) != normalize(title) &&
                    line.count { it.isLetter() } >= 18 &&
                    !isUiText(line)
            }?.take(120)?.trim() ?: return null

            if (normalize(title) == normalize(anchor)) return null
            return ConversationIdentity(title, anchor)
        }

        private fun findTitleByViewId(root: AccessibilityNodeInfo): String? {
            val stack = ArrayDeque<AccessibilityNodeInfo>()
            stack.add(root)
            while (stack.isNotEmpty()) {
                val node = stack.removeLast()
                val id = node.viewIdResourceName?.lowercase(Locale.ROOT).orEmpty()
                val text = node.text?.toString()?.trim().orEmpty()
                if ((id.contains("title") || id.contains("toolbar") || id.contains("conversation_name")) &&
                    text.length in 4..100 && !isUiText(text)
                ) return text
                for (i in 0 until node.childCount) node.getChild(i)?.let { stack.add(it) }
            }
            return null
        }

        private fun findTopBarCandidate(root: AccessibilityNodeInfo): String? {
            val rootBounds = Rect()
            root.getBoundsInScreen(rootBounds)
            val maxY = rootBounds.top + (rootBounds.height() * 0.22f).toInt()
            val candidates = mutableListOf<Pair<Int, String>>()
            val stack = ArrayDeque<AccessibilityNodeInfo>()
            stack.add(root)
            while (stack.isNotEmpty()) {
                val node = stack.removeLast()
                val value = node.text?.toString()?.trim().orEmpty()
                if (value.length in 4..100 && !isUiText(value)) {
                    val bounds = Rect()
                    node.getBoundsInScreen(bounds)
                    if (bounds.top in rootBounds.top..maxY) candidates.add(bounds.top to value)
                }
                val description = node.contentDescription?.toString()?.trim().orEmpty()
                if (description.length in 4..100 && !isUiText(description)) {
                    val bounds = Rect()
                    node.getBoundsInScreen(bounds)
                    if (bounds.top in rootBounds.top..maxY) candidates.add(bounds.top to description)
                }
                for (i in 0 until node.childCount) node.getChild(i)?.let { stack.add(it) }
            }
            return candidates.sortedBy { it.first }.firstOrNull()?.second
        }

        fun normalize(value: String): String =
            value.lowercase(Locale.ROOT).replace(Regex("\\s+"), " ").trim()
    }
}
