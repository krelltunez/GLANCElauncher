package app.glance.lifedial

import app.glance.daydial.DialGeometry
import app.glance.daydial.LaneInput
import app.glance.daydial.MINUTES_PER_DAY
import app.glance.daydial.assignLanes
import java.time.LocalDate
import java.time.YearMonth
import java.time.temporal.ChronoUnit
import kotlin.math.ceil
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min

/**
 * The days the ring goes round: [start] at the top, clockwise to the day before [end]. This year,
 * or the whole of one [chapter]. Positions are the Day Dial's own units, 1440 to the turn, so its
 * drawing and hit-testing helpers work on them as they are; a day of the year is about four of them.
 */
data class Ring(val start: LocalDate, val end: LocalDate, val chapter: LifeDialChapter? = null) {
    val days: Int = ChronoUnit.DAYS.between(start, end).toInt()

    operator fun contains(date: LocalDate): Boolean = !date.isBefore(start) && date.isBefore(end)

    /** Where [date]'s day begins; the top for a date before the ring, the full turn for one after. */
    fun dayStart(date: LocalDate): Float =
        ChronoUnit.DAYS.between(start, date).coerceIn(0L, days.toLong()) * LifeGeometry.TURN / days.toFloat()

    /** The middle of [date]'s day, where its dot and the needle go, so that today's dot sits under the needle. */
    fun dayMid(date: LocalDate): Float = (ChronoUnit.DAYS.between(start, date) + 0.5f) * LifeGeometry.TURN / days

    companion object {
        fun year(today: LocalDate): Ring = LocalDate.of(today.year, 1, 1).let { Ring(it, it.plusYears(1)) }

        /**
         * A chapter from its first day to its last. One nobody has ended runs a little past today,
         * which then stands at about eleven o'clock: ended there, the start and the needle would
         * meet at the top and it would look complete.
         */
        fun of(chapter: LifeDialChapter, today: LocalDate): Ring {
            val end = chapter.end?.plusDays(1) ?: run {
                val lived = max(0L, ChronoUnit.DAYS.between(chapter.start, today) + 1)
                chapter.start.plusDays(max(LEAST_OPEN_DAYS, ceil(lived * 12 / 11.0).toLong()))
            }
            return Ring(chapter.start, end, chapter)
        }

        /** An ongoing chapter's ring is never shorter: one begun this week has yet to fill it. */
        private const val LEAST_OPEN_DAYS = 28L
    }
}

/** What goes where on a [Ring]. Pure, so it is tested on the JVM. */
object LifeGeometry {
    const val TURN = MINUTES_PER_DAY

    /**
     * How much of its usual size the hub's title takes so that its [widest] word fits in [room], with
     * a hair over for rounding. Never under half: past that a word is cut after all.
     */
    fun titleScale(widest: Int, room: Int): Float = if (widest <= room) 1f else (room * 0.98f / widest).coerceAtLeast(0.5f)

    /** Where the milestones sit: the bezel, outside the chapters. */
    const val R_MILESTONE = DialGeometry.R_BEZEL
    /** Month names, a little inside the Day Dial's hour labels, since they are wider. */
    const val R_LABEL = 466f
    /**
     * The chapters' track, and how deep one lane in it may be: a year of one chapter is a band, not
     * a disc. It starts further in than the Day Dial's blocks, which leave room for the weather.
     */
    const val R_CHAPTER_ROOT = 268f
    const val R_CHAPTER_EDGE = DialGeometry.R_EDGE
    const val MAX_LANE_DEPTH = 32f
    /** In a chapter's own view, how deep a lane the others get, inside it. */
    const val QUIET_LANE_DEPTH = 22f
    private const val QUIET_EDGE = R_CHAPTER_EDGE - MAX_LANE_DEPTH - 12f
    /** The gap at the top on a band that runs past it, each side. A chapter's is wider: there the ring ends. */
    const val YEAR_GAP = 3f
    const val CHAPTER_GAP = 7f

    // region stepping

    private fun real(c: LifeDialChapter): Boolean = c.end == null || !c.end.isBefore(c.start)

    /**
     * The chapters in the order the back arrow meets them: the one begun last first, then further
     * and further back. One not begun yet comes after the oldest, the furthest ahead first, so that
     * forward from the year is the next to come.
     */
    fun order(chapters: List<LifeDialChapter>, today: LocalDate): List<LifeDialChapter> {
        val (ahead, begun) = chapters.filter(::real).sortedWith(compareByDescending<LifeDialChapter> { it.start }.thenBy { it.title }.thenBy { it.id })
            .partition { it.start.isAfter(today) }
        return begun + ahead
    }

    /** The view [by] steps back in time from [from], going round through the year, which is null. */
    fun step(chapters: List<LifeDialChapter>, today: LocalDate, from: String?, by: Int): String? {
        val views = listOf<String?>(null) + order(chapters, today).map { it.id }
        return views[(views.indexOf(from).coerceAtLeast(0) + by).mod(views.size)]
    }

    // endregion

    // region the scale

    /** A month's span on the ring, as far as the ring has it. */
    fun monthSpan(ring: Ring, month: YearMonth): Pair<Float, Float> =
        ring.dayStart(month.atDay(1)) to ring.dayStart(month.atEndOfMonth().plusDays(1))

    data class Tick(val at: Float, val major: Boolean)
    enum class LabelUnit { DAY, MONTH, YEAR }
    /** [date]'s day, month or year, written at [at]; a [bright] one is a landmark among the rest. */
    data class Label(val at: Float, val date: LocalDate, val unit: LabelUnit, val bright: Boolean)

    /** How finely a ring is divided, by how long it goes round. */
    private enum class Scale { DAYS, WEEKS, MONTHS, YEARS }

    private fun scaleOf(ring: Ring): Scale = when {
        ring.chapter == null -> Scale.WEEKS
        ring.days <= 35 -> Scale.DAYS
        ring.days <= 460 -> Scale.WEEKS
        ring.days <= 2_400 -> Scale.MONTHS
        else -> Scale.YEARS
    }

    private fun dayStep(ring: Ring): Int = if (ring.days <= 10) 1 else if (ring.days <= 20) 2 else 7
    private fun monthStep(ring: Ring): Int = if (ring.days <= 1_170) 3 else 6
    private fun yearStep(ring: Ring): Int = when (ring.days / 365) {
        in 0..13 -> 1
        in 14..26 -> 2
        in 27..65 -> 5
        else -> 10
    }

    /** The first of every month the ring has. */
    private fun firsts(ring: Ring): List<LocalDate> =
        generateSequence(ring.start.withDayOfMonth(1)) { it.plusMonths(1) }.takeWhile { it.isBefore(ring.end) }.filter { it in ring }.toList()

    /** Every month the ring touches, whole or not. */
    private fun months(ring: Ring): List<YearMonth> =
        generateSequence(YearMonth.from(ring.start)) { it.plusMonths(1) }.takeWhile { it.atDay(1).isBefore(ring.end) }.toList()

    /**
     * Days, weeks, months or years, whichever the ring is long enough to count, with a longer tick
     * on each that a label names. On the year that is the first of each month, and a fainter one
     * on each week between.
     */
    fun ticks(ring: Ring): List<Tick> {
        fun tick(date: LocalDate, major: Boolean) = Tick(ring.dayStart(date), major)
        return when (scaleOf(ring)) {
            Scale.DAYS -> (0 until ring.days).map { tick(ring.start.plusDays(it.toLong()), it % dayStep(ring) == 0) }
            Scale.WEEKS -> months(ring).flatMap { m -> listOf(1, 8, 15, 22).map { m.atDay(it) } }.filter { it in ring }.map { tick(it, it.dayOfMonth == 1) }
            Scale.MONTHS -> firsts(ring).filter { monthStep(ring) == 3 || it.monthValue % 3 == 1 }.map { tick(it, (it.monthValue - 1) % monthStep(ring) == 0) }
            Scale.YEARS -> firsts(ring).filter { it.monthValue == 1 || (yearStep(ring) == 1 && it.monthValue % 3 == 1) }
                .map { tick(it, it.monthValue == 1 && it.year % yearStep(ring) == 0) }
        }
    }

    /**
     * The names round the ring. Where every month has one it sits over the middle of the month; a
     * day's is over the day, and one that stands for several months or years is at its tick. In a
     * chapter January has the year's number, since the ring may have more than one.
     */
    fun labels(ring: Ring): List<Label> {
        val labels = when (scaleOf(ring)) {
            Scale.DAYS -> (0 until ring.days step dayStep(ring)).map { ring.start.plusDays(it.toLong()) }.map { Label(ring.dayMid(it), it, LabelUnit.DAY, true) }
            Scale.WEEKS -> months(ring).mapNotNull { m ->
                val (from, to) = monthSpan(ring, m)
                val year = ring.chapter != null && m.monthValue == 1
                Label((from + to) / 2f, m.atDay(1), if (year) LabelUnit.YEAR else LabelUnit.MONTH, if (ring.chapter == null) m.monthValue % 3 == 1 else year)
                    .takeIf { to - from >= LEAST_MONTH }
            }
            Scale.MONTHS -> firsts(ring).filter { (it.monthValue - 1) % monthStep(ring) == 0 }
                .map { Label(ring.dayStart(it), it, if (it.monthValue == 1) LabelUnit.YEAR else LabelUnit.MONTH, it.monthValue == 1) }
            Scale.YEARS -> firsts(ring).filter { it.monthValue == 1 && it.year % yearStep(ring) == 0 }.map { Label(ring.dayStart(it), it, LabelUnit.YEAR, true) }
        }
        // Evenly spaced otherwise, the last can still come round onto the first.
        val meet = labels.size > 1 && labels.first().at + TURN - labels.last().at < LEAST_APART
        return if (meet) labels.dropLast(1) else labels
    }

    /** The least of a month the ring must have for its name, and the least between two names. */
    private const val LEAST_MONTH = 40f
    private const val LEAST_APART = 50f

    // endregion

    // region chapters

    /**
     * One chapter's band: [lived] up to and including today, then [ahead]. Either can be empty (its
     * ends equal). [openEnd] is an ongoing chapter, whose part ahead is a guess and drawn dashed.
     * [quiet] is one beside the chapter the ring is of.
     */
    data class Band(
        val chapter: LifeDialChapter,
        val lane: Int,
        val start: Float,
        val livedUntil: Float,
        val end: Float,
        val openEnd: Boolean,
        val rInner: Float,
        val rOuter: Float,
        val quiet: Boolean = false,
    ) {
        val lived: Boolean get() = livedUntil > start
        val ahead: Boolean get() = end > livedUntil

        fun contains(at: Float, r: Float, slack: Float): Boolean =
            at >= start && at < end && r >= rInner - slack && r <= rOuter + slack
    }

    /**
     * The chapters that touch the [ring], in lanes by the Day Dial's packing over whole days.
     * Every lane has one depth all the way round, however few chapters a season has: a band that
     * changed width as another came and went would read as a change in the chapter. The chapter the
     * ring is of has the outer lane to itself, and the rest are inside it.
     */
    fun bands(chapters: List<LifeDialChapter>, ring: Ring, today: LocalDate): List<Band> {
        val shown = chapters
            .filter { it.id != ring.chapter?.id && real(it) && it.start.isBefore(ring.end) && (it.end == null || !it.end.isBefore(ring.start)) }
            .sortedBy { it.start }
        // Packed by their whole lives, not this ring's part, so a chapter begun earlier is further in.
        val slots = assignLanes(
            shown.mapIndexed { i, c ->
                val from = ChronoUnit.DAYS.between(ring.start, c.start).toInt()
                val to = c.end?.let { ChronoUnit.DAYS.between(ring.start, it).toInt() + 1 } ?: (Int.MAX_VALUE / 2)
                LaneInput(i, from, to)
            },
        )
        val quiet = ring.chapter != null
        val edge = if (quiet) QUIET_EDGE else R_CHAPTER_EDGE
        val lanes = (slots.maxOfOrNull { it.lane } ?: 0) + 1
        val gap = min(DialGeometry.LANE_GAP, (edge - R_CHAPTER_ROOT) / (lanes * 5f))
        val depth = min(if (quiet) QUIET_LANE_DEPTH else MAX_LANE_DEPTH, (edge - R_CHAPTER_ROOT - gap * (lanes - 1)) / lanes)
        fun band(c: LifeDialChapter, lane: Int, rOuter: Float, rInner: Float, quiet: Boolean): Band {
            val start = ring.dayStart(c.start)
            val end = c.end?.let { ring.dayStart(it.plusDays(1)) } ?: TURN.toFloat()
            return Band(c, lane, start, ring.dayStart(today.plusDays(1)).coerceIn(start, end), end, openEnd = c.end == null, rInner, rOuter, quiet)
        }
        return listOfNotNull(ring.chapter?.let { band(it, lanes, R_CHAPTER_EDGE, R_CHAPTER_EDGE - MAX_LANE_DEPTH, quiet = false) }) +
            shown.mapIndexed { i, c ->
                val outer = edge - (lanes - 1 - slots[i].lane) * (depth + gap)
                band(c, slots[i].lane, outer, outer - depth, quiet)
            }
    }

    /** The chapter whose band is under a touch. */
    fun chapterAt(bands: List<Band>, cx: Float, cy: Float, scale: Float, x: Float, y: Float): LifeDialChapter? {
        val r = DialGeometry.radiusAt(cx, cy, x, y) / scale
        val at = DialGeometry.minuteAt(cx, cy, x, y)
        return (bands.firstOrNull { it.contains(at, r, 0f) } ?: bands.firstOrNull { it.contains(at, r, 8f) })?.chapter
    }

    // endregion

    // region milestones

    /**
     * Where a milestone is placed: its day, or the middle of the month or year that is all it gives.
     * The host dates a month by any day in it.
     */
    private fun middle(m: LifeDialMilestone): LocalDate = when (m.precision) {
        LifeDialPrecision.DAY -> m.date
        LifeDialPrecision.MONTH -> m.date.withDayOfMonth(15)
        LifeDialPrecision.YEAR -> LocalDate.of(m.date.year, 7, 1)
    }

    /**
     * The [milestones] on the [ring], in order. One known only by its year has no place on a ring
     * that a year would go most of the way round, so not on the year's.
     */
    fun on(ring: Ring, milestones: List<LifeDialMilestone>): List<LifeDialMilestone> =
        milestones.filter { middle(it) in ring && (it.precision != LifeDialPrecision.YEAR || ring.days >= 730) }.sortedBy { middle(it) }

    /** Of [milestones], the last to have passed, drawn larger. None on a ring that today is not on: there it is only the last. */
    fun latest(ring: Ring, milestones: List<LifeDialMilestone>, today: LocalDate): LifeDialMilestone? =
        if (today in ring) on(ring, milestones).lastOrNull { it.date.isBefore(today) } else null

    /** Where a milestone's dot goes. */
    fun dotAt(ring: Ring, m: LifeDialMilestone): Float = ring.dayMid(middle(m))

    /** The ends of the arc over a whole month or year, or null for a dot: a day's, or a stretch too short to see as one. */
    fun arcOf(ring: Ring, m: LifeDialMilestone): Pair<Float, Float>? {
        val (from, to) = when (m.precision) {
            LifeDialPrecision.DAY -> return null
            LifeDialPrecision.MONTH -> monthSpan(ring, YearMonth.from(m.date))
            LifeDialPrecision.YEAR -> LocalDate.of(m.date.year, 1, 1).let { ring.dayStart(it) to ring.dayStart(it.plusYears(1)) }
        }
        return if (to - from < LEAST_ARC) null else from + ARC_INSET to to - ARC_INSET
    }

    private const val ARC_INSET = 12f
    private const val LEAST_ARC = 44f

    /**
     * The milestone under a touch at [x], [y] from a dial centred on [cx], [cy], within [reach] px.
     * A dot is measured to its centre, and an arc to its nearest point with a little added, so a
     * dot lying on an arc can still be touched. The nearest wins.
     */
    fun milestoneAt(milestones: List<LifeDialMilestone>, ring: Ring, cx: Float, cy: Float, scale: Float, x: Float, y: Float, reach: Float): LifeDialMilestone? {
        val at = DialGeometry.minuteAt(cx, cy, x, y)
        return on(ring, milestones).map { m ->
            val arc = arcOf(ring, m)
            val nearest = arc?.let { (a, b) -> at.coerceIn(a - ARC_INSET, b + ARC_INSET) } ?: dotAt(ring, m)
            val (px, py) = DialGeometry.point(cx, cy, R_MILESTONE * scale, nearest)
            m to hypot(px - x, py - y) + if (arc != null) reach / 2 else 0f
        }.filter { it.second <= reach }.minByOrNull { it.second }?.first
    }

    // endregion
}
