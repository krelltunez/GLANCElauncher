package app.glance.launcher.quickadd

import app.glance.launcher.data.LifeGlance
import app.glance.launcher.data.MilestoneDraft
import app.glance.launcher.data.Precision
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.Month
import java.time.YearMonth
import java.time.temporal.ChronoUnit
import java.util.Locale
import kotlin.math.abs

/**
 * Reads a sentence into a milestone for lifeGLANCE (decision 88). [QuickAddParser] cannot do it: a
 * task is ahead, so it takes "friday" and "October 3" as the next one, where a milestone is as
 * often behind, and may be known only to the month or the year.
 *
 * Read, the most exact first, and the right-most of a kind:
 * - `2019-10-03`, `10/3/2019`, `October 3, 2019`, `3 October 2019`;
 * - `October 2019` (the month), and `last month`, `next year`, `this month`;
 * - `3 days ago`, `in 2 weeks` (a day); `5 months ago` (the month); `20 years ago` (the year);
 * - `today`, `tonight`, `this morning`, `yesterday`, `last night`, `tomorrow`;
 * - `last friday`, `next friday`, `this friday`, and `friday` alone, the last one;
 * - `October 3`, `10/3`, `in October`: the nearest one, either way;
 * - `in 1996`, and a past year ending the sentence (`graduated 1996`).
 *
 * With no date it is today. A clock time is dropped: a milestone has none.
 */
object MilestoneParser {
    /** [dated] is false when the text named no date and [draft] is for today. */
    data class Result(val draft: MilestoneDraft, val dated: Boolean)

    private data class Found(val range: IntRange, val date: LocalDate, val precision: Precision = Precision.DAY)

    private const val MONTHS = "january|jan|february|feb|march|mar|april|apr|may|june|jun|july|jul|august|aug|september|sept|sep|october|oct|november|nov|december|dec"
    private const val DAYS = "monday|mon|tuesday|tues|tue|wednesday|wed|thursday|thurs|thu|friday|fri|saturday|sat|sunday|sun"
    private const val FULL_DAYS = "monday|tuesday|wednesday|thursday|friday|saturday|sunday"
    private const val PART = "(?:\\s+(?:morning|afternoon|evening|night))?"
    private const val NTH = "(\\d{1,2})(?:st|nd|rd|th)?"

    private fun word(pattern: String) = Regex("(?<![\\p{L}\\p{N}/-])(?:$pattern)(?![\\p{L}\\p{N}/-])", RegexOption.IGNORE_CASE)

    private val iso = word("(?:on\\s+)?(\\d{4})-(\\d{1,2})-(\\d{1,2})")
    private val slashYear = word("(?:on\\s+)?(\\d{1,2})/(\\d{1,2})/(\\d{4})")
    private val monthDayYear = word("(?:on\\s+)?($MONTHS)\\.?\\s+$NTH,?\\s+(\\d{4})")
    private val dayMonthYear = word("(?:on\\s+)?(?:the\\s+)?$NTH\\s+(?:of\\s+)?($MONTHS),?\\s+(\\d{4})")
    private val monthYear = word("(?:back\\s+)?(?:in\\s+)?($MONTHS),?\\s+(?:of\\s+)?(\\d{4})")
    private val span = word("(last|this|next)\\s+(week|month|year)")
    private val ago = word("(?:about\\s+)?(an?|\\d{1,3}|one|two|three|four|five|six|seven|eight|nine|ten)\\s+(day|week|month|year)s?\\s+ago")
    private val ahead = word("in\\s+(?:about\\s+)?(an?|\\d{1,3}|one|two|three|four|five|six|seven|eight|nine|ten)\\s+(day|week|month|year)s?")
    private val near = word("(today|tonight|this\\s+(?:morning|afternoon|evening)|yesterday|last\\s+night|tomorrow)$PART")
    private val weekday = word("(?:on\\s+)?(last|this|next|on)\\s+($DAYS)$PART")
    private val bareWeekday = word("($FULL_DAYS)$PART")
    private val monthDay = word("(?:on\\s+)?($MONTHS)\\.?\\s+$NTH")
    private val dayMonth = word("(?:on\\s+)?(?:the\\s+)?$NTH\\s+(?:of\\s+)?($MONTHS)")
    private val slash = word("(?:on\\s+)?(\\d{1,2})/(\\d{1,2})")
    private val inMonth = word("(in|last|this|next)\\s+($MONTHS)")
    private val inYear = word("(?:back\\s+)?in\\s+((?:19|20|21)\\d{2})")
    private val endYear = Regex("(?<![\\p{L}\\p{N}/-])((?:19|20)\\d{2})\\W*$")
    private val clock = word("(?:at\\s+)?(?:\\d{1,2}(?::\\d{2})?\\s*(?:am|pm|a\\.m\\.|p\\.m\\.)|\\d{1,2}:\\d{2})|at\\s+(?:noon|midnight)")

    private val numbers = listOf("one", "two", "three", "four", "five", "six", "seven", "eight", "nine", "ten")

    fun parse(input: String, today: LocalDate = LocalDate.now(), locale: Locale = Locale.getDefault()): Result {
        val text = input.trim()
        val found = readers.firstNotNullOfOrNull { read -> read(text, today) }
        var title = if (found != null) text.removeRange(found.range) else text
        title = clock.replace(title, " ")
            .replace(Regex("\\s+"), " ")
            .replace(Regex("\\s+([,.;])"), "$1")
            .replace(Regex("([,;])(?:\\s*[,;])+"), "$1")
            .trim(' ', ',', ';', ':', '.', '-')
            .replaceFirstChar { if (it.isLowerCase()) it.titlecase(locale) else it.toString() }
        return Result(
            MilestoneDraft(title.ifEmpty { text.replaceFirstChar { it.titlecase(locale) } }, found?.date ?: today, found?.precision ?: Precision.DAY),
            dated = found != null,
        )
    }

    /** What the search row says under the title: the date as precisely as it was read, and how far off it is. */
    fun describe(r: Result, today: LocalDate, locale: Locale = Locale.getDefault()): String {
        val m = LifeGlance.created("", r.draft, emptyList())
        val relative = LifeGlance.relative(m, today)
        return "${LifeGlance.dateText(m, locale)} · $relative"
    }

    // In order: the first kind that reads a date wins, so "October 3, 2019" is never just "2019".
    private val readers: List<(String, LocalDate) -> Found?> = listOf(
        { t, _ ->
            rightmost(
                iso.all(t) { g -> day(g[1], g[2], g[3]) } +
                    slashYear.all(t) { g -> day(g[3], g[1], g[2]) } +
                    monthDayYear.all(t) { g -> day(g[3], month(g[1]), g[2]) } +
                    dayMonthYear.all(t) { g -> day(g[3], month(g[2]), g[1]) },
            )
        },
        { t, _ -> rightmost(monthYear.all(t) { g -> whole(g[2], month(g[1])) }) },
        { t, today -> rightmost(ago.all(t) { g -> offset(today, -count(g[1]), g[2]) } + ahead.all(t) { g -> offset(today, count(g[1]), g[2]) }) },
        { t, today -> rightmost(near.all(t) { g -> nearDay(today, g[1]) to Precision.DAY } + weekday.all(t) { g -> named(today, g[1], g[2]) to Precision.DAY }) },
        { t, today -> rightmost(span.all(t) { g -> offset(today, step(g[1]), g[2]) }) },
        { t, today ->
            rightmost(
                monthDay.all(t) { g -> nearest(today, month(g[1]), g[2]) } +
                    dayMonth.all(t) { g -> nearest(today, month(g[2]), g[1]) } +
                    slash.all(t) { g -> nearest(today, g[1], g[2]) },
            )
        },
        { t, today -> rightmost(bareWeekday.all(t) { g -> named(today, "", g[1]) to Precision.DAY }) },
        { t, today -> rightmost(inMonth.all(t) { g -> namedMonth(today, g[1], g[2]) }) },
        { t, today ->
            rightmost(inYear.all(t) { g -> LocalDate.of(g[1].toInt(), 1, 1) to Precision.YEAR })
                ?: rightmost(endYear.all(t) { g -> g[1].toInt().takeIf { it <= today.year }?.let { LocalDate.of(it, 1, 1) to Precision.YEAR } })
        },
    )

    private fun Regex.all(text: String, read: (List<String>) -> Pair<LocalDate, Precision>?): List<Found> =
        findAll(text).mapNotNull { m -> read(m.groupValues)?.let { (d, p) -> Found(m.range, d, p) } }.toList()

    private fun rightmost(found: List<Found>): Found? = found.maxByOrNull { it.range.first }

    private fun day(year: String, month: String?, day: String): Pair<LocalDate, Precision>? =
        runCatching { LocalDate.of(year.toInt(), month!!.toInt(), day.toInt()) to Precision.DAY }.getOrNull()

    /** The month, dated as lifeGLANCE dates one: its 15th. */
    private fun whole(year: String, month: String?): Pair<LocalDate, Precision>? =
        runCatching { monthOf(YearMonth.of(year.toInt(), month!!.toInt())) }.getOrNull()

    private fun monthOf(m: YearMonth): Pair<LocalDate, Precision> = m.atDay(15) to Precision.MONTH

    /** No finer than it was said: days and weeks give a day, months the month, years the year. */
    private fun offset(today: LocalDate, n: Int, unit: String): Pair<LocalDate, Precision> = when (unit.lowercase()) {
        "day" -> today.plusDays(n.toLong()) to Precision.DAY
        "week" -> today.plusWeeks(n.toLong()) to Precision.DAY
        "month" -> monthOf(YearMonth.from(today).plusMonths(n.toLong()))
        else -> LocalDate.of(today.year + n, 1, 1) to Precision.YEAR
    }

    private fun count(word: String): Int = word.toIntOrNull() ?: (numbers.indexOf(word.lowercase()) + 1).coerceAtLeast(1)

    private fun step(word: String): Int = when (word.lowercase()) { "last" -> -1; "next" -> 1; else -> 0 }

    private fun nearDay(today: LocalDate, word: String): LocalDate = when {
        word.equals("yesterday", true) || word.lowercase().endsWith("night") && word.lowercase().startsWith("last") -> today.minusDays(1)
        word.equals("tomorrow", true) -> today.plusDays(1)
        else -> today
    }

    /** "next friday" and "this friday" are ahead (today counts as this), "last friday" behind; alone or "on friday", the last one or today. */
    private fun named(today: LocalDate, which: String, name: String): LocalDate {
        val day = DayOfWeek.entries.first { it.name.startsWith(name.take(3).uppercase()) }
        val ahead = (day.value - today.dayOfWeek.value + 7) % 7L
        return when (which.lowercase()) {
            "next" -> today.plusDays(if (ahead == 0L) 7 else ahead)
            "this" -> today.plusDays(ahead)
            "last" -> today.minusDays(7 - ahead)
            else -> if (ahead == 0L) today else today.minusDays(7 - ahead)
        }
    }

    /** The month and day, with no year said, nearest to today either way. */
    private fun nearest(today: LocalDate, month: String?, day: String): Pair<LocalDate, Precision>? =
        (-1..1).mapNotNull { runCatching { LocalDate.of(today.year + it, month!!.toInt(), day.toInt()) }.getOrNull() }
            .minByOrNull { abs(ChronoUnit.DAYS.between(today, it)) }?.let { it to Precision.DAY }

    private fun namedMonth(today: LocalDate, which: String, name: String): Pair<LocalDate, Precision>? {
        val now = YearMonth.from(today)
        val near = (-1..1).map { YearMonth.of(now.year + it, month(name)!!.toInt()) }
        return when (which.lowercase()) {
            "last" -> near.lastOrNull { it < now }
            "next" -> near.firstOrNull { it > now }
            "this" -> YearMonth.of(now.year, month(name)!!.toInt())
            else -> near.minByOrNull { abs(ChronoUnit.MONTHS.between(now, it)) }
        }?.let { monthOf(it) }
    }

    private fun month(name: String): String? =
        Month.entries.firstOrNull { it.name.startsWith(name.take(3).uppercase()) }?.value?.toString()
}
