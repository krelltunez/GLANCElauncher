package app.glance.launcher.data

import app.glance.launcher.data.provider.GlanceApp
import app.glance.launcher.data.provider.SnapshotParser
import app.glance.launcher.data.provider.readCollections
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertSame
import kotlin.test.assertTrue

/** Repeating projects' days: dayGLANCE's `seriesGroups` rows, and the one split of the task list by them. */
class SeriesGroupsTest {
    private val today = LocalDate.of(2026, 10, 19)

    private fun task(id: String, done: Boolean = false, time: String? = null, date: String = "2026-10-19") =
        """{"id":"$id","title":"$id","date":"$date","startTime":${time?.let { "\"$it\"" }},"duration":15,"isAllDay":${time == null},
            "completed":$done,"colorHex":"#22c55e","projectId":"herbs","source":"dayglance"}"""

    private val rows = mapOf(
        "tasks" to listOf(
            task("recurring-water-2026-10-19", done = true),
            task("recurring-prune-2026-10-19"),
            task("recurring-feed-2026-10-19", time = "18:00"), // moved to a time of its own: in no group
            task("recurring-run-2026-10-19"),
            task("recurring-bed-2026-10-19", done = true),
            task("one-off"),
        ),
        "seriesGroups" to listOf(
            """{"id":"tidy:2026-10-19","projectId":"tidy","date":"2026-10-19","title":"A tidy #home","colorHex":"#a855f7","mode":"summary","done":1,"total":1,"taskIds":["recurring-bed-2026-10-19"]}""",
            """{"id":"herbs:2026-10-19","projectId":"herbs","date":"2026-10-19","title":"Herbs","colorHex":"#22c55e","mode":"summary","done":1,"total":2,"taskIds":["recurring-water-2026-10-19","recurring-prune-2026-10-19"]}""",
            """{"id":"runs:2026-10-19","projectId":"runs","date":"2026-10-19","title":"Runs","colorHex":"#3b82f6","mode":"hidden","done":0,"total":1,"taskIds":["recurring-run-2026-10-19"]}""",
            """not json""",
            """{"id":"x:2026-10-19","projectId":"x","date":"2026-10-19","title":"X","mode":"a later mode","done":0,"total":1,"taskIds":["one-off"]}""",
        ),
    )

    private fun grouped(rows: Map<String, List<String>> = this.rows) =
        SnapshotParser.dayGlance(rows, today).let { GroupedTasks.of(it.tasks, it.seriesGroups) }

    @Test
    fun `rows parse as sent, in order, and one that cannot be read is skipped`() {
        val groups = SnapshotParser.dayGlance(rows, today).seriesGroups
        assertEquals(listOf("tidy:2026-10-19", "herbs:2026-10-19", "runs:2026-10-19"), groups.map { it.id })
        assertEquals(
            SeriesGroup("herbs:2026-10-19", "herbs", today, "Herbs", "#22c55e", SeriesMode.SUMMARY, 1, 2,
                listOf("recurring-water-2026-10-19", "recurring-prune-2026-10-19")),
            groups[1],
        )
        assertEquals(SeriesMode.HIDDEN, groups[2].mode)
        assertEquals("A tidy #home", groups[0].title)
    }

    @Test
    fun `grouped occurrences leave the rows, and a retimed one and a one-off stay`() {
        val g = grouped()
        assertEquals(listOf("recurring-feed-2026-10-19", "one-off"), g.rows.map { it.id })
        assertEquals(listOf("1/1", "1/2", "0/1"), g.chips.map { it.count })
        assertEquals(listOf(true, false, false), g.chips.map { it.isDone })
        assertEquals(listOf("tidy", "herbs"), g.calendarChips.map { it.group.projectId })
    }

    @Test
    fun `a month cell gets one item per calendar chip, done once all its tasks are`() {
        val items = grouped().cellItems().getValue(today)
        assertEquals(listOf("recurring-feed-2026-10-19", "one-off", "tidy:2026-10-19", "herbs:2026-10-19"), items.map { it.id })
        assertEquals(listOf(true, false), items.takeLast(2).map { it.completed })
        assertTrue(items.takeLast(2).all { it.isAllDay })
    }

    @Test
    fun `a tick still on its way counts, and an occurrence moved meanwhile is a row again`() {
        val s = SnapshotParser.dayGlance(rows, today)
        val ticked = s.tasks.map { if (it.id == "recurring-prune-2026-10-19") it.copy(completed = true) else it }
        assertEquals("2/2", GroupedTasks.of(ticked, s.seriesGroups).chips[1].count)
        val moved = s.tasks.map { if (it.id == "recurring-prune-2026-10-19") it.copy(isAllDay = false, startMin = 600) else it }
        val g = GroupedTasks.of(moved, s.seriesGroups)
        assertEquals("1/1", g.chips[1].count)
        assertTrue(g.rows.any { it.id == "recurring-prune-2026-10-19" })
    }

    @Test
    fun `without the collection, or with none in it, the task list is untouched`() {
        for (r in listOf(rows - "seriesGroups", rows + ("seriesGroups" to emptyList()))) {
            val tasks = SnapshotParser.dayGlance(r, today).let { s ->
                assertTrue(s.seriesGroups.isEmpty())
                s.tasks
            }
            val g = GroupedTasks.of(tasks, emptyList())
            assertSame(tasks, g.rows)
            assertTrue(g.chips.isEmpty())
        }
    }

    @Test
    fun `a dayGLANCE without the collection is still read, and one without its tasks is not`() {
        val app = GlanceApp.DAYGLANCE
        assertTrue("seriesGroups" in app.collections)
        val older = readCollections(app) { if (it == "seriesGroups") null else listOf("{}") }
        assertEquals(app.collections.toSet() - "seriesGroups", older?.keys)
        assertEquals(older, readCollections(app) { if (it == "seriesGroups") throw SecurityException() else listOf("{}") })
        assertEquals(app.collections.toSet(), readCollections(app) { emptyList() }?.keys)
        assertNull(readCollections(app) { if (it == "tasks") null else emptyList() })
    }

    @Test
    fun `the demo has a group of each kind, over rows it holds`() {
        val seed = FakeSeed(today, Instant.parse("2026-10-19T15:00:00Z"), ZoneOffset.UTC)
        val ids = seed.tasks.map { it.id }.toSet()
        assertEquals(seed.tasks.size, ids.size)
        assertTrue(seed.seriesGroups.all { g -> ids.containsAll(g.taskIds) })
        val g = GroupedTasks.of(seed.tasks, seed.seriesGroups)
        assertEquals(seed.seriesGroups.map { it.done to it.total }, g.chips.map { it.done to it.total })
        val now = g.chips.filter { it.group.date == today }
        assertEquals(setOf(SeriesMode.SUMMARY, SeriesMode.HIDDEN), now.map { it.group.mode }.toSet())
        assertTrue(now.any { it.isDone } && now.any { !it.isDone })
        assertEquals(listOf("Balance practice"), g.rows.filter { it.id.startsWith("recurring-") }.map { it.title })
    }
}
