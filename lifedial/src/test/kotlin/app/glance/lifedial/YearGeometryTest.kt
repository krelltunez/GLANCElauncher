package app.glance.lifedial

import androidx.compose.ui.graphics.Color
import app.glance.daydial.DialGeometry
import java.time.LocalDate
import java.time.YearMonth
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class YearGeometryTest {
    private val today = LocalDate.of(2026, 12, 18)
    private fun chapter(id: String, start: String, end: String? = null) = LifeDialChapter(id, id, LocalDate.parse(start), end?.let { LocalDate.parse(it) }, Color.White)
    private fun mark(id: String, date: String, month: Boolean = false) = LifeDialMilestone(id, id, LocalDate.parse(date), month, Color.White)

    @Test
    fun `January is at the top and the year goes round once, leap or not`() {
        for (year in listOf(2026, 2028)) {
            assertEquals(0f, YearGeometry.dayStart(LocalDate.of(year, 1, 1), year))
            assertEquals(1440f, YearGeometry.dayStart(LocalDate.of(year + 1, 1, 1), year))
            assertEquals(1440f, YearGeometry.monthSpan(YearMonth.of(year, 12)).second)
            // July 1 is at the foot of the dial, within a couple of days.
            assertEquals(720f, YearGeometry.dayStart(LocalDate.of(year, 7, 1), year), 8f)
        }
        assertEquals(0f, YearGeometry.dayStart(LocalDate.of(2020, 5, 1), 2026))
    }

    @Test
    fun `twelve month ticks and the weeks between, none on top of another`() {
        val ticks = YearGeometry.ticks(2026)
        assertEquals(12, ticks.count { it.month })
        assertEquals(ticks.size, ticks.map { it.at }.toSet().size)
    }

    @Test
    fun `a chapter is solid to today, then dashed if nobody has ended it`() {
        val open = YearGeometry.bands(listOf(chapter("coast", "2020-11-08")), today).single()
        assertEquals(0f, open.start)
        assertEquals(YearGeometry.dayStart(today.plusDays(1), 2026), open.livedUntil)
        assertEquals(1440f, open.end)
        assertTrue(open.openEnd && open.lived && open.ahead)

        val planned = YearGeometry.bands(listOf(chapter("classes", "2026-12-01", "2026-12-28")), today).single()
        assertTrue(planned.lived && planned.ahead)
        assertFalse(planned.openEnd)

        val over = YearGeometry.bands(listOf(chapter("kitchen", "2026-05-02", "2026-08-22")), today).single()
        assertTrue(over.lived)
        assertFalse(over.ahead)
        // It runs through its last day.
        assertEquals(YearGeometry.dayStart(LocalDate.of(2026, 8, 23), 2026), over.end)
    }

    @Test
    fun `chapters of other years are left out, and one not begun has nothing lived`() {
        val bands = YearGeometry.bands(listOf(chapter("school", "1996-09-01", "1999-12-15"), chapter("later", "2027-01-01"), chapter("soon", "2026-12-24"), chapter("backwards", "2026-06-01", "2026-05-01")), today)
        assertEquals(listOf("soon"), bands.map { it.chapter.id })
        assertFalse(bands.single().lived)
    }

    @Test
    fun `chapters running together stack outward by when they began, all one depth`() {
        val bands = YearGeometry.bands(
            listOf(chapter("kitchen", "2026-05-02", "2026-08-22"), chapter("coast", "2020-11-08"), chapter("cello", "2025-09-09"), chapter("after", "2026-09-01", "2026-10-01")),
            today,
        ).associateBy { it.chapter.id }
        assertEquals(listOf(0, 1, 2, 2), listOf("coast", "cello", "kitchen", "after").map { bands.getValue(it).lane })
        assertEquals(1, bands.values.map { it.rOuter - it.rInner }.map { Math.round(it * 100) }.toSet().size)
        assertTrue(bands.getValue("coast").rOuter < bands.getValue("cello").rInner)
        assertEquals(DialGeometry.R_EDGE, bands.getValue("kitchen").rOuter)
        assertTrue(bands.getValue("coast").rInner >= YearGeometry.R_CHAPTER_ROOT)
    }

    @Test
    fun `however many chapters, they stay on their track`() {
        val many = (1..9).map { chapter("c$it", "2020-01-0$it") }
        val bands = YearGeometry.bands(many, today)
        assertEquals(9, bands.map { it.lane }.toSet().size)
        assertTrue(bands.minOf { it.rInner } >= YearGeometry.R_CHAPTER_ROOT - 0.01f)
        assertTrue(bands.all { it.rOuter > it.rInner })
    }

    @Test
    fun `the last milestone to pass is the one picked out`() {
        val ms = listOf(mark("may", "2026-05-02"), mark("nov", "2026-11-29"), mark("today", "2026-12-18"), mark("next", "2026-12-27"), mark("lastYear", "2025-12-30"))
        assertEquals("nov", YearGeometry.latest(ms, today)?.id)
        assertEquals(listOf("may", "nov", "today", "next"), YearGeometry.ofYear(ms, today).map { it.id })
        assertNull(YearGeometry.latest(emptyList(), today))
    }

    @Test
    fun `a touch finds the nearest mark, a dot lying on a month's arc, and the band under it`() {
        val ms = listOf(mark("may", "2026-05-15", month = true), mark("dot", "2026-05-20"), mark("nov", "2026-11-29"))
        fun at(r: Float, unit: Float, reach: Float = 20f): String? {
            val (x, y) = DialGeometry.point(500f, 500f, r, unit)
            return YearGeometry.milestoneAt(ms, today, 500f, 500f, 1f, x, y, reach)?.id
        }
        assertEquals("nov", at(430f, YearGeometry.dayMid(LocalDate.of(2026, 11, 27))))
        assertEquals("dot", at(424f, YearGeometry.dayMid(LocalDate.of(2026, 5, 19))))
        assertEquals("may", at(424f, YearGeometry.dayMid(LocalDate.of(2026, 5, 4))))
        assertNull(at(300f, YearGeometry.dayMid(LocalDate.of(2026, 11, 29))))

        val bands = YearGeometry.bands(listOf(chapter("coast", "2020-11-08"), chapter("cello", "2025-09-09")), today)
        fun band(r: Float): String? = DialGeometry.point(500f, 500f, r, 300f).let { (x, y) -> YearGeometry.chapterAt(bands, 500f, 500f, 1f, x, y)?.id }
        assertEquals("cello", band(370f))
        assertEquals("coast", band(330f))
        assertNull(band(250f))
    }
}
