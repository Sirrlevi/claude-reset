package com.sirrlevi.claudereset.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.LocalDateTime
import java.time.ZoneId

class LimitParserTest {
    private fun instant(hour: Int, minute: Int): Long =
        LocalDateTime.of(2026, 12, 2, hour, minute)
            .atZone(ZoneId.systemDefault())
            .toInstant()
            .toEpochMilli()

    @Test
    fun parsesExactSessionResetTime() {
        val now = instant(14, 0)
        val result = LimitParser.parse("5-hour limit reached - resets at 3:30 PM", now)
        assertNotNull(result)
        assertEquals(instant(15, 30), result!!.resetAtMillis)
    }

    @Test
    fun parsesRelativeResetCountdown() {
        val now = instant(10, 0)
        val result = LimitParser.parse("5-hour limit reached. Try again in 1h 30m.", now)
        assertNotNull(result)
        assertEquals(now + 90L * 60L * 1000L, result!!.resetAtMillis)
    }

    @Test
    fun ignoresWeeklyLimit() {
        val result = LimitParser.parse("You've reached your weekly limit. It resets Monday at 8:00 AM.", instant(10, 0))
        assertNull(result)
    }

    @Test
    fun parsesClaudeAndroidSplitLimitCardLikeScreenshot() {
        val now = instant(8, 25)
        val screen = """
            WhatsApp-style chat make...
            Usage limit reached
            Claude is AI and can make mistakes.
            Limit reached
            Resets at 9:10 AM
            Upgrade
            Reply to Claude...
        """.trimIndent()
        val result = LimitParser.parse(screen, now)
        assertNotNull(result)
        assertEquals(instant(9, 10), result!!.resetAtMillis)
    }

    @Test
    fun doesNotConfuseWeeklyLimitCardWithSessionReset() {
        val screen = """
            Weekly limit reached
            Resets at 9:10 AM
            Limit reached
            Resets at 10:00 AM
        """.trimIndent()
        assertNull(LimitParser.parse(screen, instant(8, 25)))
    }
}
