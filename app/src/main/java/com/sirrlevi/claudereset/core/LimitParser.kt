package com.sirrlevi.claudereset.core

import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId
import java.util.Locale

data class ResetDetection(
    val resetAtMillis: Long,
    val detail: String
)

object LimitParser {
    private val durationPart =
        Regex("(?i)([0-9]+)\\s*(h|hr|hrs|hour|hours|m|min|mins|minute|minutes)")

    fun parse(text: String, nowMillis: Long = System.currentTimeMillis()): ResetDetection? {
        val lines = text.lines().map { it.trim() }.filter { it.isNotBlank() }
        if (lines.isEmpty()) return null

        val weeklyReached = lines.any { line ->
            val lower = line.lowercase(Locale.ROOT)
            lower.contains("weekly") &&
                (isReached(lower) || lower.contains("limit reached"))
        }
        if (weeklyReached) return null

        val explicitSession = lines.firstOrNull { line ->
            isSessionSignal(line) && isReached(line)
        }
        val genericLimit = lines.firstOrNull { isReached(it) }
        val resetLine = lines.firstOrNull { isResetLine(it) }

        // The Android Claude app can render the heading and reset time as separate
        // accessibility nodes: "Limit reached" followed by "Resets at 9:10 AM".
        // Accept this visible UI pattern only when a reset line is also present
        // and no weekly-limit message is shown.
        val message = when {
            explicitSession != null -> listOf(explicitSession, resetLine.orEmpty()).joinToString(" ")
            genericLimit != null && resetLine != null -> "$genericLimit $resetLine"
            else -> return null
        }

        val relativeMatch = Regex(
            "(?i)(?:resets?|try again|available again)\\s+(?:in|after)\\s+([^\\n.!]+)"
        ).find(message)

        if (relativeMatch != null) {
            val chunk = relativeMatch.groupValues[1]
            var seconds = 0L
            durationPart.findAll(chunk).forEach { match ->
                val amount = match.groupValues[1].toLongOrNull() ?: 0L
                val unit = match.groupValues[2].lowercase(Locale.ROOT)
                seconds += if (unit.startsWith("h")) amount * 3600L else amount * 60L
            }
            if (seconds > 0L && seconds <= 7L * 24L * 3600L) {
                return ResetDetection(
                    nowMillis + seconds * 1000L,
                    "Claude usage limit countdown: " + chunk.trim()
                )
            }
        }

        val absoluteMatch = Regex(
            "(?i)(?:resets?|try again|available again)\\s+(?:at|on)\\s+([0-9]{1,2})(?::([0-9]{2}))?\\s*(am|pm)?\\b"
        ).find(message)

        if (absoluteMatch != null) {
            val rawHour = absoluteMatch.groupValues[1].toIntOrNull() ?: return null
            val minute = absoluteMatch.groupValues[2].ifBlank { "0" }.toIntOrNull() ?: 0
            val meridiem = absoluteMatch.groupValues[3].lowercase(Locale.ROOT)
            if (minute !in 0..59) return null

            val hour = when (meridiem) {
                "am" -> if (rawHour == 12) 0 else rawHour
                "pm" -> if (rawHour == 12) 12 else rawHour + 12
                else -> rawHour
            }
            if (hour !in 0..23 || (meridiem.isNotBlank() && rawHour !in 1..12)) return null

            val zone = ZoneId.systemDefault()
            val now = LocalDateTime.ofInstant(java.time.Instant.ofEpochMilli(nowMillis), zone)
            var candidate = LocalDateTime.of(now.toLocalDate(), LocalTime.of(hour, minute))
            if (!candidate.isAfter(now.plusSeconds(30))) candidate = candidate.plusDays(1)
            return ResetDetection(
                candidate.atZone(zone).toInstant().toEpochMilli(),
                "Claude usage limit reset time: " + absoluteMatch.value.trim()
            )
        }
        return null
    }

    private fun isSessionSignal(line: String): Boolean {
        val lower = line.lowercase(Locale.ROOT)
        return lower.contains("5-hour limit") ||
            lower.contains("5 hour limit") ||
            lower.contains("five-hour limit") ||
            lower.contains("session limit")
    }

    private fun isReached(line: String): Boolean {
        val lower = line.lowercase(Locale.ROOT)
        return lower.contains("limit reached") ||
            lower.contains("you've reached") ||
            lower.contains("you’ve reached") ||
            lower.contains("you have reached") ||
            lower.contains("reached your limit")
    }

    private fun isResetLine(line: String): Boolean {
        val lower = line.lowercase(Locale.ROOT)
        return lower.contains("resets at") ||
            lower.contains("resets in") ||
            lower.contains("resets after") ||
            lower.contains("try again in") ||
            lower.contains("try again at") ||
            lower.contains("available again")
    }
}
