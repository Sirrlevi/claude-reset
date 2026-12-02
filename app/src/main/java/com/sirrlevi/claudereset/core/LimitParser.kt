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
        var sessionMessage: String? = lines.firstOrNull { isSessionLimitLine(it) }

        if (sessionMessage == null) {
            for (index in lines.indices) {
                val current = lines[index]
                val next = lines.getOrNull(index + 1).orEmpty()
                val combined = (current + " " + next).trim()
                if (isSessionSignal(current) && isReached(current) &&
                    !current.contains("weekly", true)
                ) {
                    sessionMessage = combined
                    break
                }
            }
        }

        val message = sessionMessage ?: return null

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
                    "Session limit countdown: " + chunk.trim()
                )
            }
        }

        val absoluteMatch = Regex(
            "(?i)(?:resets?|try again|available again)[^\\n]{0,70}?\\b([0-9]{1,2})(?::([0-9]{2}))?\\s*(am|pm)?\\b"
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
            if (hour !in 0..23) return null
            if (meridiem.isNotBlank() && rawHour !in 1..12) return null

            val zone = ZoneId.systemDefault()
            val now = LocalDateTime.ofInstant(java.time.Instant.ofEpochMilli(nowMillis), zone)
            var candidate = LocalDateTime.of(now.toLocalDate(), LocalTime.of(hour, minute))
            if (!candidate.isAfter(now.plusSeconds(30))) candidate = candidate.plusDays(1)
            return ResetDetection(
                candidate.atZone(zone).toInstant().toEpochMilli(),
                "Session limit reset time: " + absoluteMatch.value.trim()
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
            lower.contains("you have reached") ||
            lower.contains("reached your limit")
    }

    private fun isSessionLimitLine(line: String): Boolean =
        isSessionSignal(line) && isReached(line) && !line.contains("weekly", true)
}
