package com.sirrlevi.claudereset.core

import java.time.Duration
import java.time.LocalDate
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
        val lower = text.lowercase(Locale.ROOT)
        val weekly = lower.contains("weekly limit") || lower.contains("weekly usage")
        val sessionSignal = lower.contains("5-hour limit") ||
            lower.contains("5 hour limit") ||
            lower.contains("five-hour limit") ||
            lower.contains("session limit")
        val reached = lower.contains("limit reached") ||
            lower.contains("you've reached") ||
            lower.contains("you have reached") ||
            lower.contains("reached your limit")

        if (!sessionSignal || !reached || weekly) return null

        val relativeMatch = Regex(
            "(?i)(?:resets?|try again|available again)\\s+(?:in|after)\\s+([^\\n.!]+)"
        ).find(text)

        if (relativeMatch != null) {
            val chunk = relativeMatch.groupValues[1]
            var seconds = 0L
            durationPart.findAll(chunk).forEach { match ->
                val amount = match.groupValues[1].toLongOrNull() ?: 0L
                val unit = match.groupValues[2].lowercase(Locale.ROOT)
                seconds += if (unit.startsWith("h")) amount * 3600L else amount * 60L
            }
            if (seconds > 0L && seconds <= 7L * 24L * 3600L) {
                val at = nowMillis + seconds * 1000L
                return ResetDetection(at, "Session limit countdown: " + chunk.trim())
            }
        }

        val absoluteMatch = Regex(
            "(?i)(?:resets?|try again|available again)[^\\n]{0,70}?\\b([0-9]{1,2})(?::([0-9]{2}))?\\s*(am|pm)?\\b"
        ).find(text)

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
            val timestamp = candidate.atZone(zone).toInstant().toEpochMilli()
            return ResetDetection(timestamp, "Session limit reset time: " + absoluteMatch.value.trim())
        }

        return null
    }
}
