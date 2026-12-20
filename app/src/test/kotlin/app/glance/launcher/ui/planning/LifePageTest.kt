package app.glance.launcher.ui.planning

import app.glance.launcher.data.Chapter
import app.glance.launcher.data.LifeGlanceData
import app.glance.launcher.data.Milestone
import app.glance.launcher.data.Precision
import java.time.LocalDate
import java.util.Locale
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals

/** What the Life Dial is handed: the words for its hub, and for a milestone touched on the ring. */
class LifePageTest {
    private val today = LocalDate.of(2026, 12, 20)
    private val locale = Locale.getDefault()

    @BeforeTest fun english() = Locale.setDefault(Locale.US)
    @AfterTest fun restore() = Locale.setDefault(locale)

    @Test
    fun `the hub has the date under the year`() {
        val hub = lifeDialState(LifeGlanceData(chapters = listOf(Chapter("c", "The coast years", LocalDate.of(2020, 11, 8)))), today).hub
        assertEquals("December 20", hub.date)
        assertEquals("The coast years", hub.chapterTitle)
    }

    @Test
    fun `a milestone carries its date and distance, no finer than it was given`() {
        val state = lifeDialState(
            LifeGlanceData(
                milestones = listOf(
                    Milestone("day", "Recital", LocalDate.of(2026, 12, 1)),
                    Milestone("month", "New roof", LocalDate.of(2026, 5, 15), Precision.MONTH),
                    Milestone("year", "Sabbatical", LocalDate.of(2026, 1, 1), Precision.YEAR),
                ),
            ),
            today,
        )
        assertEquals(
            listOf(Triple("day", "December 1, 2026", "19 days ago"), Triple("month", "May 2026", "7 months ago"), Triple("year", "2026", "this year")),
            state.milestones.map { Triple(it.id, it.dateText, it.distance) },
        )
    }

    @Test
    fun `a chapter carries what its own view says`() {
        val c = lifeDialState(LifeGlanceData(birthDate = LocalDate.of(1974, 9, 14), chapters = listOf(Chapter("c", "The coast years", LocalDate.of(2020, 11, 8)))), today).chapters.single()
        assertEquals(listOf("AGES 46 TO 52", "Since November 2020", "6 years 1 month"), listOf(c.ages, c.dates, c.length))
    }

    private fun rows(day: Int, ahead: Int, behind: Int) = LifeRows(day, ahead, behind)

    @Test
    fun `beside the dial, Recently's extra rows go first and Recently itself last`() {
        assertEquals(
            listOf(3 to 5, 3 to 4, 3 to 3, 3 to 2, 2 to 2, 2 to 1, 1 to 1, 1 to 0),
            LifeRows.beside(rows(3, 3, 5)).map { it.comingUp to it.recently },
        )
        // Only what there is, each plan once.
        assertEquals(listOf(1 to 2, 1 to 1, 1 to 0), LifeRows.beside(rows(0, 1, 2)).map { it.comingUp to it.recently })
        // Nothing ahead: Recently is never given up.
        assertEquals(listOf(0 to 5, 0 to 4, 0 to 3, 0 to 2, 0 to 1), LifeRows.beside(rows(0, 0, 5)).map { it.comingUp to it.recently })
    }

    @Test
    fun `in one column On this day is cut to three before the others lose a row`() {
        assertEquals(
            listOf(
                rows(5, 3, 3), rows(5, 3, 2), rows(4, 3, 2), rows(3, 3, 2), rows(3, 2, 2), rows(3, 2, 1), rows(3, 1, 1), rows(3, 1, 0),
                rows(2, 1, 0), rows(1, 1, 0),
            ),
            LifeRows.column(rows(5, 3, 3)),
        )
        assertEquals(LifeRows.ON_THIS_DAY_MOST, LifeRows.column(rows(30, 3, 5)).first().onThisDay)
        assertEquals(listOf(rows(0, 0, 0)), LifeRows.column(rows(0, 0, 0)))
    }
}
