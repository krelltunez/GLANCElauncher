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

class LifeGeometryTest {
    private val today = LocalDate.of(2026, 12, 18)
    private val year = Ring.year(today)
    private fun chapter(id: String, start: String, end: String? = null) = LifeDialChapter(id, id, LocalDate.parse(start), end?.let { LocalDate.parse(it) }, Color.White)
    private fun mark(id: String, date: String, precision: LifeDialPrecision = LifeDialPrecision.DAY) = LifeDialMilestone(id, id, LocalDate.parse(date), precision, Color.White)

    @Test
    fun `January is at the top and the year goes round once, leap or not`() {
        for (y in listOf(2026, 2028)) {
            val ring = Ring.year(LocalDate.of(y, 5, 5))
            assertEquals(0f, ring.dayStart(LocalDate.of(y, 1, 1)))
            assertEquals(1440f, ring.dayStart(LocalDate.of(y + 1, 1, 1)))
            assertEquals(1440f, LifeGeometry.monthSpan(ring, YearMonth.of(y, 12)).second)
            // July 1 is at the foot of the dial, within a couple of days.
            assertEquals(720f, ring.dayStart(LocalDate.of(y, 7, 1)), 8f)
        }
        assertEquals(0f, year.dayStart(LocalDate.of(2020, 5, 1)))
    }

    @Test
    fun `twelve month ticks and the weeks between, none on top of another`() {
        val ticks = LifeGeometry.ticks(year)
        assertEquals(12, ticks.count { it.major })
        assertEquals(48, ticks.size)
        assertEquals(ticks.size, ticks.map { it.at }.toSet().size)
    }

    @Test
    fun `a chapter is solid to today, then dashed if nobody has ended it`() {
        val open = LifeGeometry.bands(listOf(chapter("coast", "2020-11-08")), year, today).single()
        assertEquals(0f, open.start)
        assertEquals(year.dayStart(today.plusDays(1)), open.livedUntil)
        assertEquals(1440f, open.end)
        assertTrue(open.openEnd && open.lived && open.ahead)

        val planned = LifeGeometry.bands(listOf(chapter("classes", "2026-12-01", "2026-12-28")), year, today).single()
        assertTrue(planned.lived && planned.ahead)
        assertFalse(planned.openEnd)

        val over = LifeGeometry.bands(listOf(chapter("kitchen", "2026-05-02", "2026-08-22")), year, today).single()
        assertTrue(over.lived)
        assertFalse(over.ahead)
        // It runs through its last day.
        assertEquals(year.dayStart(LocalDate.of(2026, 8, 23)), over.end)
    }

    @Test
    fun `chapters of other years are left out, and one not begun has nothing lived`() {
        val bands = LifeGeometry.bands(listOf(chapter("school", "1996-09-01", "1999-12-15"), chapter("later", "2027-01-01"), chapter("soon", "2026-12-24"), chapter("backwards", "2026-06-01", "2026-05-01")), year, today)
        assertEquals(listOf("soon"), bands.map { it.chapter.id })
        assertFalse(bands.single().lived)
    }

    @Test
    fun `chapters running together stack outward by when they began, all one depth`() {
        val bands = LifeGeometry.bands(
            listOf(chapter("kitchen", "2026-05-02", "2026-08-22"), chapter("coast", "2020-11-08"), chapter("cello", "2025-09-09"), chapter("after", "2026-09-01", "2026-10-01")),
            year, today,
        ).associateBy { it.chapter.id }
        assertEquals(listOf(0, 1, 2, 2), listOf("coast", "cello", "kitchen", "after").map { bands.getValue(it).lane })
        assertEquals(1, bands.values.map { it.rOuter - it.rInner }.map { Math.round(it * 100) }.toSet().size)
        assertTrue(bands.getValue("coast").rOuter < bands.getValue("cello").rInner)
        assertEquals(DialGeometry.R_EDGE, bands.getValue("kitchen").rOuter)
        assertTrue(bands.getValue("coast").rInner >= LifeGeometry.R_CHAPTER_ROOT)
    }

    @Test
    fun `however many chapters, they stay on their track`() {
        val many = (1..9).map { chapter("c$it", "2020-01-0$it") }
        val bands = LifeGeometry.bands(many, year, today)
        assertEquals(9, bands.map { it.lane }.toSet().size)
        assertTrue(bands.minOf { it.rInner } >= LifeGeometry.R_CHAPTER_ROOT - 0.01f)
        assertTrue(bands.all { it.rOuter > it.rInner })
    }

    @Test
    fun `the last milestone to pass is the one picked out`() {
        val ms = listOf(mark("may", "2026-05-02"), mark("nov", "2026-11-29"), mark("today", "2026-12-18"), mark("next", "2026-12-27"), mark("lastYear", "2025-12-30"))
        assertEquals("nov", LifeGeometry.latest(year, ms, today)?.id)
        assertEquals(listOf("may", "nov", "today", "next"), LifeGeometry.on(year, ms).map { it.id })
        assertNull(LifeGeometry.latest(year, emptyList(), today))
    }

    @Test
    fun `a touch finds the nearest mark, a dot lying on a month's arc, and the band under it`() {
        val ms = listOf(mark("may", "2026-05-15", LifeDialPrecision.MONTH), mark("dot", "2026-05-20"), mark("nov", "2026-11-29"))
        fun at(r: Float, unit: Float, reach: Float = 20f): String? {
            val (x, y) = DialGeometry.point(500f, 500f, r, unit)
            return LifeGeometry.milestoneAt(ms, year, 500f, 500f, 1f, x, y, reach)?.id
        }
        assertEquals("nov", at(430f, year.dayMid(LocalDate.of(2026, 11, 27))))
        assertEquals("dot", at(424f, year.dayMid(LocalDate.of(2026, 5, 19))))
        assertEquals("may", at(424f, year.dayMid(LocalDate.of(2026, 5, 4))))
        assertNull(at(300f, year.dayMid(LocalDate.of(2026, 11, 29))))

        val bands = LifeGeometry.bands(listOf(chapter("coast", "2020-11-08"), chapter("cello", "2025-09-09")), year, today)
        fun band(r: Float): String? = DialGeometry.point(500f, 500f, r, 300f).let { (x, y) -> LifeGeometry.chapterAt(bands, 500f, 500f, 1f, x, y)?.id }
        assertEquals("cello", band(370f))
        assertEquals("coast", band(330f))
        assertNull(band(250f))
    }

    // A chapter's own ring.

    private fun of(start: String, end: String? = null) = Ring.of(chapter("it", start, end), today)

    @Test
    fun `back from the year goes to the latest chapter, then older, and round by way of those to come`() {
        val cs = listOf(
            chapter("school", "1996-09-01", "1999-12-15"), chapter("coast", "2020-11-08"), chapter("cello", "2025-09-09"),
            chapter("trip", "2027-03-01", "2027-04-01"), chapter("later", "2028-01-01"), chapter("backwards", "2026-06-01", "2026-05-01"),
        )
        assertEquals(listOf("cello", "coast", "school", "later", "trip"), LifeGeometry.order(cs, today).map { it.id })
        assertEquals("cello", LifeGeometry.step(cs, today, null, 1))
        assertEquals("trip", LifeGeometry.step(cs, today, null, -1))
        assertEquals(null, LifeGeometry.step(cs, today, "cello", -1))
        assertEquals(null, LifeGeometry.step(cs, today, "trip", 1))
        // One that has gone counts as the year, and with none there is only the year.
        assertEquals("cello", LifeGeometry.step(cs, today, "deleted", 1))
        assertEquals(null, LifeGeometry.step(emptyList(), today, null, 1))
    }

    @Test
    fun `a chapter that is over fills the ring, first day to last, and today is not on it`() {
        val ring = of("1996-09-01", "1999-12-15")
        assertEquals(0f, ring.dayStart(LocalDate.of(1996, 9, 1)))
        assertEquals(1440f, ring.dayStart(LocalDate.of(1999, 12, 16)))
        assertFalse(today in ring)
        assertNull(LifeGeometry.latest(ring, listOf(mark("thesis", "1999-12-01")), today))
        // One day is a ring too.
        assertEquals(1, of("2026-05-02", "2026-05-02").days)
    }

    @Test
    fun `an ongoing chapter leaves today at eleven o'clock, and one with its end set runs to that`() {
        for (start in listOf("1986-01-01", "2020-11-08", "2026-06-01")) assertEquals(1320f, of(start).dayStart(today.plusDays(1)), 8f)
        // One begun today has a month to fill, and one not begun has no needle.
        val fresh = of("2026-12-18")
        assertEquals(28, fresh.days)
        assertTrue(today in fresh)
        assertFalse(today in of("2027-03-01"))
        assertEquals(LocalDate.of(2027, 3, 13), of("2024-12-18", "2027-03-12").end)
    }

    @Test
    fun `from a day to a lifetime, the ring has names it can hold, and none meet`() {
        for (days in listOf(1, 2, 5, 10, 11, 20, 21, 30, 35, 36, 45, 60, 92, 200, 365, 366, 460, 461, 900, 1170, 1171, 2400, 2401, 4000, 5200, 9000, 10500, 20000, 30000)) {
            for (from in listOf("1960-01-01", "1961-02-27", "1963-07-14", "1962-12-31")) {
                val start = LocalDate.parse(from)
                val ring = of(from, start.plusDays(days - 1L).toString())
                assertEquals(days, ring.days)
                val labels = LifeGeometry.labels(ring)
                assertTrue(labels.size in 1..16, "$days days from $from: ${labels.size} names")
                if (labels.size > 1) {
                    val gaps = labels.zipWithNext { a, b -> b.at - a.at } + (labels.first().at + 1440f - labels.last().at)
                    assertTrue(gaps.min() >= 45f, "$days days from $from: ${gaps.min()} apart")
                }
                assertTrue(labels.all { it.at in 0f..1440f })
                val ticks = LifeGeometry.ticks(ring)
                assertTrue(ticks.size in 1..90 && ticks.any { it.major }, "$days days from $from: ${ticks.size} ticks")
                assertEquals(ticks.size, ticks.map { it.at }.toSet().size)
            }
        }
    }

    @Test
    fun `a ring counts in days, months or years by how long it is, and January has the year's number`() {
        fun names(ring: Ring) = LifeGeometry.labels(ring).map { if (it.unit == LifeGeometry.LabelUnit.YEAR) "${it.date.year}" else if (it.unit == LifeGeometry.LabelUnit.MONTH) it.date.month.name.take(3) else "${it.date.dayOfMonth}" }
        assertEquals(listOf("2", "3", "4", "5"), names(of("2026-05-02", "2026-05-05")))
        assertEquals(listOf("NOV", "DEC", "2026", "FEB"), names(of("2025-11-03", "2026-02-27")))
        assertEquals(listOf("2024", "APR", "JUL", "OCT", "2025", "APR", "JUL", "OCT"), names(of("2023-12-20", "2025-12-01")))
        assertEquals(listOf("2021", "2022", "2023", "2024", "2025", "2026", "2027", "2028"), names(of("2020-05-01", "2028-06-01")))
        assertEquals(listOf("1990", "2000", "2010", "2020"), names(of("1951-05-01", "2028-06-01")).takeLast(4))
        // The year's own ring keeps its twelve months.
        assertEquals("JAN", names(year).first())
        assertEquals(12, names(year).size)
    }

    @Test
    fun `in its own view a chapter has the outer lane, and the others run quietly inside`() {
        val coast = chapter("coast", "2020-11-08")
        val cs = listOf(coast, chapter("cello", "2025-09-09"), chapter("kitchen", "2026-05-02", "2026-08-22"), chapter("school", "1996-09-01", "1999-12-15"))
        val bands = LifeGeometry.bands(cs, Ring.of(coast, today), today)
        assertEquals(listOf("coast", "cello", "kitchen"), bands.map { it.chapter.id })
        val (own, others) = bands.partition { !it.quiet }
        assertEquals("coast", own.single().chapter.id)
        assertEquals(DialGeometry.R_EDGE, own.single().rOuter)
        assertEquals(0f, own.single().start)
        assertTrue(own.single().openEnd && own.single().ahead)
        assertTrue(others.all { it.rOuter < own.single().rInner && it.rInner >= LifeGeometry.R_CHAPTER_ROOT })
        // However many there are.
        val many = LifeGeometry.bands((1..12).map { chapter("c$it", "2021-01-${10 + it}") } + coast, Ring.of(coast, today), today)
        assertTrue(many.all { it.rOuter > it.rInner && it.rInner >= LifeGeometry.R_CHAPTER_ROOT - 0.01f })
    }

    @Test
    fun `a month is an arc until it is too short to see as one, and a year is on a ring that has years`() {
        val month = mark("roof", "2024-05-15", LifeDialPrecision.MONTH)
        val whole = mark("sabbatical", "2024-01-01", LifeDialPrecision.YEAR)
        val short = of("2024-04-01", "2024-09-30")
        val long = of("2020-11-08", "2026-11-07")
        assertEquals(listOf("roof"), LifeGeometry.on(short, listOf(whole, month)).map { it.id })
        assertEquals(listOf("roof", "sabbatical"), LifeGeometry.on(long, listOf(whole, month)).map { it.id })
        assertTrue(LifeGeometry.arcOf(short, month) != null && LifeGeometry.arcOf(long, whole) != null)
        assertNull(LifeGeometry.arcOf(long, month))
        assertEquals(long.dayMid(LocalDate.of(2024, 5, 15)), LifeGeometry.dotAt(long, month))
        assertEquals(emptyList(), LifeGeometry.on(Ring.year(LocalDate.of(2024, 2, 2)), listOf(whole)))
        // Either is found by a touch where it is drawn.
        fun at(ring: Ring, unit: Float) = DialGeometry.point(500f, 500f, 424f, unit).let { (x, y) -> LifeGeometry.milestoneAt(listOf(whole, month), ring, 500f, 500f, 1f, x, y, 20f)?.id }
        assertEquals("roof", at(long, long.dayMid(LocalDate.of(2024, 5, 15))))
        assertEquals("sabbatical", at(long, long.dayMid(LocalDate.of(2024, 10, 20))))
    }

    @Test
    fun `a title shrinks only for a word too wide, and only so far`() {
        assertEquals(1f, LifeGeometry.titleScale(100, 100))
        assertEquals(0.784f, LifeGeometry.titleScale(125, 100), 0.001f)
        assertEquals(0.5f, LifeGeometry.titleScale(900, 100))
    }
}
