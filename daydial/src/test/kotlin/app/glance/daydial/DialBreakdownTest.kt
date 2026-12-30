package app.glance.daydial

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class DialBreakdownTest {
    @Test
    fun `totals split effort and restore and measure unblocked awake time`() {
        val blocks = listOf(
            DialBlock("a", "Work", 9 * 60, 120),
            DialBlock("b", "Walk", 12 * 60, 60, kind = DialBlockKind.RESTORE),
            DialBlock("c", "Overlap", 9 * 60 + 60, 60), // inside a; must not double count unblocked
            DialBlock("d", "All day", 0, 0, isAllDay = true),
        )
        val b = computeBreakdown(blocks, DayWindow(7 * 60, 23 * 60), listOf(FocusSpan(9 * 60, 9 * 60 + 50)), listOf(DialRoutine("r", "R", 0, 10, completed = true), DialRoutine("s", "S", 0, 10)))
        assertEquals(180, b.effortMin)
        assertEquals(60, b.restoreMin)
        assertEquals(8 * 60, b.sleepMin)
        assertEquals(16 * 60 - 180, b.unblockedMin)
        assertEquals(50, b.focusMin)
        assertEquals(1, b.routinesDone)
        assertEquals(2, b.routinesTotal)
        assertNull(b.framesFraction)
        assertEquals(0, b.blocksDone)
        assertEquals(4, b.blocksPlanned)
    }

    @Test
    fun `frames fraction counts block minutes inside top-level frames only`() {
        val blocks = listOf(DialBlock("a", "Work", 9 * 60, 60), DialBlock("b", "Late", 20 * 60, 60))
        val frames = listOf(DialFrame("f", "Morning", 8 * 60, 12 * 60), DialFrame("g", "Deep", 9 * 60, 10 * 60))
        val b = computeBreakdown(blocks, null, frames = frames)
        assertEquals(0.25f, b.framesFraction)
        assertNull(b.sleepMin)
    }

    @Test
    fun `a skipped event is in no total and its time is unblocked`() {
        val report = DialBlock("r", "Report", 9 * 60, 60)
        val lesson = DialBlock("l", "Lesson", 10 * 60, 120, completable = false, skipped = true)
        val window = DayWindow(7 * 60, 23 * 60)
        val frames = listOf(DialFrame("f", "Morning", 8 * 60, 12 * 60))
        assertEquals(computeBreakdown(listOf(report), window, frames = frames), computeBreakdown(listOf(report, lesson), window, frames = frames))
        assertEquals(180, computeBreakdown(listOf(report, lesson.copy(skipped = false)), window).effortMin)
    }

    @Test
    fun `a busy frame is neither unblocked nor time to be filled`() {
        val window = DayWindow(7 * 60, 23 * 60)
        val blocks = listOf(DialBlock("a", "Lunch", 12 * 60, 60), DialBlock("b", "Read", 18 * 60, 60))
        val job = DialFrame("job", "Office", 9 * 60, 17 * 60, busy = true)
        val evening = DialFrame("e", "Evening", 18 * 60, 20 * 60)
        val b = computeBreakdown(blocks, window, frames = listOf(job, evening))
        // 16 awake hours less the job's 8 (lunch is inside it, and counts once) and the hour of reading.
        assertEquals(7 * 60, b.unblockedMin)
        assertEquals(0.5f, b.framesFraction)
        assertEquals(120, b.effortMin)
        assertNull(computeBreakdown(blocks, window, frames = listOf(job)).framesFraction)
        // A frame inside the job is one to fill, and is not taken for a nested one.
        assertEquals(0.5f, computeBreakdown(blocks, window, frames = listOf(job, DialFrame("l", "Lunch", 12 * 60, 14 * 60))).framesFraction)
        // The frames layer off: nothing drawn, and the job's hours are still taken.
        val off = computeBreakdown(blocks, window, frames = emptyList(), busyFrames = listOf(job))
        assertEquals(7 * 60, off.unblockedMin)
        assertNull(off.framesFraction)
    }

    @Test
    fun `complication tiers follow the measured dial size`() {
        assertNull(complicationTier(519f))
        assertEquals("sm", complicationTier(520f)?.key)
        assertEquals("md", complicationTier(700f)?.key)
        assertEquals("lg", complicationTier(1200f)?.key)
    }
}
