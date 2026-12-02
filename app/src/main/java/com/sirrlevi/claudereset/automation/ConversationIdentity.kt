package com.sirrlevi.claudereset.automation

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
        private val ignored = setOf(
            "claude", "new chat", "search", "chats", "projects", "artifacts",
            "settings", "share", "more", "menu", "recent", "today", "yesterday",
            "thinking", "sonnet", "opus", "haiku"
        )

        fun capture(root: AccessibilityNodeInfo, currentText: String): ConversationIdentity? {
            val lines = currentText.lines()
                .map { it.trim() }
                .filter { it.length in 3..220 }
                .distinct()

            val titleFromViewId = findTitleByViewId(root)
            val title = titleFromViewId ?: lines.firstOrNull { line ->
                line.length in 3..90 &&
                    normalize(line) !in ignored &&
                    !line.contains("limit reached", true)
            } ?: return null

            val anchor = lines.firstOrNull { line ->
                line.length in 32..220 &&
                    normalize(line) != normalize(title) &&
                    line.count { it.isLetter() } >= 18 &&
                    !line.contains("limit reached", true) &&
                    !line.contains("resets", true)
            } ?: return null

            return ConversationIdentity(title.trim(), anchor.trim())
        }

        private fun findTitleByViewId(root: AccessibilityNodeInfo): String? {
            val stack = ArrayDeque<AccessibilityNodeInfo>()
            stack.add(root)
            while (stack.isNotEmpty()) {
                val node = stack.removeLast()
                val id = node.viewIdResourceName?.lowercase(Locale.ROOT).orEmpty()
                val text = node.text?.toString()?.trim().orEmpty()
                if (id.contains("title") && text.length in 3..90 && normalize(text) !in ignored) {
                    return text
                }
                for (i in 0 until node.childCount) {
                    node.getChild(i)?.let { stack.add(it) }
                }
            }
            return null
        }

        fun normalize(value: String): String =
            value.lowercase(Locale.ROOT).replace(Regex("\\s+"), " ").trim()
    }
}
