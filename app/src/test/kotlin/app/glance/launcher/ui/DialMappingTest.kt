package app.glance.launcher.ui

import app.glance.launcher.data.Task
import app.glance.launcher.data.TaskSource
import java.time.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals

class DialMappingTest {
    @Test
    fun `a skipped event reaches the dial as skipped`() {
        val event = Task("e", "Lesson", LocalDate.of(2026, 7, 2), 600, 60, source = TaskSource.CALENDAR)
        assertEquals(listOf(false, true), listOf(event, event.copy(skipped = true)).map { it.toDialBlock()?.skipped })
    }

    @Test
    fun `a missed task is drawn as one, with nothing to tick, move or count`() {
        val block = Task("m", "Letter", LocalDate.of(2026, 7, 2), 600, 60, missed = true).toDialBlock()!!
        assertEquals(listOf(true, true, false, false), listOf(block.skipped, block.missed, block.completable, block.movable))
        val done = app.glance.daydial.computeBreakdown(listOf(block), null)
        assertEquals(listOf(0, 0), listOf(done.effortMin, done.blocksPlanned))
        assertEquals(true, Task("a", "Bins", LocalDate.of(2026, 7, 2), null, 0, isAllDay = true, missed = true).toDialBlock()?.isAllDay)
    }
}
