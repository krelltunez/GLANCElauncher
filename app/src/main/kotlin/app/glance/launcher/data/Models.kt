package app.glance.launcher.data

import app.glance.daydial.titleWithoutTags
import java.time.Instant
import java.time.LocalDate
import kotlin.math.roundToInt

/** Where a task came from; read-only items cannot be completed from the launcher. */
enum class TaskSource { DAYGLANCE, CALENDAR }

/**
 * A dayGLANCE task as the launcher sees it. Times are minutes past midnight and dates are
 * local, mirroring dayGLANCE's `"HH:MM"` and `"YYYY-MM-DD"` strings. [date] is null for an
 * Inbox (unscheduled) task. [colorHex] is one of dayGLANCE's nine task colours.
 */
data class Task(
    val id: String,
    val title: String,
    val date: LocalDate?,
    val startMin: Int?,
    val durationMin: Int = 30,
    val isAllDay: Boolean = false,
    val completed: Boolean = false,
    val completedAt: Instant? = null,
    val colorHex: String = TaskColors.BLUE,
    val priority: Int = 0,
    val notes: String = "",
    val projectId: String? = null,
    val deadline: LocalDate? = null,
    val source: TaskSource = TaskSource.DAYGLANCE,
    /** dayGLANCE's energy axis: "effort" (default) or "restore". */
    val energy: String? = null,
    /** The repeating task this is one day's occurrence of; null for a one-off. */
    val recurringId: String? = null,
    /** A calendar event the user marked as skipped in dayGLANCE (its #2554): still listed, but not happening. */
    val skipped: Boolean = false,
    /**
     * A task missed on [date] (dayGLANCE #2261): the record of what was planned, not a task. Its [id]
     * is no task's, so nothing is ever written to it. It comes in the repository's own `missed` list.
     */
    val missed: Boolean = false,
) {
    /** On the day but not happening on it: drawn struck through, its time free, never now or next. */
    val isOff: Boolean get() = skipped || missed
    val isRestore: Boolean get() = energy == "restore" || (energy == null && RESTORE_WORDS.any { w -> title.lowercase().split(' ', ':').contains(w) })
    val isScheduled: Boolean get() = date != null && (startMin != null || isAllDay)
    val completable: Boolean get() = source != TaskSource.CALENDAR && !missed
    val tags: List<String>
        get() = Regex("(?<=^|\\s)#([\\p{L}\\p{N}_/-]+)").findAll(title).map { it.groupValues[1].lowercase() }.toList()
    /** [title] as it is shown: no tags and no [[wikilinks]]. */
    val cleanTitle: String get() = titleWithoutTags(title)
}

/** Restore keywords, a short cut of dayGLANCE's energy-axis list, used when a task has no explicit energy. */
val RESTORE_WORDS = setOf("walk", "rest", "nap", "read", "lunch", "dinner", "breakfast", "stretch", "yoga", "meditate", "break", "coffee")

/** dayGLANCE's nine picker colours, same in light and dark. */
object TaskColors {
    const val BLUE = "#3b82f6"
    const val PURPLE = "#a855f7"
    const val GREEN = "#22c55e"
    const val ORANGE = "#f97316"
    const val PINK = "#ec4899"
    const val INDIGO = "#6366f1"
    const val RED = "#ef4444"
    const val TEAL = "#14b8a6"
    const val YELLOW = "#eab308"
    val all = listOf(BLUE, PURPLE, GREEN, ORANGE, PINK, INDIGO, RED, TEAL, YELLOW)
}

/**
 * A goal's or project's status as dayGLANCE sends it. ON_HOLD is a paused project
 * (dayGLANCE's `on-hold`, decision 78): still open, listed after the active ones,
 * counted toward its goal's progress, but with no target-date warning.
 */
enum class GoalStatus {
    ACTIVE, ON_HOLD, COMPLETED, ARCHIVED;

    /** Neither completed nor archived: active, or on hold. */
    val isOpen: Boolean get() = this == ACTIVE || this == ON_HOLD
}

data class Goal(
    val id: String,
    val title: String,
    val description: String = "",
    val colorHex: String = TaskColors.BLUE,
    val targetDate: LocalDate? = null,
    val status: GoalStatus = GoalStatus.ACTIVE,
)

data class Project(
    val id: String,
    val title: String,
    val goalId: String? = null,
    val colorHex: String = TaskColors.BLUE,
    val description: String = "",
    val status: GoalStatus = GoalStatus.ACTIVE,
    /** The project's own target date (dayGLANCE #2160); null when unset or from an older dayGLANCE. */
    val targetDate: LocalDate? = null,
)

/** A routine: a short recurring ritual, drawn in the dial's outer band. */
data class Routine(
    val id: String,
    val name: String,
    val startMin: Int,
    val endMin: Int,
    val completedDates: Set<LocalDate> = emptySet(),
)

/** A frame: a named stretch of the day the user plans inside of. */
data class Frame(
    val id: String,
    val name: String,
    val startMin: Int,
    val endMin: Int,
    val colorHex: String = "#c8c8d2",
    /** Weekdays the frame applies to (java.time DayOfWeek values 1..7). Empty means every day. */
    val days: Set<Int> = emptySet(),
    /**
     * The exact days the frame applies to, when known: dayGLANCE's provider lists frames per day
     * (exceptions and single-date frames included), so the launcher need not guess from weekdays.
     * Null means "use [days]".
     */
    val dates: Set<LocalDate>? = null,
    /**
     * Its free time on each day, as minute spans, as dayGLANCE computes it (the snapshot's
     * `slots`): what the dial's "available" reads. Null when the build sent none.
     */
    val slotsByDate: Map<LocalDate, List<Pair<Int, Int>>>? = null,
    /**
     * Its start and end on each day: one day's hours can be adjusted alone. A day not in it has
     * [startMin] and [endMin], as every day of the demo data does.
     */
    val spansByDate: Map<LocalDate, Pair<Int, Int>> = emptyMap(),
    /** Time spoken for elsewhere (dayGLANCE's busy frame, `busy`); false from a build that sends none. */
    val busy: Boolean = false,
)

/** Settings read from dayGLANCE that shape the dial: the awake window and sun times. */
data class DayShape(
    val dayStartMin: Int,
    val dayStopMin: Int,
    val sunriseMin: Int,
    val sunsetMin: Int,
    val use24HourClock: Boolean,
    /** dayGLANCE's weather location, for the moon and solar elevation; null until the app shares one. */
    val lat: Double? = null,
    val lon: Double? = null,
    /** The dial's alarm-mark prefs as dayGLANCE keeps them; null means the app's defaults. */
    val dialAlarm: AlarmPrefs? = null,
    /** The dial's layer toggles as dayGLANCE's dial Layers panel sets them on this device; all on by default. */
    val dialLayers: DialLayers = DialLayers(),
)

/**
 * Which dial layers draw, following dayGLANCE's dial on this device (docs/decisions.md, decision 57).
 * Focus, the app's sixth layer, has no data here.
 */
data class DialLayers(
    /** Sunrise and sunset marks, the daylight band and the moon. */
    val solar: Boolean = true,
    /** The temperature ring. */
    val weather: Boolean = true,
    /** Imported calendar events; the user's own tasks, Obsidian's included, always draw. */
    val calendars: Boolean = true,
    val routines: Boolean = true,
    val frames: Boolean = true,
) {
    /** The tasks the dial draws: off, the calendars layer drops imported events and nothing else. */
    fun dialTasks(tasks: List<Task>): List<Task> =
        if (calendars) tasks else tasks.filter { it.source != TaskSource.CALENDAR }
}

/** Whether the next alarm rides the dial, and from which minute of day tomorrow's shows. */
data class AlarmPrefs(val on: Boolean = true, val fromMin: Int = 18 * 60)

/** One forecast day as dayGLANCE's snapshot carries it: the hours its dial's weather ring reads. */
data class WeatherDay(
    val date: LocalDate,
    /** "fahrenheit" or "celsius": the unit the temperatures are already in. */
    val unit: String,
    val hours: Map<Int, app.glance.daydial.HourWeather>,
)

// region lastGLANCE

enum class CadenceState { NONE, FINE, DUE_SOON, OVERDUE }

/**
 * A lastGLANCE chore. [elapsedDays] is derived from [lastDoneAt]; the state follows the
 * lastGLANCE rules: ratio = elapsed / cadence, fine below 0.75, due soon at 0.75, overdue at 1.
 * A planned date or a snooze says when it is due in place of the cadence ([dueWindow]).
 */
data class Chore(
    val id: String,
    val name: String,
    val category: String,
    val targetCadenceDays: Int? = null,
    val lastDoneAt: Instant? = null,
    val icon: String? = null,
    /** Pinned and in season, as lastGLANCE's Pinned row shows it; false from a lastGLANCE that predates pinning. */
    val pinned: Boolean = false,
    /**
     * lastGLANCE's seasonal window, month and day to month and day; a start after its end wraps
     * the new year. Null for a chore that is always in season, and from a lastGLANCE that sends
     * none. Out of season the app lists the chore nowhere, and neither does the launcher (D82).
     */
    val seasonalStart: java.time.MonthDay? = null,
    val seasonalEnd: java.time.MonthDay? = null,
    /**
     * lastGLANCE's planned date, the one-time due date of a chore without a cadence: a whole day
     * ([plannedDay]) or a moment ([plannedAt]), never both, and when it was set. lastGLANCE sends
     * null once the chore was done since, and one that predates planning sends none (D100).
     */
    val plannedDay: LocalDate? = null,
    val plannedAt: Instant? = null,
    val plannedSetAt: Instant? = null,
    /** When a snoozed chore with a cadence comes due instead, and when it was snoozed; null when it is not. */
    val snoozedUntil: Instant? = null,
    val snoozedAt: Instant? = null,
) {
    /** Done at [at], which ends a plan or a snooze, as logging it in lastGLANCE does. */
    fun doneAt(at: Instant): Chore =
        copy(lastDoneAt = at, plannedDay = null, plannedAt = null, plannedSetAt = null, snoozedUntil = null, snoozedAt = null)

    /** lastGLANCE's `isInSeasonalWindow`: both ends count, and half a window is no window. */
    fun inSeason(today: LocalDate): Boolean {
        val start = seasonalStart ?: return true
        val end = seasonalEnd ?: return true
        val day = java.time.MonthDay.from(today)
        return if (start <= end) day >= start && day <= end else day >= start || day <= end
    }
}

data class Person(
    val id: String,
    val name: String,
    val nickname: String? = null,
    val circle: String = "",
    val targetCadenceDays: Int? = null,
    val lastInteractionAt: Instant? = null,
    val lastChannel: String? = null,
    /** They reached out last and you have not replied. */
    val unreturned: Boolean = false,
    /** A birthday or anniversary (month and day); lastGLANCE lists it under "Coming up" within 30 days. */
    val specialDate: java.time.MonthDay? = null,
    val specialLabel: String = "Birthday",
    /** lastGLANCE hides a snoozed person from Reach out until this moment; null when not snoozed. */
    val snoozedUntil: Instant? = null,
) {
    fun isSnoozed(now: Instant): Boolean = snoozedUntil?.isAfter(now) == true

    /** Days until the next occurrence of [specialDate] from [today], or null without one. */
    fun daysUntilSpecial(today: LocalDate): Long? {
        val md = specialDate ?: return null
        var next = md.atYear(today.year)
        if (next.isBefore(today)) next = md.atYear(today.year + 1)
        return java.time.temporal.ChronoUnit.DAYS.between(today, next)
    }
}

/**
 * lastGLANCE's due window (`utils/choreDue.ts`): from when a plan or a snooze was set to when the
 * chore is [due]. [day] is the calendar day it is due, and [redAfterDays] how late it is fully red.
 */
data class DueWindow(val from: Instant, val due: Instant, val day: LocalDate, val redAfterDays: Int)

object Cadence {
    const val ATTENTION_RATIO = 0.75

    /** A plan has no cadence to be late by, so it is fully red after a week. */
    private const val PLAN_RED_AFTER_DAYS = 7

    /**
     * The planned date or snooze [chore] goes by, or null when its cadence alone says when it is
     * due. An all-day plan is overdue once its day is over. With no moment it was set (a
     * lastGLANCE that does not send it) the window has no length: fine until the due day.
     */
    fun dueWindow(chore: Chore, zone: java.time.ZoneId = java.time.ZoneId.systemDefault()): DueWindow? {
        val cadence = chore.targetCadenceDays?.takeIf { it > 0 }
        if (cadence != null) {
            val until = chore.snoozedUntil ?: return null
            return DueWindow(chore.snoozedAt ?: until, until, until.atZone(zone).toLocalDate(), cadence)
        }
        val due = chore.plannedDay?.plusDays(1)?.atStartOfDay(zone)?.toInstant() ?: chore.plannedAt ?: return null
        val day = chore.plannedDay ?: due.atZone(zone).toLocalDate()
        return DueWindow(chore.plannedSetAt ?: due, due, day, PLAN_RED_AFTER_DAYS)
    }

    /**
     * lastGLANCE's `windowRatio`: 0 to 1 across the window, 1 when due and 2 when fully red. The
     * due day itself is always due soon, however short the window, and nothing is due early.
     */
    fun windowRatio(w: DueWindow, now: Instant, zone: java.time.ZoneId = java.time.ZoneId.systemDefault()): Double {
        fun millis(a: Instant, b: Instant) = (b.toEpochMilli() - a.toEpochMilli()).toDouble()
        if (now >= w.due) return 1 + millis(w.due, now) / 86_400_000.0 / w.redAfterDays
        val floor = if (now.atZone(zone).toLocalDate() == w.day) ATTENTION_RATIO else 0.0
        val through = if (w.due > w.from) millis(w.from, now) / millis(w.from, w.due) else 0.0
        return maxOf(floor, through).coerceAtMost(0.99)
    }

    /** Where a chore stands, by its plan or snooze when it has one and else its cadence; null when neither says when it is due. */
    fun choreRatio(chore: Chore, now: Instant, zone: java.time.ZoneId = java.time.ZoneId.systemDefault()): Double? =
        dueWindow(chore, zone)?.let { windowRatio(it, now, zone) }
            ?: ratio(elapsedDays(chore.lastDoneAt, now), chore.targetCadenceDays)

    fun elapsedDays(last: Instant?, now: Instant): Double? {
        if (last == null) return null
        val minutes = java.time.Duration.between(last, now).toMinutes().coerceAtLeast(0)
        return Math.round(minutes / 1440.0 * 10.0) / 10.0
    }

    fun ratio(elapsedDays: Double?, cadenceDays: Int?): Double? {
        if (elapsedDays == null || cadenceDays == null || cadenceDays <= 0) return null
        return elapsedDays / cadenceDays
    }

    /** Someone with no contact logged counts as this long ago, so a cadence makes them due at once. */
    const val NEVER_CONTACTED_DAYS = 999.0

    /**
     * How far through their cadence a person is, null when they have none. Unlike a chore never
     * done, a person never contacted is overdue: Reach out and the circles' lists both go by this.
     */
    fun reachRatio(person: Person, now: Instant): Double? =
        ratio(elapsedDays(person.lastInteractionAt, now) ?: NEVER_CONTACTED_DAYS, person.targetCadenceDays)

    /** Whether lastGLANCE would list [person] under Reach out now. */
    fun reachOut(person: Person, now: Instant): Boolean {
        val ratio = reachRatio(person, now) ?: return false
        return !person.isSnoozed(now) && (ratio >= ATTENTION_RATIO || (person.unreturned && ratio >= 0.5))
    }

    /**
     * lastGLANCE's Pinned row (`collectPinned`): the pinned chores, most overdue first by
     * [choreRatio], chores without one (nothing says when they are due) last, ties by name.
     */
    fun pinned(chores: List<Chore>, now: Instant): List<Chore> {
        val ratios = chores.filter { it.pinned }.map { it to choreRatio(it, now) }
        return ratios.sortedWith(
            compareBy<Pair<Chore, Double?>> { it.second == null }
                .thenByDescending { it.second ?: 0.0 }
                .thenBy(String.CASE_INSENSITIVE_ORDER) { it.first.name },
        ).map { it.first }
    }

    fun state(ratio: Double?): CadenceState = when {
        ratio == null -> CadenceState.NONE
        ratio >= 1.0 -> CadenceState.OVERDUE
        ratio >= ATTENTION_RATIO -> CadenceState.DUE_SOON
        else -> CadenceState.FINE
    }

    /**
     * lastGLANCE's continuous colour: green to amber across ratio 0..1, amber to red across 1..2.
     * Returns an ARGB int.
     */
    fun colorArgb(ratio: Double?): Long {
        if (ratio == null) return 0xFF64748B
        val green = Triple(0x22, 0xc5, 0x5e)
        val amber = Triple(0xf5, 0x9e, 0x0b)
        val red = Triple(0xef, 0x44, 0x44)
        fun blend(a: Triple<Int, Int, Int>, b: Triple<Int, Int, Int>, t: Double): Long {
            val tt = t.coerceIn(0.0, 1.0)
            val r = (a.first + (b.first - a.first) * tt).toInt()
            val g = (a.second + (b.second - a.second) * tt).toInt()
            val bl = (a.third + (b.third - a.third) * tt).toInt()
            return 0xFF000000L or (r.toLong() shl 16) or (g.toLong() shl 8) or bl.toLong()
        }
        return if (ratio <= 1.0) blend(green, amber, ratio) else blend(amber, red, ratio - 1.0)
    }

    /**
     * "never", "just now", "{n}m ago", "{h}h ago", "yesterday", "{n}d ago": lastGLANCE's
     * `formatElapsed`. Hours while under a day, even across midnight; days count by the calendar.
     */
    fun formatElapsed(last: Instant?, now: Instant, zone: java.time.ZoneId = java.time.ZoneId.systemDefault()): String {
        if (last == null) return "never"
        val minutes = java.time.Duration.between(last, now).toMinutes()
        if (minutes < 1) return "just now"
        if (minutes < 60) return "${minutes}m ago"
        val lastDate = last.atZone(zone).toLocalDate()
        val nowDate = now.atZone(zone).toLocalDate()
        val dayDiff = java.time.temporal.ChronoUnit.DAYS.between(lastDate, nowDate)
        if (dayDiff == 0L || (elapsedDays(last, now) ?: 0.0) < 1.0) return "${minutes / 60}h ago"
        if (dayDiff == 1L) return "yesterday"
        return "${dayDiff}d ago"
    }

    /**
     * "due now", "today", "tomorrow", "in {n}d": lastGLANCE's `formatNextDue`. "Due now" goes by
     * time elapsed, the rest by the calendar: the date last done plus the cadence, counted from
     * today's date.
     */
    fun formatNextDue(last: Instant?, cadenceDays: Int?, now: Instant, zone: java.time.ZoneId = java.time.ZoneId.systemDefault()): String? {
        val elapsed = elapsedDays(last, now)
        if (last == null || elapsed == null || cadenceDays == null) return null
        if (elapsed >= cadenceDays) return "due now"
        return dayLabel(last.atZone(zone).toLocalDate().plusDays(cadenceDays.toLong()), now, zone)
    }

    /** [formatNextDue] for a chore, by its plan or snooze when it has one. */
    fun formatNextDue(chore: Chore, now: Instant, zone: java.time.ZoneId = java.time.ZoneId.systemDefault()): String? {
        val w = dueWindow(chore, zone) ?: return formatNextDue(chore.lastDoneAt, chore.targetCadenceDays, now, zone)
        return if (now >= w.due) "due now" else dayLabel(w.day, now, zone)
    }

    private fun dayLabel(day: LocalDate, now: Instant, zone: java.time.ZoneId): String =
        when (val daysUntil = java.time.temporal.ChronoUnit.DAYS.between(now.atZone(zone).toLocalDate(), day)) {
            0L -> "today"
            1L -> "tomorrow"
            else -> "in ${daysUntil}d"
        }
}

// endregion

/** What quick capture produces before it becomes a task. */
data class TaskDraft(
    val title: String,
    val date: LocalDate? = null,
    val startMin: Int? = null,
    val durationMin: Int = 30,
    val priority: Int = 0,
    val deadline: LocalDate? = null,
    val colorHex: String = TaskColors.BLUE,
    val projectId: String? = null,
)

/** Progress as dayGLANCE computes it: duration-weighted, null when nothing is measurable. */
data class Progress(val completedMinutes: Int, val totalMinutes: Int, val done: Int, val total: Int) {
    val fraction: Float? get() = if (totalMinutes <= 0) null else completedMinutes.toFloat() / totalMinutes
    val percent: Int? get() = if (totalMinutes <= 0) null else ProgressMath.percent(completedMinutes.toDouble() / totalMinutes)
}

/** What a project's card says: its lasting progress, and its day when it has repeating work. */
data class ProjectCardProgress(
    val lasting: Progress,
    /** False when the only work is repeating: "0/0 tasks" reads as wrong there. */
    val showCount: Boolean,
    /** Starts again each day; null when nothing of the project repeats that day. */
    val day: Progress?,
)

/** dayGLANCE's `packages/agenda-core/src/progress.js`, and its Day Dial's `computeDayCompletion`. */
object ProgressMath {
    private val Task.weight: Int get() = if (durationMin > 0) durationMin else 30

    private fun of(tasks: List<Task>, weight: (Task) -> Int): Progress {
        val done = tasks.filter { it.completed }
        return Progress(done.sumOf(weight), tasks.sumOf(weight), done.size, tasks.size)
    }

    /** Whole percent, rounded as dayGLANCE rounds it, in doubles so a half falls the same way. */
    fun percent(fraction: Double): Int = (fraction * 100).roundToInt()

    /**
     * A project's lasting progress. An occurrence of a repeating task is not in it: a series never
     * finishes. A task without a duration counts as 30 minutes.
     */
    fun project(projectId: String, tasks: List<Task>): Progress =
        of(tasks.filter { it.projectId == projectId && it.recurringId == null }) { it.weight }

    /**
     * A project's repeating tasks on [date], and, when the project itself [repeats], its one-offs
     * dated that day. Null when there are none.
     */
    fun projectDay(projectId: String, tasks: List<Task>, date: LocalDate, repeats: Boolean): Progress? =
        tasks.filter { it.projectId == projectId && it.date == date && (repeats || it.recurringId != null) }
            .ifEmpty { null }?.let { mine -> of(mine) { it.weight } }

    /**
     * A project's card on [today]. The snapshot does not say which projects repeat, but only a
     * repeating one has [groups]; one drawn task by task has none, so its one-offs stay out of the day.
     */
    fun projectCard(projectId: String, tasks: List<Task>, groups: List<SeriesGroup>, today: LocalDate): ProjectCardProgress {
        val lasting = project(projectId, tasks)
        val hasSeries = tasks.any { it.projectId == projectId && it.recurringId != null && it.date != null && it.date >= today }
        return ProjectCardProgress(
            lasting = lasting,
            showCount = lasting.total > 0 || !hasSeries,
            day = projectDay(projectId, tasks, today, repeats = groups.any { it.projectId == projectId }),
        )
    }

    /** Weighted average of the goal's projects, each weighted by its total task minutes. */
    fun goal(goalId: String, projects: List<Project>, tasks: List<Task>): Double {
        var weighted = 0.0
        var weight = 0
        for ((_, pr) in goalBars(goalId, projects, tasks)) {
            weighted += pr.completedMinutes.toDouble() / pr.totalMinutes * pr.totalMinutes
            weight += pr.totalMinutes
        }
        return if (weight == 0) 0.0 else weighted / weight
    }

    /**
     * The goal's projects that have something to measure, for its row's segments. One without is
     * left out: an empty segment would say it has made no progress.
     */
    fun goalBars(goalId: String, projects: List<Project>, tasks: List<Task>): List<Pair<Project, Progress>> =
        projects.filter { it.goalId == goalId && it.status != GoalStatus.ARCHIVED }
            .map { it to project(it.id, tasks) }
            .filter { (_, pr) -> pr.totalMinutes > 0 }

    /**
     * How much of [date]'s planned time is done, for the dial's Done ring: timed tasks by their
     * minutes. All-day items have no minutes to weigh, and a calendar event is not the user's to
     * complete.
     */
    fun dayDone(tasks: List<Task>, date: LocalDate): Progress =
        of(tasks.filter { it.date == date && !it.isAllDay && it.startMin != null && it.completable && it.durationMin > 0 }) { it.durationMin }
}
