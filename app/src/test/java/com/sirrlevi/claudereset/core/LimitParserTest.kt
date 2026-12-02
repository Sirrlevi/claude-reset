package com.sirrlevi.claudereset.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertNotNull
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
    fun doesNotLetWeeklyPanelHideSessionMessage() {
        val result = LimitParser.parse(
            "5-hour limit reached - resets at 3:30 PM\nWeekly limit resets Friday at 6:00 PM",
            instant(14, 0)
        )
        assertNotNull(result)
        assertEquals(instant(15, 30), result!!.resetAtMillis)
    }
}
