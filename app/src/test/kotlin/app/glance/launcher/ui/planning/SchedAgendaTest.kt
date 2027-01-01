package app.glance.launcher.ui.planning

import app.glance.launcher.data.Goal
import app.glance.launcher.data.GoalStatus
import app.glance.launcher.data.GroupedTasks
import app.glance.launcher.data.Project
import app.glance.launcher.data.Routine
import app.glance.launcher.data.SeriesChip
import app.glance.launcher.data.SeriesGroup
import app.glance.launcher.data.SeriesMode
import app.glance.launcher.data.Task
import app.glance.launcher.data.TaskColors
import app.glance.launcher.data.TaskSource
import java.time.LocalDate
import java.time.LocalDateTime
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** The SCHED rules, checked against the behaviour described in dayGLANCE's sched sources. */
class SchedAgendaTest {
    private val today = LocalDate.of(2026, 10, 17)
    private val now = LocalDateTime.of(2026, 10, 17, 10, 20)
    private var n = 0
    private fun task(
        title: String, date: LocalDate? = today, start: Int? = 9 * 60, dur: Int = 30, allDay: Boolean = false,
        done: Boolean = false, color: String = TaskColors.BLUE, project: String? = null, deadline: LocalDate? = null,
        source: TaskSource = TaskSource.DAYGLANCE,
    ) = Task("t${n++}", title, date, start, dur, isAllDay = allDay, completed = done, colorHex = color, projectId = project, deadline = deadline, source = source)

    @Test
    fun `window runs from the selected day, inclusive`() {
        val w = SchedAgenda.window(today, 14)
        assertEquals(14, w.size)
        assertEquals(today, w.first())
        assertEquals(today.plusDays(13), w.last())
        assertEquals(1, SchedAgenda.window(today, 0).size)
    }

    @Test
    fun `a day lists all-day rows first, then by start time, and never inbox rows`() {
        val tasks = listOf(
            task("Lunch", start = 12 * 60), task("Pay bill", start = null, allDay = true), task("Standup", start = 9 * 60),
            task("Inbox thing", date = null, start = null),
        )
        assertEquals(listOf("Pay bill", "Standup", "Lunch"), SchedAgenda.tasksOn(tasks, today).map { it.title })
    }

    @Test
    fun `deadline rows are the open inbox tasks due that day, by priority, and never a past one`() {
        val yesterday = today.minusDays(1)
        val tasks = listOf(
            task("Due today", date = null, start = null, deadline = today),
            task("Due today, urgent", date = null, start = null, deadline = today).copy(priority = 3),
            task("Due today, done", date = null, start = null, deadline = today, done = true),
            task("Was due", date = null, start = null, deadline = yesterday),
            task("Was due, done", date = null, start = null, deadline = yesterday, done = true),
            task("Scheduled with deadline", date = today, deadline = today),
        )
        assertEquals(listOf("Due today, urgent", "Due today"), SchedAgenda.deadlinesOn(tasks, today, today).map { it.title })
        assertTrue(SchedAgenda.deadlinesOn(tasks, yesterday, today).isEmpty())
    }

    @Test
    fun `deadlines by date hold every day's deadlinesOn, for the month grid's flags`() {
        val yesterday = today.minusDays(1)
        val tasks = listOf(
            task("Due today", date = null, start = null, deadline = today),
            task("Due in a week", date = null, start = null, deadline = today.plusDays(7)),
            task("Was due, open", date = null, start = null, deadline = yesterday),
            task("Was due, done", date = null, start = null, deadline = yesterday, done = true),
            task("Scheduled with deadline", date = today, deadline = today),
            task("No deadline", date = null, start = null),
        )
        val byDate = SchedAgenda.deadlinesByDate(tasks, today)
        for (d in listOf(yesterday, today, today.plusDays(7), today.plusDays(1))) {
            assertEquals(SchedAgenda.deadlinesOn(tasks, d, today), byDate[d].orEmpty(), "$d")
        }
        assertEquals(setOf(today, today.plusDays(7)), byDate.keys)
    }

    @Test
    fun `overdue holds late scheduled tasks before the window and late inbox deadlines, events excluded`() {
        val tasks = listOf(
            task("Old task", date = today.minusDays(3)),
            task("Older task", date = today.minusDays(5), start = 15 * 60),
            task("Old event", date = today.minusDays(3), source = TaskSource.CALENDAR),
            task("Old done", date = today.minusDays(3), done = true),
            task("Late inbox", date = null, start = null, deadline = today.minusDays(1)),
            task("In window", date = today.minusDays(1)),
        )
        val rows = SchedAgenda.overdue(tasks, today, windowStart = today.minusDays(1))
        assertEquals(listOf("Older task", "Old task", "Late inbox"), rows.map { it.task.title })
        assertEquals(listOf(false, false, true), rows.map { it.deadlineKind })
    }

    @Test
    fun `empty days hide unless asked, today stays while routines are pending`() {
        val days = SchedAgenda.days(listOf(task("Tomorrow", date = today.plusDays(1))), SchedAgenda.window(today, 3), today)
        assertEquals(listOf(today.plusDays(1)), SchedAgenda.visible(days, showEmptyDays = false, today, todayHasRoutines = false).map { it.date })
        assertEquals(listOf(today, today.plusDays(1)), SchedAgenda.visible(days, showEmptyDays = false, today, todayHasRoutines = true).map { it.date })
        assertEquals(3, SchedAgenda.visible(days, showEmptyDays = true, today, todayHasRoutines = false).size)
    }

    private fun chip(project: String, date: LocalDate, vararg tasks: Task, mode: SeriesMode = SeriesMode.SUMMARY) =
        SeriesChip(SeriesGroup("$project:$date", project, date, project, TaskColors.GREEN, mode, 0, tasks.size, tasks.map { it.id }), tasks.toList())

    @Test
    fun `a repeating project's chip is in its day, counts what the filters let through, and goes when nothing passes or all is done and hidden`() {
        val herbs = chip("herbs", today, task("Water #garden", start = null, allDay = true, done = true), task("Prune", start = null, allDay = true))
        val tidy = chip("tidy", today, task("Bed", start = null, allDay = true, done = true))
        fun series(filters: SchedFilters = SchedFilters.NONE, hideCompleted: Boolean = false) =
            SchedAgenda.days(emptyList(), SchedAgenda.window(today, 2), today, filters, hideCompleted, chips = listOf(herbs, tidy))
        assertEquals(listOf(listOf("1/2", "1/1"), emptyList()), series().map { d -> d.series.map { it.count } })
        assertEquals(listOf("herbs"), series(hideCompleted = true)[0].series.map { it.group.projectId })
        assertEquals(listOf("1/1"), series(SchedFilters(tags = setOf("garden")))[0].series.map { it.count })
        assertTrue(series(SchedFilters(tags = setOf("garden")), hideCompleted = true)[0].series.isEmpty())
        assertTrue(series(SchedFilters(tags = setOf("other")))[0].series.isEmpty())
        // A day with only a chip is not an empty day.
        assertEquals(listOf(today), SchedAgenda.visible(series(), showEmptyDays = false, today, todayHasRoutines = false).map { it.date })
    }

    @Test
    fun `a repeating project shows on today, done or not, else on its next day only`() {
        fun chips(project: String, vararg offsets: Long, done: Boolean = false) =
            offsets.map { chip(project, today.plusDays(it), task("x", today.plusDays(it), null, allDay = true, done = done && it == 0L)) }
        val grouped = GroupedTasks(emptyList(), chips("daily", -1, 0, 1, 2, done = true) + chips("weekly", -4, 3, 10) + chips("over", -2))
        val shown = SchedAgenda.currentRepeats(grouped, today).chips.map { it.group.projectId to it.group.date }
        assertEquals(listOf("daily" to today, "weekly" to today.plusDays(3)), shown)
    }

    @Test
    fun `a project's repeating rows follow the same rule, and only the all-day ones`() {
        fun row(series: String?, offset: Long, project: String? = "p", start: Int? = null, done: Boolean = false) =
            task("$series $offset", today.plusDays(offset), start, allDay = start == null, project = project, done = done).copy(recurringId = series)
        val kept = listOf(
            row("each", 0), row("other", 2),
            row("each", -1), // missed: still open, so not lost from its day
            row("timed", 0, start = 540), row("timed", 1, start = 540),
            row("each", 3, start = 1200), // given a time of its own that day
            row("loose", 0, project = null), row("loose", 1, project = null),
            row(null, 5),
        )
        val dropped = listOf(row("each", 1), row("other", 9), row("each", -2, done = true))
        assertEquals(kept, SchedAgenda.currentRepeats(GroupedTasks(kept + dropped, emptyList()), today).rows)
        // Today's occurrence is inside a chip: a later one drawn as a row is still not the next.
        val grouped = GroupedTasks(listOf(row("herbs", 1)), listOf(chip("p", today, row("herbs", 0))))
        assertTrue(SchedAgenda.currentRepeats(grouped, today).rows.isEmpty())
    }

    @Test
    fun `a ticked routine leaves the agenda unless asked for, one ticked yesterday does not`() {
        val done = Routine("a", "Pages", 400, 420, setOf(today))
        val open = Routine("b", "Stretch", 700, 715, setOf(today.minusDays(1)))
        assertEquals(listOf(open), SchedAgenda.routines(listOf(done, open), today, showDone = false))
        assertEquals(listOf(done, open), SchedAgenda.routines(listOf(done, open), today, showDone = true))
    }

    @Test
    fun `a skipped event is never now, and still fades once over`() {
        val event = task("Standup", start = 10 * 60, dur = 60, source = TaskSource.CALENDAR)
        assertTrue(SchedAgenda.cardState(event, now, true).inProgress)
        assertFalse(SchedAgenda.cardState(event.copy(skipped = true), now, true).inProgress)
        assertTrue(SchedAgenda.cardState(event.copy(skipped = true, startMin = 8 * 60), now, true).finishedEvent)
    }

    @Test
    fun `a missed task stands at its planned time, and only the filters hide it`() {
        val letter = task("Letter #post", start = 8 * 60).copy(missed = true)
        val bins = task("Bins", start = null, allDay = true).copy(missed = true)
        val late = task("Film", date = today.minusDays(1), start = 23 * 60, dur = 120).copy(missed = true)
        val tasks = listOf(task("Standup", start = 7 * 60), task("Lunch", start = 12 * 60))
        fun day(filters: SchedFilters = SchedFilters.NONE) = SchedAgenda.days(
            tasks, listOf(today), today, filters, hideCompleted = true, hidePastEvents = true, now = now, missed = listOf(letter, bins, late),
        ).single()
        assertEquals(listOf("Bins", "Standup", "Letter #post", "Lunch"), day().tasks.map { it.title })
        assertEquals(listOf("Film" to 60), day().continuations.map { it.task.title to it.minutes })
        assertEquals(listOf("Letter #post"), day(SchedFilters.NONE.toggleTag("post")).tasks.map { it.title })
    }

    @Test
    fun `a missed task is never now, past due or completable, and survives the once-a-project rule`() {
        val over = task("Letter", start = 8 * 60).copy(missed = true)
        val running = task("Letter", start = 10 * 60, dur = 60).copy(missed = true)
        for (t in listOf(over, running)) {
            val state = SchedAgenda.cardState(t, now, true)
            assertEquals(listOf(false, false, false, false), listOf(state.inProgress, state.pastDue, state.finishedEvent, t.completable))
        }
        assertTrue(SchedAgenda.cardState(over.copy(missed = false), now, true).pastDue)
        assertEquals(listOf(over), SchedAgenda.currentRepeats(GroupedTasks(emptyList(), emptyList(), listOf(over)), today).missed)
    }

    @Test
    fun `missed occurrences of a grouped project are not overdue, one drawn task by task still is`() {
        val missed = task("Water", date = today.minusDays(3), start = null, allDay = true)
        val each = task("Stretch", date = today.minusDays(3), start = null, allDay = true)
        val group = chip("herbs", today.minusDays(3), missed, mode = SeriesMode.HIDDEN).group
        assertEquals(listOf("Stretch"), SchedAgenda.overdue(GroupedTasks.of(listOf(missed, each), listOf(group)).rows, today, today).map { it.task.title })
        assertEquals(2, SchedAgenda.overdue(GroupedTasks.of(listOf(missed, each), emptyList()).rows, today, today).size)
    }

    @Test
    fun `past-due is a red label only for an incomplete task whose window has ended`() {
        val late = SchedAgenda.cardState(task("Late", start = 9 * 60), now, use24 = false)
        assertTrue(late.pastDue); assertFalse(late.inProgress); assertFalse(late.finishedEvent)
        assertEquals("9:00 AM · 30m", late.timeLabel)

        val running = SchedAgenda.cardState(task("Running", start = 10 * 60, dur = 60), now, use24 = true)
        assertTrue(running.inProgress); assertFalse(running.pastDue)
        assertEquals("10:00 · 60m", running.timeLabel)

        // A task's red label starts when its START passes, not its end: 10:00 for 15 minutes at 10:20.
        val justOver = SchedAgenda.cardState(task("Just over", start = 10 * 60, dur = 15), now, use24 = true)
        assertTrue(justOver.pastDue)

        val done = SchedAgenda.cardState(task("Done", start = 9 * 60, done = true), now, use24 = true)
        assertFalse(done.pastDue)

        val allDay = SchedAgenda.cardState(task("All day", date = today.minusDays(1), start = null, allDay = true), now, use24 = true)
        assertFalse(allDay.pastDue)
        assertEquals("All day", allDay.timeLabel)
    }

    @Test
    fun `the running task says what it has left and the next one when it starts, and no other`() {
        val running = task("Running", start = 10 * 60, dur = 62)
        val noLength = task("No length", start = 10 * 60 + 10, dur = 0)
        val done = task("Done", start = 10 * 60 + 30, done = true)
        val skipped = task("Skipped", start = 10 * 60 + 40, source = TaskSource.CALENDAR).copy(skipped = true)
        val missed = task("Missed", start = 10 * 60 + 45).copy(missed = true)
        val next = task("Next", start = 11 * 60 + 32)
        val together = task("Together", start = 11 * 60 + 32, source = TaskSource.CALENDAR)
        val later = task("Later", start = 15 * 60)
        val tomorrow = task("Tomorrow", date = today.plusDays(1), start = 11 * 60 + 32)
        val over = task("Over", start = 9 * 60)
        val allDay = task("All day", start = null, allDay = true)
        val rows = listOf(running, noLength, done, skipped, missed, next, together, later, over, allDay)
        val start = SchedAgenda.nextStart(rows, now)
        assertEquals(11 * 60 + 32, start)
        assertEquals(
            listOf("42m left", "20m left", null, null, null, "in 1h 12m", "in 1h 12m", null, null, null, null),
            (rows + tomorrow).map { SchedAgenda.countdown(it, now, start) },
        )
        // With the next one filtered away, the one after it is next.
        assertEquals(15 * 60, SchedAgenda.nextStart(rows - next - together, now))
        assertEquals(null, SchedAgenda.nextStart(listOf(over, running), now))
    }

    @Test
    fun `a task from the night before counts down to its real end`() {
        val night = task("Night", date = today.minusDays(1), start = 23 * 60, dur = 120)
        val halfPastMidnight = LocalDateTime.of(2026, 10, 17, 0, 30, 40)
        assertEquals("30m left", SchedAgenda.countdown(night, halfPastMidnight, null))
        assertEquals(null, SchedAgenda.countdown(night, today.atTime(1, 0), null))
    }

    @Test
    fun `an event fades once it has ended, and only then`() {
        val ended = SchedAgenda.cardState(task("Ended", start = 9 * 60, dur = 60, source = TaskSource.CALENDAR), now, true)
        assertTrue(ended.finishedEvent); assertFalse(ended.pastDue)
        val running = SchedAgenda.cardState(task("Running", start = 10 * 60, dur = 60, source = TaskSource.CALENDAR), now, true)
        assertFalse(running.finishedEvent); assertTrue(running.inProgress)
        assertTrue(SchedAgenda.isPastEvent(task("Ended", start = 9 * 60, dur = 60, source = TaskSource.CALENDAR), now))
        assertFalse(SchedAgenda.isPastEvent(task("Late task", start = 9 * 60), now))
        assertFalse(SchedAgenda.isPastEvent(task("All-day event", start = null, allDay = true, source = TaskSource.CALENDAR), now))
    }

    @Test
    fun `filters match any within a dimension and combine across`() {
        val a = task("Run #training", color = TaskColors.GREEN, project = "p1")
        val b = task("Read #books", color = TaskColors.INDIGO)
        val c = task("Plan #training #work", color = TaskColors.BLUE)
        val byColor = SchedFilters(colors = setOf(TaskColors.GREEN, TaskColors.INDIGO))
        assertEquals(listOf(a, b), listOf(a, b, c).filter(byColor::matches))
        val byTag = SchedFilters(tags = setOf("training"))
        assertEquals(listOf(a, c), listOf(a, b, c).filter(byTag::matches))
        val combined = SchedFilters(colors = setOf(TaskColors.GREEN, TaskColors.INDIGO), tags = setOf("training"))
        assertEquals(listOf(a), listOf(a, b, c).filter(combined::matches))
        val noProject = SchedFilters(projectIds = setOf(SchedFilters.NO_PROJECT))
        assertEquals(listOf(b, c), listOf(a, b, c).filter(noProject::matches))
        assertEquals(3, combined.count)
        assertFalse(SchedFilters.NONE.active)
        assertEquals(SchedFilters.NONE, SchedFilters.NONE.toggleTag("x").toggleTag("x"))
    }

    @Test
    fun `hide completed and hide past events are view preferences over a day`() {
        val tasks = listOf(
            task("Done", done = true), task("Ended event", start = 8 * 60, dur = 30, source = TaskSource.CALENDAR), task("Open"),
        )
        val plain = SchedAgenda.days(tasks, listOf(today), today)
        assertEquals(3, plain.single().tasks.size)
        val trimmed = SchedAgenda.days(tasks, listOf(today), today, hideCompleted = true, hidePastEvents = true, now = now)
        assertEquals(listOf("Open"), trimmed.single().tasks.map { it.title })
    }

    @Test
    fun `next slot is the quarter hour after now`() {
        assertEquals(615, SchedAgenda.nextSlot(600))
        assertEquals(615, SchedAgenda.nextSlot(614))
        assertEquals(630, SchedAgenda.nextSlot(615))
        assertEquals(600, SchedAgenda.nextSlot(599))
    }

    @Test
    fun `projects group by goal, orphans under Standalone, inactive ones dropped`() {
        val goals = listOf(Goal("g1", "Fitness"), Goal("g2", "Archived", status = GoalStatus.ARCHIVED), Goal("g3", "Empty"))
        val projects = listOf(
            Project("p1", "Base", goalId = "g1"), Project("p2", "Orphan", goalId = "g2"), Project("p3", "Loose"),
            Project("p4", "Old", goalId = "g1", status = GoalStatus.COMPLETED),
        )
        val groups = SchedAgenda.projectGroups(projects, goals)
        assertEquals(listOf("Fitness", "Standalone"), groups.map { it.label })
        assertEquals(listOf("Base"), groups[0].projects.map { it.title })
        assertEquals(listOf("Orphan", "Loose"), groups[1].projects.map { it.title })
        assertTrue(groups[1].standalone)
    }

    @Test
    fun `the Planning Projects section lists only active projects linked to no goal`() {
        val projects = listOf(
            Project("p1", "Base", goalId = "g1"),
            Project("p2", "Loose"),
            Project("p3", "Blank goal", goalId = ""),
            Project("p4", "Shelved", status = GoalStatus.ARCHIVED),
        )
        assertEquals(listOf("Loose", "Blank goal"), SchedAgenda.standaloneProjects(projects).map { it.title })
    }

    @Test
    fun `a project on hold is still offered, after the active ones in its group (D78)`() {
        val goals = listOf(Goal("g1", "Fitness"))
        val projects = listOf(
            Project("p1", "Paused", goalId = "g1", status = GoalStatus.ON_HOLD),
            Project("p2", "Base", goalId = "g1"),
            Project("p3", "Loose, paused", status = GoalStatus.ON_HOLD),
            Project("p4", "Loose"),
        )
        val groups = SchedAgenda.projectGroups(projects, goals)
        assertEquals(listOf("Base", "Paused"), groups[0].projects.map { it.title })
        assertEquals(listOf("Loose", "Loose, paused"), groups[1].projects.map { it.title })
    }

    @Test
    fun `the Planning Projects section lists projects on hold after the active ones (D78)`() {
        val projects = listOf(
            Project("p1", "Paused", status = GoalStatus.ON_HOLD),
            Project("p2", "Loose"),
            Project("p3", "Done", status = GoalStatus.COMPLETED),
        )
        assertEquals(listOf("Loose", "Paused"), SchedAgenda.standaloneProjects(projects).map { it.title })
    }

    @Test
    fun `goals run soonest target date first, then undated goals most complete first`() {
        val goals = listOf(
            Goal("g1", "Undated, half done"),
            Goal("g2", "December", targetDate = LocalDate.of(2026, 12, 1)),
            Goal("g3", "Undated, untouched"),
            Goal("g4", "Overdue", targetDate = LocalDate.of(2026, 10, 1)),
            Goal("g5", "Undated, all done"),
            Goal("g6", "Done", targetDate = LocalDate.of(2026, 9, 1), status = GoalStatus.COMPLETED),
            Goal("g7", "November", targetDate = LocalDate.of(2026, 11, 1)),
        )
        val projects = listOf(Project("p1", "Half", goalId = "g1"), Project("p5", "All", goalId = "g5"))
        val tasks = listOf(
            task("a", project = "p1", done = true), task("b", project = "p1"),
            task("c", project = "p5", done = true),
        )
        assertEquals(
            listOf("Overdue", "November", "December", "Undated, all done", "Undated, half done", "Undated, untouched"),
            SchedAgenda.goalsInOrder(goals, projects, tasks).map { it.title },
        )
    }

    @Test
    fun `goals that tie keep the order dayGLANCE sent`() {
        val date = LocalDate.of(2026, 11, 1)
        val goals = listOf(Goal("g1", "B", targetDate = date), Goal("g2", "A", targetDate = date), Goal("g3", "D"), Goal("g4", "C"))
        assertEquals(listOf("B", "A", "D", "C"), SchedAgenda.goalsInOrder(goals, emptyList(), emptyList()).map { it.title })
    }

    @Test
    fun `a remembered project that no longer exists is ignored, No project is kept`() {
        val saved = SchedFilters(colors = setOf(TaskColors.GREEN), projectIds = setOf("p1", "gone", SchedFilters.NO_PROJECT))
        assertEquals(setOf("p1", SchedFilters.NO_PROJECT), saved.live(setOf("p1", "p2")).projectIds)
        assertEquals(setOf(TaskColors.GREEN), saved.live(setOf("p1")).colors)
        // Only a deleted project selected: no project filter at all, not an empty agenda.
        assertFalse(SchedFilters(projectIds = setOf("gone")).live(setOf("p1")).active)
        // Nothing stale: the same filters back.
        val intact = SchedFilters(projectIds = setOf("p1"))
        assertTrue(intact.live(setOf("p1")) === intact)
    }

    // ── Tasks that run past midnight (dayGLANCE #2278): judged by their real end ────────────

    private val yesterday = today.minusDays(1)
    private val halfPastMidnight = LocalDateTime.of(today, java.time.LocalTime.of(0, 30))
    private val oneAm = LocalDateTime.of(today, java.time.LocalTime.of(1, 0))

    @Test
    fun `last night's task is not overdue while it still runs, and is once it ends`() {
        val night = task("Night shift", date = yesterday, start = 23 * 60, dur = 120)
        val ended = task("Ended last night", date = yesterday, start = 21 * 60, dur = 60)
        val tasks = listOf(night, ended)
        assertEquals(listOf("Ended last night"), SchedAgenda.overdue(tasks, today, today, now = halfPastMidnight).map { it.task.title })
        // At 01:00 the night shift has ended (its end is not after now): overdue.
        assertEquals(listOf("Ended last night", "Night shift"), SchedAgenda.overdue(tasks, today, today, now = oneAm).map { it.task.title })
        // Without a clock the rule is the old one: every task dated before today.
        assertEquals(2, SchedAgenda.overdue(tasks, today, today).size)
    }

    @Test
    fun `a task running past midnight is in progress, not past due, until its end`() {
        val night = task("Night shift", date = yesterday, start = 23 * 60, dur = 120)
        val running = SchedAgenda.cardState(night, halfPastMidnight, use24 = true)
        assertTrue(running.inProgress)
        assertFalse(running.pastDue)
        val over = SchedAgenda.cardState(night, LocalDateTime.of(today, java.time.LocalTime.of(1, 5)), use24 = true)
        assertFalse(over.inProgress)
        assertTrue(over.pastDue)
        // A task starting tonight that runs into tomorrow is in progress tonight too.
        val late = task("Late", start = 23 * 60, dur = 120)
        assertTrue(SchedAgenda.cardState(late, LocalDateTime.of(today, java.time.LocalTime.of(23, 30)), use24 = true).inProgress)
    }

    @Test
    fun `a day shows the night before's piece, under its filters, unless Overdue lists the task`() {
        val night = task("Night shift", date = yesterday, start = 23 * 60, dur = 120, color = TaskColors.GREEN)
        fun day(filters: SchedFilters = SchedFilters.NONE, overdueIds: Set<String> = emptySet()) =
            SchedAgenda.days(listOf(night), listOf(today), today, filters, now = halfPastMidnight, overdueIds = overdueIds)
        val piece = day().single().continuations.single()
        assertEquals(night, piece.task)
        assertEquals(60, piece.minutes)
        assertEquals(yesterday, piece.fromDate)
        assertTrue(day().single().tasks.isEmpty())
        assertEquals(1, SchedAgenda.visible(day(), showEmptyDays = false, today, todayHasRoutines = false).size)
        assertTrue(day(SchedFilters(colors = setOf(TaskColors.RED))).single().continuations.isEmpty())
        assertTrue(day(overdueIds = setOf(night.id)).single().continuations.isEmpty())
    }

    @Test
    fun `an event from 11 pm to 1 am has not passed at midnight`() {
        val event = task("Late film", date = yesterday, start = 23 * 60, dur = 120, source = TaskSource.CALENDAR)
        assertFalse(SchedAgenda.isPastEvent(event, halfPastMidnight))
        assertFalse(SchedAgenda.cardState(event, halfPastMidnight, true).finishedEvent)
        assertTrue(SchedAgenda.isPastEvent(event, oneAm))
        assertTrue(SchedAgenda.cardState(event, LocalDateTime.of(today, java.time.LocalTime.of(1, 1)), true).finishedEvent)
        // All-day events still last until their day ends; a moment with no duration passes at its time.
        assertTrue(SchedAgenda.isPastEvent(task("Yesterday all day", date = yesterday, start = null, allDay = true, source = TaskSource.CALENDAR), halfPastMidnight))
        assertFalse(SchedAgenda.isPastEvent(task("Today all day", start = null, allDay = true, source = TaskSource.CALENDAR), oneAm))
        assertTrue(SchedAgenda.isPastEvent(task("Moment", date = yesterday, start = 23 * 60, dur = 0, source = TaskSource.CALENDAR), halfPastMidnight))
    }
}
