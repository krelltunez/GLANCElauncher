package app.glance.launcher.data

import java.time.LocalDate

/**
 * How a repeating project's day stands on dayGLANCE's calendar (its "On the calendar" setting):
 * one chip a day, or not there at all. A project drawn task by task has no group.
 */
enum class SeriesMode { SUMMARY, HIDDEN }

/**
 * A repeating project's day as dayGLANCE sends it (the snapshot's `seriesGroups`): the all-day
 * occurrences in [taskIds], which stay in the task rows, stand as one item. [done] and [total]
 * are as sent; what is drawn is counted from the rows ([SeriesChip]).
 */
data class SeriesGroup(
    val id: String,
    val projectId: String,
    val date: LocalDate,
    /** Wikilinks already stripped; drawn as sent. */
    val title: String,
    /** The project's colour, else its goal's: what dayGLANCE's own chip uses, not always the project row's. */
    val colorHex: String,
    val mode: SeriesMode,
    val done: Int,
    val total: Int,
    val taskIds: List<String>,
)

/**
 * A group with its [tasks] looked up. The count comes from them, so a tick still waiting for
 * dayGLANCE shows in the count as it does on the task's own checkbox.
 */
data class SeriesChip(val group: SeriesGroup, val tasks: List<Task>) {
    val done: Int get() = tasks.count { it.completed }
    val total: Int get() = tasks.size
    val isDone: Boolean get() = total > 0 && done == total
    val count: String get() = "$done/$total"

    /** The chip as an all-day row, for the surfaces that only mark a day (the month cells). */
    fun asAllDayTask(): Task = Task(
        id = group.id, title = group.title, date = group.date, startMin = null, durationMin = 0,
        isAllDay = true, completed = isDone, colorHex = group.colorHex, projectId = group.projectId,
    )
}

/**
 * The task list split by the groups: [rows] are drawn one by one, [chips] stand for the rest.
 * Every surface that lists or counts a day's tasks takes both from here, so all of them leave out
 * the same rows. With no groups [rows] is the task list itself and nothing changes.
 * [missed] are the tasks missed on their day, beside both: whatever counts, or lists what is to do,
 * reads [rows], and only what draws a day draws them.
 */
data class GroupedTasks(val rows: List<Task>, val chips: List<SeriesChip>, val missed: List<Task> = emptyList()) {
    /** The calendar's chips: dayGLANCE's SCHED and MONTH draw nothing for a project off the calendar. */
    val calendarChips: List<SeriesChip> get() = chips.filter { it.group.mode == SeriesMode.SUMMARY }

    /** What a month cell draws, per date: the rows, one all-day item per calendar chip, and the missed tasks. */
    fun cellItems(): Map<LocalDate, List<Task>> =
        (rows + calendarChips.map { it.asAllDayTask() } + missed).filter { it.date != null }.groupBy { it.date!! }

    companion object {
        fun of(tasks: List<Task>, groups: List<SeriesGroup>, missed: List<Task> = emptyList()): GroupedTasks {
            if (groups.isEmpty()) return GroupedTasks(tasks, emptyList(), missed)
            val byId = tasks.associateBy { it.id }
            val chips = groups.mapNotNull { g ->
                // An occurrence given a time of its own is in no group; one just moved here, before
                // the next snapshot says so, is drawn as the row it now is.
                val mine = g.taskIds.mapNotNull { byId[it] }.filter { it.isAllDay && it.date == g.date }
                if (mine.isEmpty()) null else SeriesChip(g, mine)
            }
            val grouped = chips.flatMapTo(HashSet()) { c -> c.tasks.map { it.id } }
            return GroupedTasks(if (grouped.isEmpty()) tasks else tasks.filter { it.id !in grouped }, chips, missed)
        }
    }
}
