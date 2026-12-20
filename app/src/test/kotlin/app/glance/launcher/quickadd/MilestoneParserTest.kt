package app.glance.launcher.quickadd

import app.glance.launcher.data.Precision
import java.time.LocalDate
import java.util.Locale
import kotlin.test.Test
import kotlin.test.assertEquals

class MilestoneParserTest {
    /** A Friday. */
    private val today = LocalDate.of(2026, 12, 18)

    private fun check(input: String, title: String, date: String, precision: Precision = Precision.DAY, dated: Boolean = true) {
        val r = MilestoneParser.parse(input, today, Locale.US)
        assertEquals(title, r.draft.title, input)
        assertEquals(LocalDate.parse(date), r.draft.date, input)
        assertEquals(precision, r.draft.precision, input)
        assertEquals(dated, r.dated, input)
    }

    @Test
    fun `the spec's own sentence, and no date at all`() {
        check("saw Tool, Ball Arena, tonight", "Saw Tool, Ball Arena", "2026-12-18")
        check("saw Tool, Ball Arena, tonight at 8pm", "Saw Tool, Ball Arena", "2026-12-18")
        check("Finished the book", "Finished the book", "2026-12-18", dated = false)
    }

    @Test
    fun `near days`() {
        check("ran a 10k yesterday", "Ran a 10k", "2026-12-17")
        check("yesterday morning: first snow", "First snow", "2026-12-17")
        check("Dinner with Mara last night", "Dinner with Mara", "2026-12-17")
        check("Surgery tomorrow at 7:30", "Surgery", "2026-12-19")
    }

    @Test
    fun `a weekday is the last one unless it says next or this`() {
        check("Offer letter came friday", "Offer letter came", "2026-12-18")
        check("Offer letter came on thursday", "Offer letter came", "2026-12-17")
        check("Offer letter came last friday", "Offer letter came", "2026-12-11")
        check("Closing next friday", "Closing", "2026-12-25")
        check("Closing this monday", "Closing", "2026-12-21")
        // A short day name alone is as likely a word.
        check("Sat by the lake", "Sat by the lake", "2026-12-18", dated = false)
    }

    @Test
    fun `full dates, however they are written`() {
        for (s in listOf("2019-10-03", "10/3/2019", "October 3, 2019", "oct 3 2019", "3 October 2019", "on the 3rd of october, 2019", "on October 3rd, 2019")) {
            check("Moved to the coast $s", "Moved to the coast", "2019-10-03")
        }
    }

    @Test
    fun `a day with no year is the nearest, behind or ahead`() {
        check("Juniper came home october 3", "Juniper came home", "2026-10-03")
        check("Flight to Lisbon jan 5", "Flight to Lisbon", "2027-01-05")
        check("Flight to Lisbon 1/5", "Flight to Lisbon", "2027-01-05")
        check("Party december 31st", "Party", "2026-12-31")
    }

    @Test
    fun `months and years stay months and years`() {
        check("Moved to the coast, june 2019", "Moved to the coast", "2019-06-15", Precision.MONTH)
        check("Moved to the coast in June 2019", "Moved to the coast", "2019-06-15", Precision.MONTH)
        check("Started cello last month", "Started cello", "2026-11-15", Precision.MONTH)
        check("Started cello 5 months ago", "Started cello", "2026-07-15", Precision.MONTH)
        check("Visited in october", "Visited", "2026-10-15", Precision.MONTH)
        check("Trip next march", "Trip", "2027-03-15", Precision.MONTH)
        check("graduated 1996", "Graduated", "1996-01-01", Precision.YEAR)
        check("Graduated in 1996 from State", "Graduated from State", "1996-01-01", Precision.YEAR)
        check("Met Sam 20 years ago", "Met Sam", "2006-01-01", Precision.YEAR)
        check("Sabbatical next year", "Sabbatical", "2027-01-01", Precision.YEAR)
    }

    @Test
    fun `days and weeks are days`() {
        check("Broke my wrist two weeks ago", "Broke my wrist", "2026-12-04")
        check("Lease starts in 10 days", "Lease starts", "2026-12-28")
        check("Fell off a ladder last week", "Fell off a ladder", "2026-12-11")
    }

    @Test
    fun `numbers and names that are not dates stay in the title`() {
        check("Saw Blade Runner 2049", "Saw Blade Runner 2049", "2026-12-18", dated = false)
        check("Saw Blade Runner 2049 tonight", "Saw Blade Runner 2049", "2026-12-18")
        check("May said yes", "May said yes", "2026-12-18", dated = false)
        check("Flew on a 737-800", "Flew on a 737-800", "2026-12-18", dated = false)
        check("Read 1984", "Read", "1984-01-01", Precision.YEAR)
        // Not a day there is: left alone.
        check("Version 13/45 shipped", "Version 13/45 shipped", "2026-12-18", dated = false)
    }

    @Test
    fun `nothing but a date keeps its words as the title`() {
        check("yesterday", "Yesterday", "2026-12-17")
    }

    @Test
    fun `the search row says the date as it was read`() {
        fun say(s: String) = MilestoneParser.describe(MilestoneParser.parse(s, today, Locale.US), today, Locale.US)
        assertEquals("December 18, 2026 · today", say("Finished the book"))
        assertEquals("June 2019 · 7 years ago", say("Moved, june 2019"))
        assertEquals("1996 · 30 years ago", say("graduated 1996"))
    }
}
