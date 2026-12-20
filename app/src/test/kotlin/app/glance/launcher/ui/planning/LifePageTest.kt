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
            listOf(Triple("day", "December 1, 2026", "19 days ago"), Triple("month", "May 2026", "7 months ago")),
            state.milestones.map { Triple(it.id, it.dateText, it.distance) },
        )
    }
}
