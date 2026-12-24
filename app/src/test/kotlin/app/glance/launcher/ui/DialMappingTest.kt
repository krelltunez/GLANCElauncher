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
}
