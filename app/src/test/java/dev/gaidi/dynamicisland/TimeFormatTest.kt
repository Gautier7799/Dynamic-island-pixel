package dev.gaidi.dynamicisland

import dev.gaidi.dynamicisland.util.TimeFormat
import org.junit.Assert.assertEquals
import org.junit.Test

class TimeFormatTest {

    @Test
    fun aCallShownInMinutesAndSeconds() {
        assertEquals("0:07", TimeFormat.duration(7_000))
        assertEquals("12:05", TimeFormat.duration(12 * 60_000 + 5_000))
        assertEquals("1:02:03", TimeFormat.duration(3600_000 + 2 * 60_000 + 3_000))
    }

    @Test
    fun aDurationIsNeverNegative() {
        assertEquals("0:00", TimeFormat.duration(-5_000))
        assertEquals("0:00", TimeFormat.duration(0))
    }

    @Test
    fun aDurationCountsTheSecondsThatHavePassed() {
        assertEquals("0:00", TimeFormat.duration(999))
        assertEquals("0:01", TimeFormat.duration(1_000))
        assertEquals("0:01", TimeFormat.duration(1_999))
    }

    @Test
    fun aCountdownShowsTheSecondItIsStillInside() {
        assertEquals("0:00", TimeFormat.countdown(0))
        assertEquals("0:01", TimeFormat.countdown(1))
        assertEquals("0:01", TimeFormat.countdown(999))
        assertEquals("0:01", TimeFormat.countdown(1_000))
        assertEquals("0:02", TimeFormat.countdown(1_500))
        assertEquals("5:00", TimeFormat.countdown(300_000))
    }

    @Test
    fun progressRunsFromZeroToOne() {
        assertEquals(0f, TimeFormat.progress(now = 0, startedAt = 0, endsAt = 10_000), 0.001f)
        assertEquals(0.5f, TimeFormat.progress(now = 5_000, startedAt = 0, endsAt = 10_000), 0.001f)
        assertEquals(1f, TimeFormat.progress(now = 10_000, startedAt = 0, endsAt = 10_000), 0.001f)
        // Past the end it stays full rather than running on.
        assertEquals(1f, TimeFormat.progress(now = 99_000, startedAt = 0, endsAt = 10_000), 0.001f)
    }

    @Test
    fun aZeroLengthTimerIsAlreadyFinished() {
        assertEquals(1f, TimeFormat.progress(now = 5, startedAt = 5, endsAt = 5), 0.001f)
    }
}
