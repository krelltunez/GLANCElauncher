package app.glance.lifedial

import app.glance.daydial.DialGeometry
import app.glance.daydial.LaneInput
import app.glance.daydial.MINUTES_PER_DAY
import app.glance.daydial.assignLanes
import java.time.LocalDate
import java.time.YearMonth
import java.time.temporal.ChronoUnit
import kotlin.math.hypot
import kotlin.math.min

/**
 * The year as a ring: January 1 at the top, clockwise. Positions are the Day Dial's own units,
 * 1440 to the turn, so its drawing and hit-testing helpers work on them as they are; a day of the
 * year is about four of them. Pure, so it is tested on the JVM.
 */
object YearGeometry {
    const val TURN = MINUTES_PER_DAY

    /** Where the milestones sit: the bezel, outside the chapters. */
    const val R_MILESTONE = DialGeometry.R_BEZEL
    /** Month names, a little inside the Day Dial's hour labels, since they are wider. */
    const val R_MONTH_LABEL = 466f
    /**
     * The chapters' track, and how deep one lane in it may be: a year of one chapter is a band, not
     * a disc. It starts further in than the Day Dial's blocks, which leave room for the weather.
     */
    const val R_CHAPTER_ROOT = 268f
    const val R_CHAPTER_EDGE = DialGeometry.R_EDGE
    const val MAX_LANE_DEPTH = 32f
    /** The gap at the turn of the year on a band that runs past it, each side. */
    const val YEAR_GAP = 3f

    /** Where [date]'s day begins; [year]'s own January 1 for a date before it, the full turn for one after. */
    fun dayStart(date: LocalDate, year: Int): Float = when {
        date.year < year -> 0f
        date.year > year -> TURN.toFloat()
        else -> (date.dayOfYear - 1) * TURN / date.lengthOfYear().toFloat()
    }

    /** The middle of [date]'s day, where its dot and the needle go, so that today's dot sits under the needle. */
    fun dayMid(date: LocalDate): Float = (date.dayOfYear - 0.5f) * TURN / date.lengthOfYear()

    /** A month's span on the ring. */
    fun monthSpan(month: YearMonth): Pair<Float, Float> =
        dayStart(month.atDay(1), month.year) to dayStart(month.atEndOfMonth().plusDays(1), month.year)

    data class Tick(val at: Float, val month: Boolean)

    /** A tick on the first of each month, and a fainter one on each week between. */
    fun ticks(year: Int): List<Tick> = (1..12).flatMap { m ->
        val first = LocalDate.of(year, m, 1)
        listOf(Tick(dayStart(first, year), true)) + listOf(8, 15, 22).map { Tick(dayStart(first.withDayOfMonth(it), year), false) }
    }

    /**
     * One chapter's band: [lived] up to and including today, then [ahead]. Either can be empty (its
     * ends equal). [openEnd] is an ongoing chapter, whose part ahead is a guess and drawn dashed.
     */
    data class Band(
        val chapter: LifeDialChapter,
        val lane: Int,
        val laneCount: Int,
        val start: Float,
        val livedUntil: Float,
        val end: Float,
        val openEnd: Boolean,
    ) {
        val lived: Boolean get() = livedUntil > start
        val ahead: Boolean get() = end > livedUntil
        val rOuter: Float get() = R_CHAPTER_EDGE - (laneCount - 1 - lane) * (depth(laneCount) + gap(laneCount))
        val rInner: Float get() = rOuter - depth(laneCount)

        fun contains(at: Float, r: Float, slack: Float): Boolean =
            at >= start && at < end && r >= rInner - slack && r <= rOuter + slack
    }

    private fun gap(lanes: Int): Float = min(DialGeometry.LANE_GAP, (R_CHAPTER_EDGE - R_CHAPTER_ROOT) / (lanes * 5f))
    private fun depth(lanes: Int): Float =
        min(MAX_LANE_DEPTH, (R_CHAPTER_EDGE - R_CHAPTER_ROOT - gap(lanes) * (lanes - 1)) / lanes)

    /**
     * The chapters that touch [today]'s year, in lanes by the Day Dial's packing over whole days.
     * Every lane has one depth all the way round, however few chapters a season has: a band that
     * changed width as another came and went would read as a change in the chapter.
     */
    fun bands(chapters: List<LifeDialChapter>, today: LocalDate): List<Band> {
        val year = today.year
        val jan1 = LocalDate.of(year, 1, 1)
        val dec31 = LocalDate.of(year, 12, 31)
        val shown = chapters
            .filter { !it.start.isAfter(dec31) && (it.end == null || !it.end.isBefore(jan1)) && (it.end == null || !it.end.isBefore(it.start)) }
            .sortedBy { it.start }
        // Packed by their whole lives, not this year's part, so a chapter begun earlier is further in.
        val slots = assignLanes(
            shown.mapIndexed { i, c ->
                val from = ChronoUnit.DAYS.between(jan1, c.start).toInt()
                val to = c.end?.let { ChronoUnit.DAYS.between(jan1, it).toInt() + 1 } ?: (Int.MAX_VALUE / 2)
                LaneInput(i, from, to)
            },
        )
        val lanes = (slots.maxOfOrNull { it.lane } ?: 0) + 1
        return shown.mapIndexed { i, c ->
            val start = dayStart(c.start, year)
            val end = c.end?.let { dayStart(it.plusDays(1), year) } ?: TURN.toFloat()
            val now = dayStart(today.plusDays(1), year)
            Band(c, slots[i].lane, lanes, start, now.coerceIn(start, end), end, openEnd = c.end == null)
        }
    }

    /** [milestones] of [today]'s year, and which of them is the last to have passed (drawn larger). */
    fun ofYear(milestones: List<LifeDialMilestone>, today: LocalDate): List<LifeDialMilestone> =
        milestones.filter { it.date.year == today.year }.sortedBy { it.date }

    fun latest(milestones: List<LifeDialMilestone>, today: LocalDate): LifeDialMilestone? =
        ofYear(milestones, today).lastOrNull { it.date.isBefore(today) }

    /**
     * The milestone under a touch at [x], [y] from a dial centred on [cx], [cy], within [reach] px.
     * A day's dot is measured to its centre, and a month's arc to its nearest point with a little
     * added, so a dot lying on an arc can still be touched. The nearest wins.
     */
    fun milestoneAt(milestones: List<LifeDialMilestone>, today: LocalDate, cx: Float, cy: Float, scale: Float, x: Float, y: Float, reach: Float): LifeDialMilestone? {
        val at = DialGeometry.minuteAt(cx, cy, x, y)
        return ofYear(milestones, today).map { m ->
            val nearest = if (m.wholeMonth) monthSpan(YearMonth.from(m.date)).let { (a, b) -> at.coerceIn(a, b) } else dayMid(m.date)
            val (px, py) = DialGeometry.point(cx, cy, R_MILESTONE * scale, nearest)
            m to hypot(px - x, py - y) + if (m.wholeMonth) reach / 2 else 0f
        }.filter { it.second <= reach }.minByOrNull { it.second }?.first
    }

    /** The chapter whose band is under a touch. */
    fun chapterAt(bands: List<Band>, cx: Float, cy: Float, scale: Float, x: Float, y: Float): LifeDialChapter? {
        val r = DialGeometry.radiusAt(cx, cy, x, y) / scale
        val at = DialGeometry.minuteAt(cx, cy, x, y)
        return (bands.firstOrNull { it.contains(at, r, 0f) } ?: bands.firstOrNull { it.contains(at, r, 8f) })?.chapter
    }
}
