package app.getbunker.rcon

import app.getbunker.rcon.core.WipeMath
import app.getbunker.rcon.core.WipePlan
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.ZonedDateTime
import java.time.ZoneOffset

class WipeTest {
    private fun utc(y: Int, mo: Int, d: Int, h: Int = 0, mi: Int = 0) = ZonedDateTime.of(y, mo, d, h, mi, 0, 0, ZoneOffset.UTC).toInstant().toEpochMilli()

    @Test fun forcedWipeIsFirstThursdayAt2pmEastern() {
        // January 2027: the first Thursday is the 7th; 2pm EST = 19:00 UTC.
        assertEquals(utc(2027, 1, 7, 19), WipeMath.nextForced(utc(2026, 12, 20)))
        // July 2027 (summer time in the US): Thursday 1 July, 2pm EDT = 18:00 UTC.
        assertEquals(utc(2027, 7, 1, 18), WipeMath.nextForced(utc(2027, 6, 15)))
        // On the day, after the wipe, it moves to next month.
        assertEquals(utc(2027, 2, 4, 19), WipeMath.nextForced(utc(2027, 1, 7, 20)))
    }

    @Test fun customRepeatsForward() {
        val first = utc(2026, 12, 3, 19)
        val weekly = WipePlan(WipePlan.CUSTOM, first, 7)
        assertEquals(utc(2026, 12, 24, 19), WipeMath.nextCustom(weekly, utc(2026, 12, 20)))
        assertNull(WipeMath.nextCustom(weekly.copy(repeatDays = 0), utc(2026, 12, 20)))
    }

    @Test fun soonerOfCustomAndForced() {
        val weekly = WipePlan(WipePlan.CUSTOM, utc(2026, 12, 3, 19), 7)
        val (at, forced) = WipeMath.next(weekly, utc(2026, 12, 20))
        assertEquals(utc(2026, 12, 24, 19), at); assertFalse(forced)
        val (at2, forced2) = WipeMath.next(WipePlan(), utc(2026, 12, 20))
        assertEquals(utc(2027, 1, 7, 19), at2); assertTrue(forced2)
    }

    @Test fun warningsComeOnceEach() {
        val wipe = utc(2027, 1, 7, 19)
        assertNull(WipeMath.warningDue(wipe, wipe - 61 * 60_000L, emptySet()))
        assertEquals(60, WipeMath.warningDue(wipe, wipe - 59 * 60_000L, emptySet()))
        assertNull(WipeMath.warningDue(wipe, wipe - 58 * 60_000L, setOf(60)))
        // Opened 8 minutes before: one "10 minutes" warning, not 60 and 30 as well.
        assertEquals(10, WipeMath.warningDue(wipe, wipe - 8 * 60_000L, emptySet()))
        assertNull(WipeMath.warningDue(wipe, wipe + 1000, emptySet()))
        assertEquals("Server wipe in 1 minute!", WipeMath.warningText(1, false))
    }

    @Test fun countdownText() {
        assertEquals("3d 4h", WipeMath.countdown((3 * 1440 + 4 * 60 + 5) * 60_000L))
        assertEquals("12m", WipeMath.countdown(12 * 60_000L))
    }
}
