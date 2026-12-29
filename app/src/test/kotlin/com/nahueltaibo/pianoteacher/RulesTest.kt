package com.nahueltaibo.pianoteacher

import com.nahueltaibo.pianoteacher.data.*
import java.time.LocalDate
import org.junit.Assert.*
import org.junit.Test

class RulesTest {
    private val today = LocalDate.of(2026, 12, 29)
    private fun days(vararg ago: Long) = ago.map { today.minusDays(it) }.toSet()

    @Test fun `stars as on the design`() {
        assertEquals(listOf(0, 1, 2, 2, 3, 3), listOf(49, 78, 80, 93, 95, 100).map(::stars))
    }

    @Test fun `better plays and harder songs earn more XP`() {
        assertEquals(38, xp(93, 1)); assertTrue(xp(93, 5) > xp(93, 1)); assertTrue(xp(60, 1) < xp(90, 1)); assertEquals(0, xp(0, 9))
    }

    @Test fun `days in a row`() {
        assertEquals(0, streak(days(), today))
        assertEquals(3, streak(days(0, 1, 2), today))
        assertEquals("today still to come", 2, streak(days(1, 2), today))
    }

    @Test fun `one missed day a week keeps the run, two do not`() {
        assertEquals(4, streak(days(0, 1, 3, 4), today))
        assertEquals(2, streak(days(0, 1, 4, 5), today))
        assertEquals("second miss in the same week", 3, streak(days(0, 2, 3, 5, 6), today))
        assertEquals("next miss is over a week later", 9, streak(days(0, 2, 3, 4, 5, 6, 7, 8, 10), today))
        assertEquals("missed yesterday, nothing yet today", 2, streak(days(2, 3), today))
        assertEquals(0, streak(days(3, 4), today))
    }
}
