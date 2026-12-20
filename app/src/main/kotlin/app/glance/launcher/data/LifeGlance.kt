package app.glance.launcher.data

import java.time.LocalDate
import java.time.Period
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit
import java.util.Locale

/** How much of a milestone's date is meant: lifeGLANCE stores a month as its 15th and a year as January 1. */
enum class Precision { DAY, MONTH, YEAR }

/** One moment in a life. [seriesId] joins the years of a yearly one, each of which is a milestone of its own. */
data class Milestone(
    val id: String,
    val title: String,
    val date: LocalDate,
    val precision: Precision = Precision.DAY,
    val category: String = LifeGlance.DEFAULT_CATEGORY,
    /** Its category's colour, as lifeGLANCE resolved it. */
    val colorHex: String = LifeGlance.AMBER,
    val annual: Boolean = false,
    val seriesId: String? = null,
)

/** A stretch of a life. A null [end] is ongoing; a set one is the last day, and can be ahead. */
data class Chapter(
    val id: String,
    val title: String,
    val start: LocalDate,
    val end: LocalDate? = null,
    /** The chapter's own colour, which need not be its category's. */
    val colorHex: String = LifeGlance.AMBER,
    val category: String? = null,
)

data class LifeCategory(val id: String, val label: String, val colorHex: String)

/** What the launcher knows of the user's own life. [birthDate] is a lifeGLANCE setting, and can be empty. */
data class LifeGlanceData(
    val birthDate: LocalDate? = null,
    val milestones: List<Milestone> = emptyList(),
    val chapters: List<Chapter> = emptyList(),
    val categories: List<LifeCategory> = emptyList(),
)

/** A milestone to create, as the search bar read it. */
data class MilestoneDraft(val title: String, val date: LocalDate, val precision: Precision = Precision.DAY)

/** A milestone of an earlier year that falls on today; [age] is how old the user was, where that says something. */
data class Anniversary(val milestone: Milestone, val yearsAgo: Int, val age: Int?)

/**
 * What the lifeGLANCE page works out from dates (decision 88). All of it is calendar arithmetic on
 * the snapshot, so an old snapshot still reads right the day after. Pure, so it is tested on the JVM.
 */
object LifeGlance {
    const val DEFAULT_CATEGORY = "personal"
    /** lifeGLANCE's amber, its Personal category's colour: for a row that came without one. */
    const val AMBER = "#C8A96E"

    /** [draft] as the milestone lifeGLANCE will make of it: in the Personal category, which is what it gives one that names none. */
    fun created(id: String, draft: MilestoneDraft, categories: List<LifeCategory>): Milestone = Milestone(
        id = id, title = draft.title, date = draft.date, precision = draft.precision,
        colorHex = categories.firstOrNull { it.id == DEFAULT_CATEGORY }?.colorHex ?: AMBER,
    )

    /** How old someone born on [birth] is on [on], or null before they were born or without a birth date. */
    fun age(birth: LocalDate?, on: LocalDate): Int? =
        birth?.takeIf { !it.isAfter(on) }?.let { Period.between(it, on).years }

    /** The app's own line: a milestone is past once its date is, so today's is still ahead. */
    fun isPast(m: Milestone, today: LocalDate): Boolean = m.date.isBefore(today)

    /**
     * Milestones of earlier years on today's month and day, by lifeGLANCE's own rules: one dated by
     * the month counts all that month, one dated by the year never does. A yearly one is listed
     * once, as the first of its years, where the app would list every year. Days come before months,
     * then the longest ago.
     */
    fun onThisDay(data: LifeGlanceData, today: LocalDate): List<Anniversary> =
        data.milestones
            .filter { m ->
                m.date.year < today.year && m.date.month == today.month && when (m.precision) {
                    Precision.DAY -> m.date.dayOfMonth == today.dayOfMonth
                    Precision.MONTH -> true
                    Precision.YEAR -> false
                }
            }
            .groupBy { seriesKey(it) }.values
            .map { series -> series.minBy { it.date } }
            .sortedWith(compareBy({ it.precision }, { it.date }, { it.title }))
            .map { m -> Anniversary(m, today.year - m.date.year, age(data.birthDate, m.date)?.takeIf { it > 0 }) }

    /** The next [limit] milestones, today's first. A yearly one is listed once, for the next of its years. */
    fun comingUp(data: LifeGlanceData, today: LocalDate, limit: Int): List<Milestone> =
        data.milestones.filterNot { isPast(it, today) }
            .groupBy { seriesKey(it) }.values
            .map { series -> series.minBy { it.date } }
            .sortedWith(compareBy({ it.date }, { it.title }))
            .take(limit)

    /** The last [limit] milestones that have passed, latest first. A yearly one is listed once. */
    fun recently(data: LifeGlanceData, today: LocalDate, limit: Int): List<Milestone> =
        data.milestones.filter { isPast(it, today) }
            .groupBy { seriesKey(it) }.values
            .map { series -> series.maxBy { it.date } }
            .sortedWith(compareByDescending<Milestone> { it.date }.thenBy { it.title })
            .take(limit)

    private fun seriesKey(m: Milestone): String = m.seriesId?.let { "series:$it" } ?: "one:${m.id}"

    /** The chapter the user is in: of those running on [today], the one that started last, as the app's widget picks. */
    fun currentChapter(chapters: List<Chapter>, today: LocalDate): Chapter? =
        chapters.filter { !it.start.isAfter(today) && (it.end == null || !it.end.isBefore(today)) }.maxByOrNull { it.start }

    /** How long since [start]: "6 years 2 months", "5 months", "12 days"; "since today" on its first day. */
    fun runningLength(start: LocalDate, today: LocalDate): String {
        val p = Period.between(start, today)
        val months = p.years * 12 + p.months
        if (months == 0) return if (p.days <= 0) "since today" else count(p.days, "day")
        return listOfNotNull(
            p.years.takeIf { it > 0 }?.let { count(it, "year") },
            p.months.takeIf { it > 0 }?.let { count(it, "month") },
        ).joinToString(" ")
    }

    /**
     * A chapter's dates, by the month: lifeGLANCE does not say how exact they are. "Since November
     * 2020", "September 1996 to December 1999", "May to August 2026", and "From March 2027" for one not begun.
     */
    fun chapterDates(c: Chapter, today: LocalDate, locale: Locale = Locale.getDefault()): String {
        fun month(d: LocalDate) = dateText(d, Precision.MONTH, locale)
        return when {
            c.end == null -> (if (c.start.isAfter(today)) "From " else "Since ") + month(c.start)
            YearMonth.from(c.start) == YearMonth.from(c.end) -> month(c.start)
            c.start.year == c.end.year -> "${c.start.format(DateTimeFormatter.ofPattern("LLLL", locale))} to ${month(c.end)}"
            else -> "${month(c.start)} to ${month(c.end)}"
        }
    }

    /** How long a chapter was, or has been: "3 years 3 months", "2 years so far", "Begins in 3 months". */
    fun chapterLength(c: Chapter, today: LocalDate): String = when {
        c.start.isAfter(today) -> "Begins " + relative(Milestone(c.id, c.title, c.start), today)
        c.end != null && c.end.isBefore(today) -> runningLength(c.start, c.end.plusDays(1))
        c.start == today -> "Since today"
        c.end != null -> runningLength(c.start, today) + " so far"
        else -> runningLength(c.start, today)
    }

    /** How old the user was through a chapter, to today in one that is running: "Ages 46 to 52", "Age 52". */
    fun chapterAges(birth: LocalDate?, c: Chapter, today: LocalDate): String? {
        val from = age(birth, c.start) ?: return null
        val to = age(birth, c.end ?: maxOf(today, c.start)) ?: return null
        return if (from == to) "Age $from" else "Ages $from to $to"
    }

    /** Whole days after [today] before the year is out: 0 on December 31. */
    fun daysLeftInYear(today: LocalDate): Int = today.lengthOfYear() - today.dayOfYear

    fun daysLeftText(today: LocalDate): String = when (val n = daysLeftInYear(today)) {
        0 -> "The last day of the year"
        else -> "${count(n, "day")} left in the year"
    }

    /**
     * How far off a milestone is, in words no finer than its date: "today", "in 12 days", "in 3
     * months", "in 2 years", and "8 days ago" the other way. One dated by the month or the year
     * is never counted in days.
     */
    fun relative(m: Milestone, today: LocalDate): String {
        if (m.precision == Precision.YEAR) return wholeSpan(m.date.year - today.year, "year")
        if (m.precision == Precision.MONTH) {
            val months = ChronoUnit.MONTHS.between(YearMonth.from(today), YearMonth.from(m.date)).toInt()
            return if (months in -11..11) wholeSpan(months, "month") else counted(months / 12, "year")
        }
        val days = ChronoUnit.DAYS.between(today, m.date).toInt()
        val p = Period.between(today, m.date)
        val months = p.years * 12 + p.months
        return when {
            days == 0 -> "today"
            days == 1 -> "tomorrow"
            days == -1 -> "yesterday"
            months == 0 -> if (days > 0) "in $days days" else "${-days} days ago"
            months in -11..11 -> counted(months, "month")
            else -> counted(months / 12, "year")
        }
    }

    /** "this month", "next month", "last month", else [counted]: a whole month or year has no nearer word. */
    private fun wholeSpan(n: Int, unit: String): String = when (n) {
        0 -> "this $unit"
        1 -> "next $unit"
        -1 -> "last $unit"
        else -> counted(n, unit)
    }

    private fun counted(n: Int, unit: String): String = when {
        n == 1 -> "in a $unit"
        n == -1 -> "a $unit ago"
        n > 0 -> "in $n ${unit}s"
        else -> "${-n} ${unit}s ago"
    }

    /** "8 years ago, you were 44"; no age where there is none to give. */
    fun anniversaryText(a: Anniversary): String {
        val ago = if (a.yearsAgo == 1) "A year ago" else "${a.yearsAgo} years ago"
        return if (a.age == null) ago else "$ago, you were ${a.age}"
    }

    /** A milestone's date as precisely as it was given: "October 3, 2019", "October 2019", "2019". */
    fun dateText(m: Milestone, locale: Locale = Locale.getDefault()): String = dateText(m.date, m.precision, locale)

    fun dateText(date: LocalDate, precision: Precision, locale: Locale = Locale.getDefault()): String = date.format(
        DateTimeFormatter.ofPattern(
            when (precision) {
                Precision.DAY -> "MMMM d, yyyy"
                Precision.MONTH -> "MMMM yyyy"
                Precision.YEAR -> "yyyy"
            },
            locale,
        ),
    )

    private fun count(n: Int, unit: String): String = if (n == 1) "1 $unit" else "$n ${unit}s"
}
