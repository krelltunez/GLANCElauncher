package app.glance.launcher.data

import java.time.LocalDate
import java.util.Locale
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class LifeGlanceTest {
    private val today = LocalDate.of(2026, 12, 18)
    private val birth = LocalDate.of(1974, 9, 13)
    private fun m(id: String, date: String, p: Precision = Precision.DAY, series: String? = null) =
        Milestone(id, id, LocalDate.parse(date), p, seriesId = series, annual = series != null)
    private fun life(vararg ms: Milestone) = LifeGlanceData(birth, ms.toList())

    @Test
    fun `age turns on the birthday, and there is none without a birth date or before it`() {
        assertEquals(51, LifeGlance.age(birth, LocalDate.of(2026, 9, 12)))
        assertEquals(52, LifeGlance.age(birth, LocalDate.of(2026, 9, 13)))
        assertNull(LifeGlance.age(null, today))
        assertNull(LifeGlance.age(birth, birth.minusDays(1)))
    }

    @Test
    fun `on this day takes the day in earlier years, a month all month and a year never`() {
        val out = LifeGlance.onThisDay(
            life(
                m("month", "1999-12-15", Precision.MONTH), m("day", "2018-12-18"), m("older", "2005-12-18"),
                m("today", "2026-12-18"), m("other", "2018-12-17"), m("ahead", "2027-12-18"), m("thisMonth", "2026-12-15", Precision.MONTH),
            ),
            today,
        )
        assertEquals(listOf("older", "day", "month"), out.map { it.milestone.id })
        assertEquals(listOf(21, 8, 27), out.map { it.yearsAgo })
        assertEquals("8 years ago, you were 44", LifeGlance.anniversaryText(out[1]))
        // January 1 is how a year is stored, not the day it happened.
        assertEquals(emptyList(), LifeGlance.onThisDay(life(m("year", "2001-01-01", Precision.YEAR)), LocalDate.of(2026, 1, 1)))
    }

    @Test
    fun `a yearly milestone is on this day once, from its first year`() {
        val series = (2007..2029).map { m("w$it", "$it-12-18", series = "wedding") }.toTypedArray()
        val one = LifeGlance.onThisDay(life(*series), today).single()
        assertEquals("w2007", one.milestone.id)
        assertEquals(19, one.yearsAgo)
        // Today's own is what is coming up, and the next is not listed again under it.
        assertEquals(listOf("w2026"), LifeGlance.comingUp(life(*series), today, 5).map { it.id })
        assertEquals(listOf("w2025"), LifeGlance.recently(life(*series), today, 5).map { it.id })
    }

    @Test
    fun `the day you were born has no age, nor does anything before it`() {
        val a = LifeGlance.onThisDay(life(m("born", "1974-09-13"), m("parents", "1970-09-13")), LocalDate.of(2026, 9, 13))
        assertEquals(listOf("56 years ago", "52 years ago"), a.map { LifeGlance.anniversaryText(it) })
        val last = LifeGlance.onThisDay(LifeGlanceData(null, listOf(m("x", "2025-12-18"))), today).single()
        assertEquals("A year ago", LifeGlance.anniversaryText(last))
    }

    @Test
    fun `coming up starts with today and recently ends before it`() {
        val d = life(m("past", "2026-12-17"), m("now", "2026-12-18"), m("soon", "2026-12-27"), m("far", "2028-01-01", Precision.YEAR), m("old", "2020-01-01"))
        assertEquals(listOf("now", "soon", "far"), LifeGlance.comingUp(d, today, 4).map { it.id })
        assertEquals(listOf("now", "soon"), LifeGlance.comingUp(d, today, 2).map { it.id })
        assertEquals(listOf("past", "old"), LifeGlance.recently(d, today, 2).map { it.id })
    }

    @Test
    fun `the distance is in words no finer than the date`() {
        fun day(date: String) = LifeGlance.relative(m("x", date), today)
        assertEquals("today", day("2026-12-18"))
        assertEquals("tomorrow", day("2026-12-19"))
        assertEquals("yesterday", day("2026-12-17"))
        assertEquals("in 30 days", day("2027-01-17"))
        assertEquals("in a month", day("2027-01-18"))
        assertEquals("in 2 months", day("2027-03-12"))
        assertEquals("in a year", day("2027-12-18"))
        assertEquals("in 3 years", day("2029-12-20"))
        assertEquals("19 days ago", day("2026-11-29"))
        assertEquals("2 months ago", day("2026-10-05"))
        assertEquals("a year ago", day("2025-06-01"))
        assertEquals("52 years ago", day("1974-09-13"))
        fun month(date: String) = LifeGlance.relative(m("x", date, Precision.MONTH), today)
        assertEquals("this month", month("2026-12-15"))
        assertEquals("next month", month("2027-01-15"))
        assertEquals("last month", month("2026-11-15"))
        assertEquals("in 2 months", month("2027-02-15"))
        assertEquals("27 years ago", month("1999-12-15"))
        fun year(date: String) = LifeGlance.relative(m("x", date, Precision.YEAR), today)
        assertEquals("this year", year("2026-01-01"))
        assertEquals("next year", year("2027-01-01"))
        assertEquals("last year", year("2025-01-01"))
        assertEquals("in 2 years", year("2028-01-01"))
    }

    @Test
    fun `a date reads as precisely as it was given`() {
        assertEquals("October 3, 2019", LifeGlance.dateText(m("x", "2019-10-03"), Locale.US))
        assertEquals("October 2019", LifeGlance.dateText(m("x", "2019-10-15", Precision.MONTH), Locale.US))
        assertEquals("2019", LifeGlance.dateText(m("x", "2019-01-01", Precision.YEAR), Locale.US))
    }

    @Test
    fun `the current chapter is the one begun last of those running`() {
        fun c(id: String, start: String, end: String? = null) = Chapter(id, id, LocalDate.parse(start), end?.let { LocalDate.parse(it) })
        val all = listOf(c("long", "2020-11-08"), c("new", "2025-09-09"), c("over", "2026-05-01", "2026-12-17"), c("next", "2027-01-01"))
        assertEquals("new", LifeGlance.currentChapter(all, today)?.id)
        // Its last day is still in it.
        assertEquals("over", LifeGlance.currentChapter(all, LocalDate.of(2026, 12, 17))?.id)
        assertNull(LifeGlance.currentChapter(listOf(c("next", "2027-01-01")), today))
    }

    @Test
    fun `a chapter's length is years and months, then days for a new one`() {
        fun since(date: String) = LifeGlance.runningLength(LocalDate.parse(date), today)
        assertEquals("6 years 1 month", since("2020-11-08"))
        assertEquals("2 years", since("2024-12-18"))
        assertEquals("5 months", since("2026-07-10"))
        assertEquals("1 day", since("2026-12-17"))
        assertEquals("since today", since("2026-12-18"))
    }

    @Test
    fun `days left in the year`() {
        assertEquals("13 days left in the year", LifeGlance.daysLeftText(today))
        assertEquals("1 day left in the year", LifeGlance.daysLeftText(LocalDate.of(2026, 12, 30)))
        assertEquals("The last day of the year", LifeGlance.daysLeftText(LocalDate.of(2026, 12, 31)))
        assertEquals(365, LifeGlance.daysLeftInYear(LocalDate.of(2028, 1, 1)))
    }

    @Test
    fun `the demo has something on every card, on any day of the year`() {
        for (offset in 0L until 366L step 5) {
            val day = LocalDate.of(2027, 12, 31).plusDays(offset)
            val d = FakeSeed(day, day.atTime(10, 0).toInstant(java.time.ZoneOffset.UTC), java.time.ZoneOffset.UTC).lifeGlance
            assertEquals(52, LifeGlance.age(d.birthDate, day), "$day")
            assertEquals("The coast years,Evening classes,Learning the cello", d.chapters.filter { it.start < day && (it.end == null || it.end > day) }.sortedBy { it.title.replace("The", "A") }.joinToString(",") { it.title })
            assertEquals("chapter-cello", LifeGlance.currentChapter(d.chapters, day)?.id)
            assertEquals(4, LifeGlance.comingUp(d, day, 4).size, "$day")
            assertEquals(2, LifeGlance.recently(d, day, 2).size, "$day")
            // A leap day has its anniversaries only in leap years.
            if (day.month != java.time.Month.FEBRUARY || day.dayOfMonth != 29) assertEquals(true, LifeGlance.onThisDay(d, day).size >= 2, "$day")
        }
    }

    @Test
    fun `a chapter says its dates by the month, its length and the ages it spans`() {
        val now = LocalDate.of(2026, 12, 20)
        val birth = LocalDate.of(1974, 9, 14)
        fun of(start: String, end: String? = null): List<String?> {
            val c = Chapter("c", "c", LocalDate.parse(start), end?.let { LocalDate.parse(it) })
            return listOf(LifeGlance.chapterDates(c, now, java.util.Locale.US), LifeGlance.chapterLength(c, now), LifeGlance.chapterAges(birth, c, now))
        }
        assertEquals(listOf("Since November 2020", "6 years 1 month", "Ages 46 to 52"), of("2020-11-08"))
        assertEquals(listOf("September 1996 to December 1999", "3 years 3 months", "Ages 21 to 25"), of("1996-09-01", "1999-12-15"))
        // It counts its last day, so a whole month is one.
        assertEquals(listOf("May 2026", "1 month", "Age 51"), of("2026-05-01", "2026-05-31"))
        assertEquals("May to August 2026", of("2026-05-04", "2026-08-24")[0])
        // Running to an end already set, begun today, and not begun.
        assertEquals(listOf("December 2024 to March 2027", "2 years so far", "Ages 50 to 52"), of("2024-12-20", "2027-03-12"))
        assertEquals(listOf("Since December 2026", "Since today", "Age 52"), of("2026-12-20"))
        assertEquals(listOf("From March 2027", "Begins in 2 months", "Age 52"), of("2027-03-01"))
        // No birth date, or a chapter older than the user.
        assertEquals(null, LifeGlance.chapterAges(null, Chapter("c", "c", now), now))
        assertEquals(null, of("1960-01-01", "1980-01-01")[2])
    }
}
