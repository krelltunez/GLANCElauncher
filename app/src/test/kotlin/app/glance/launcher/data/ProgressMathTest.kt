package app.glance.launcher.data

import app.glance.launcher.data.provider.SnapshotParser
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** Progress against dayGLANCE's own rules: agenda-core's `progress.js` and the Day Dial's `computeDayCompletion`. */
class ProgressMathTest {
    private val today = LocalDate.of(2026, 10, 19)
    private var n = 0

    private fun task(
        project: String? = null, dur: Int = 60, done: Boolean = false, date: LocalDate? = today, start: Int? = 9 * 60,
        allDay: Boolean = false, series: String? = null, source: TaskSource = TaskSource.DAYGLANCE,
    ) = Task("t${n++}", "x", date, if (allDay) null else start, dur, isAllDay = allDay, completed = done,
        projectId = project, source = source, recurringId = series)

    private fun group(project: String, date: LocalDate = today) =
        SeriesGroup("$project:$date", project, date, project, "#22c55e", SeriesMode.SUMMARY, 0, 1, listOf("x"))

    @Test
    fun `the Done ring weighs the day by minutes, not by tasks`() {
        val d = ProgressMath.dayDone(listOf(task(dur = 120, done = true), task(dur = 15, start = 14 * 60)), today)
        assertEquals(120 to 135, d.completedMinutes to d.totalMinutes)
        assertEquals(89, d.percent) // 88.9, rounded as the app rounds
    }

    @Test
    fun `the Done ring leaves out all-day items, calendar events, other days and the Inbox`() {
        val rest = listOf(
            task(allDay = true), task(allDay = true, done = true, dur = 30), task(source = TaskSource.CALENDAR),
            task(date = today.plusDays(1)), task(date = null, start = null), task(dur = 0),
        )
        assertEquals(1f, ProgressMath.dayDone(rest + task(done = true), today).fraction)
        // Nothing to weigh is an empty ring, never a finished one.
        assertNull(ProgressMath.dayDone(rest, today).fraction)
        assertNull(ProgressMath.dayDone(emptyList(), today).percent)
    }

    @Test
    fun `a timed occurrence of a repeating task counts in the Done ring`() {
        assertEquals(50, ProgressMath.dayDone(listOf(task(done = true, series = "s"), task()), today).percent)
    }

    @Test
    fun `a project's lasting progress leaves occurrences out and counts 30 minutes for no duration`() {
        val tasks = listOf(task("p", 90, done = true), task("p", 0), task("p", done = true, series = "s"), task("p", series = "s"), task("q"))
        assertEquals(Progress(90, 120, 1, 2), ProgressMath.project("p", tasks))
        assertEquals(75, ProgressMath.project("p", tasks).percent)
        assertNull(ProgressMath.project("p", tasks.filter { it.recurringId != null }).fraction)
    }

    @Test
    fun `a goal weighs its projects by minutes, and one with nothing to measure has no say and no segment`() {
        val projects = listOf(
            Project("big", "Big", "g"), Project("small", "Small", "g", status = GoalStatus.ON_HOLD), Project("daily", "Daily", "g"),
            Project("empty", "Empty", "g"), Project("gone", "Gone", "g", status = GoalStatus.ARCHIVED), Project("other", "Other", "h"),
        )
        val tasks = listOf(
            task("big", 90, done = true), task("big", 90), task("small", 20, done = true),
            task("daily", series = "s"), task("gone", 500), task("other", 500),
        )
        assertEquals(listOf("big", "small"), ProgressMath.goalBars("g", projects, tasks).map { it.first.id })
        assertEquals(110.0 / 200, ProgressMath.goal("g", projects, tasks), 1e-9)
        assertEquals(0.0, ProgressMath.goal("g", projects, emptyList()))
    }

    @Test
    fun `a card has a day of its own when something of the project repeats today`() {
        val tasks = listOf(
            task("p", 45, done = true, series = "a"), task("p", 0, allDay = true, series = "b"),
            task("p", series = "a", date = today.plusDays(1)), task("p", 60, done = true),
        )
        val card = ProgressMath.projectCard("p", tasks, emptyList(), today)
        assertEquals(Progress(60, 60, 1, 1), card.lasting)
        assertEquals(Progress(45, 75, 1, 2), card.day)
        // A repeating project (it has groups) counts the one-off dated today as well.
        assertEquals(Progress(105, 135, 2, 3), ProgressMath.projectCard("p", tasks, listOf(group("p", today.plusDays(1))), today).day)
        assertEquals(card, ProgressMath.projectCard("p", tasks, listOf(group("q")), today))
        assertNull(ProgressMath.projectCard("p", tasks, emptyList(), today.plusDays(2)).day)
    }

    @Test
    fun `the count is dropped only where the project's work is all repeating`() {
        val tomorrow = task("p", series = "a", date = today.plusDays(1))
        assertFalse(ProgressMath.projectCard("p", listOf(tomorrow), emptyList(), today).showCount)
        assertTrue(ProgressMath.projectCard("p", listOf(tomorrow, task("p")), emptyList(), today).showCount)
        assertTrue(ProgressMath.projectCard("p", emptyList(), emptyList(), today).showCount)
        // A series with nothing left ahead has ended: the card is an ordinary empty one.
        assertTrue(ProgressMath.projectCard("p", listOf(task("p", series = "a", date = today.minusDays(1))), emptyList(), today).showCount)
    }

    @Test
    fun `percents round as dayGLANCE's do`() {
        assertEquals(listOf(0, 1, 33, 67, 100), listOf(0.004, 0.005, 1 / 3.0, 2 / 3.0, 0.996).map { ProgressMath.percent(it) })
        // 29 of 200 is a hair under 14.5 in doubles, in JavaScript and here.
        assertEquals(14, Progress(29, 200, 1, 2).percent)
    }

    @Test
    fun `an occurrence is known by the recurringId dayGLANCE sends`() {
        fun row(id: String, series: String) = """{"id":"$id","title":"x","date":"2026-10-19","startTime":null,"duration":15,"isAllDay":true,"completed":false,"recurringId":$series}"""
        val tasks = SnapshotParser.dayGlance(mapOf("tasks" to listOf(row("recurring-a-2026-10-19", "\"a\""), row("b", "null"))), today).tasks
        assertEquals(listOf("a", null), tasks.map { it.recurringId })
    }

    @Test
    fun `the demo has a card with only a day and one with both`() {
        val seed = FakeSeed(today, Instant.parse("2026-10-19T15:00:00Z"), ZoneOffset.UTC)
        fun card(id: String) = ProgressMath.projectCard(id, seed.tasks, seed.seriesGroups, today)
        assertTrue(card("proj-knee").run { showCount && lasting.fraction != null && day != null })
        assertTrue(card("proj-tidy").run { !showCount && lasting.fraction == null && day?.fraction == 1f })
        assertNull(card("proj-reading").day)
    }
}
