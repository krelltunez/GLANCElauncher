package app.glance.launcher.data

import app.glance.launcher.data.provider.GlanceApp
import app.glance.launcher.data.provider.SnapshotParser
import app.glance.launcher.data.provider.readCollections
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** Tasks missed on their day: dayGLANCE's `missed` rows, kept apart from the tasks. */
class MissedTasksTest {
    private val today = LocalDate.of(2026, 7, 2)
    private val rows = mapOf(
        "tasks" to listOf("""{"id":"t","title":"Report","date":"2026-07-02","startTime":"13:00","duration":60,"source":"dayglance"}"""),
        "missed" to listOf(
            """{"id":"m1","title":"Letter","date":"2026-07-02","startTime":"08:00","duration":90,"isAllDay":false,"colorHex":"#22c55e","projectId":"p"}""",
            """{"id":"m2","title":"Garden","date":"2026-07-01","startTime":null,"duration":0,"isAllDay":true,"colorHex":"#3b82f6","projectId":null}""",
            """{"id":"m3","title":"No day"}""",
            """not json""",
        ),
    )

    @Test
    fun `rows parse as planned, and one that cannot be placed is left out`() {
        assertEquals(
            listOf(
                Task("m1", "Letter", today, 480, 90, colorHex = "#22c55e", projectId = "p", missed = true),
                Task("m2", "Garden", today.minusDays(1), null, 0, isAllDay = true, missed = true),
            ),
            SnapshotParser.dayGlance(rows, today).missed,
        )
    }

    @Test
    fun `a missed task is drawn in a day cell, and is never one of the tasks`() {
        val s = SnapshotParser.dayGlance(rows, today)
        val g = GroupedTasks.of(s.tasks, s.seriesGroups, s.missed)
        assertEquals(listOf("t"), s.tasks.map { it.id })
        assertEquals(listOf("t"), g.rows.map { it.id })
        assertEquals(listOf("t", "m1"), g.cellItems().getValue(today).map { it.id })
        assertEquals(listOf("m2"), g.cellItems().getValue(today.minusDays(1)).map { it.id })
        // Beside a repeating project's chips too.
        val group = SeriesGroup("p:2026-07-02", "p", today, "P", "#22c55e", SeriesMode.SUMMARY, 0, 1, listOf("a"))
        val all = GroupedTasks.of(s.tasks + Task("a", "A", today, null, isAllDay = true), listOf(group), s.missed)
        assertEquals(listOf("t", "p:2026-07-02", "m1"), all.cellItems().getValue(today).map { it.id })
    }

    @Test
    fun `a dayGLANCE without the collection is read in full all the same`() {
        val app = GlanceApp.DAYGLANCE
        assertTrue("missed" in app.collections)
        val older = readCollections(app) { if (it == "missed") null else listOf("{}") }
        assertEquals(app.collections.toSet() - "missed", older?.keys)
        assertTrue(SnapshotParser.dayGlance(rows - "missed", today).missed.isEmpty())
    }

    @Test
    fun `the demo has missed tasks, and none of them among its tasks`() {
        val seed = FakeSeed(today, Instant.parse("2026-07-02T15:00:00Z"), ZoneOffset.UTC)
        assertTrue(seed.missed.isNotEmpty() && seed.missed.all { it.missed })
        assertFalse(seed.tasks.any { it.missed })
    }
}
