package com.jckfr.salah

import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneOffset
import java.time.ZonedDateTime

class LockRuleTest {
    private val date = LocalDate.of(2026, 11, 10)
    private fun at(h: Int, m: Int = 0) = ZonedDateTime.of(date.atTime(h, m), ZoneOffset.UTC)
    // fajr 05:00, sunrise 06:30, dhuhr 12:00, asr 15:00, maghrib 17:00, isha 18:30
    private val day = DayTimes(date, listOf(at(5), at(6, 30), at(12), at(15), at(17), at(18, 30)))
    private val none = IntArray(5)

    @Test fun locksOnlyAfterDelay() {
        assertEquals(-1, Lock.activeIndex(day, at(12, 10), none, 15))
        assertEquals(1, Lock.activeIndex(day, at(12, 15), none, 15))
    }

    @Test fun nothingBeforeFajrOrAfterSunrise() {
        assertEquals(-1, Lock.activeIndex(day, at(4), none, 0))
        assertEquals(0, Lock.activeIndex(day, at(6), none, 0))
        assertEquals(-1, Lock.activeIndex(day, at(7), none, 0)) // Fajr is over at sunrise
    }

    @Test fun adhanWinsAMinuteSharedWithABlockStart() {
        // Dhuhr's block (12:00 + 180 min) lands on Asr's adhan at 15:00; Dhuhr's event comes first in the list.
        val e = Alarms.nextEvent(listOf(day), at(14), 0, 180, 0)!!
        assertEquals(Triple(at(15), 2, Alarms.ADHAN), Triple(e.at, e.prayer, e.kind))
    }

    @Test fun snoozeEndBringsTheBlockBack() {
        val e = Alarms.nextEvent(listOf(day), at(14), 0, 0, at(14, 10).toInstant().toEpochMilli())!!
        assertEquals(Triple(at(14, 10), -1, Alarms.LOCK), Triple(e.at, e.prayer, e.kind))
    }

    @Test fun reminderComesBeforeItsAdhan() {
        val e = Alarms.nextEvent(listOf(day), at(16, 49), 10, 0, 0)!!
        assertEquals(Triple(at(16, 50), 3, Alarms.PRE), Triple(e.at, e.prayer, e.kind))
    }

    @Test fun midnightRefreshesTheDayAfterIsha() {
        val next = DayTimes(date.plusDays(1), listOf(at(5), at(6, 30), at(12), at(15), at(17), at(18, 30)).map { it.plusDays(1) })
        val e = Alarms.nextEvent(listOf(day, next), at(23), 0, 0, 0)!!
        assertEquals(Triple(at(0).plusDays(1), -1, Alarms.LOCK), Triple(e.at, e.prayer, e.kind))
    }

    @Test fun loggedPrayerDoesNotLock() {
        assertEquals(-1, Lock.activeIndex(day, at(15, 30), intArrayOf(0, 0, St.LATE, 0, 0), 0))
        assertEquals(4, Lock.activeIndex(day, at(23), none, 0))
    }
}
