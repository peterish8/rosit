package com.peterish8.rosit.ui

import java.time.DayOfWeek
import java.time.YearMonth
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class UiLogicTest {
    private var now = 1_000L
    private val session = LockSession { now }

    @Test
    fun newProcessStartsLockedAndLeavingLocksAgain() {
        assertFalse(session.unlocked.value)
        session.unlock()
        assertTrue(session.unlocked.value)
        session.onBackground()
        assertFalse(session.unlocked.value)
    }

    @Test
    fun ownPickerKeepsSessionOnlyWithinGrace() {
        session.unlock()
        session.expectExternal()
        session.onBackground()
        now += 1_000
        session.onForeground()
        assertTrue(session.unlocked.value)

        // The exemption is used up: the next departure locks.
        session.onBackground()
        assertFalse(session.unlocked.value)

        session.unlock()
        session.expectExternal()
        session.onBackground()
        now += LockSession.EXTERNAL_GRACE_MS + 1
        session.onForeground()
        assertFalse(session.unlocked.value)
    }

    @Test
    fun overlayThatNeverStoppedTheAppDoesNotExemptTheNextDeparture() {
        session.unlock()
        session.expectExternal()
        session.onWindowFocused()
        session.onBackground()
        assertFalse(session.unlocked.value)

        session.expectExternal()
        session.unlock()
        session.onBackground()
        assertFalse(session.unlocked.value)
    }

    @Test
    fun idleLocksUnlessInteractingOrRecording() {
        session.unlock()
        now += LockSession.IDLE_MS - 1
        session.lockIfIdle()
        assertTrue(session.unlocked.value)
        session.onInteraction()
        session.busy = true
        now += LockSession.IDLE_MS
        session.lockIfIdle()
        assertTrue(session.unlocked.value)
        session.busy = false
        session.lockIfIdle()
        assertFalse(session.unlocked.value)
    }

    @Test
    fun onlyKnownPrivateRoutesAreAccepted() {
        assertEquals("memory/abc-123", RositRoutes.parse("rosit://memory/abc-123"))
        assertEquals("trash", RositRoutes.parse("trash"))
        assertEquals("keepsakes", RositRoutes.parse("rosit://keepsakes"))
        assertEquals("diary", RositRoutes.parse("rosit://diary"))
        assertEquals("diary", RositRoutes.parse("rosit://timeline"))
        assertEquals("diary", RositRoutes.parse("notes"))
        assertEquals("editor?mode=note", RositRoutes.parse("rosit://capture"))
        assertNull(RositRoutes.parse("rosit://memory/../trash"))
        assertNull(RositRoutes.parse("rosit://backup"))
        assertNull(RositRoutes.parse("https://example.com/home"))
        assertNull(RositRoutes.parse(null))
    }

    @Test
    fun calendarPadsToFirstWeekday() {
        // 1 December 2026 is a Tuesday.
        val cells = monthCells(YearMonth.of(2026, 12), DayOfWeek.MONDAY)
        assertNull(cells[0])
        assertEquals(1, cells[1]?.dayOfMonth)
        assertEquals(32, cells.size)
        assertEquals(2, monthCells(YearMonth.of(2026, 12), DayOfWeek.SUNDAY).indexOfFirst { it != null })
    }
}
