package app.glance.lifedial

import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.SubcomposeLayout
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFontFamilyResolver
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.LineBreak
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.min
import androidx.compose.ui.unit.sp
import app.glance.daydial.DayDialTypography
import app.glance.daydial.DialColors
import app.glance.daydial.DialGeometry
import app.glance.daydial.drawFace
import app.glance.daydial.drawNow
import app.glance.daydial.sectorPath
import app.glance.daydial.strokeArc
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle as MonthStyle
import java.util.Locale
import kotlinx.coroutines.delay
import kotlin.math.PI
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * The Life Dial: this year as a ring, January at the top and clockwise, in the Day Dial's hand, or
 * one chapter ([chapterId]) from its first day to its last, with whatever ran beside it inside. The
 * hub's arrows step back through the chapters and round to the year again, and the host keeps
 * which is in view ([onView]; null is the year).
 * Chapters are bands (solid where lived, dashed ahead for one still running, faint ahead for one
 * with its end set), milestones are marks on the bezel (filled when past, hollow when ahead), the
 * needle is today, and the hub says where in a life this is. A touch on a milestone shows it in the
 * hub, as the Day Dial does a block, and a touch there opens it; after a few seconds, or a touch on
 * it again or on nothing, the hub goes back. It reads nothing and writes nothing: a milestone
 * opened, and a touch on a band or the hub's chapter, go to the host.
 */
@Composable
fun LifeDial(
    state: LifeDialState,
    modifier: Modifier = Modifier,
    typography: DayDialTypography = DayDialTypography(),
    chapterId: String? = null,
    onView: (chapterId: String?) -> Unit = {},
    onMilestoneOpen: (id: String) -> Unit = {},
    onChapterTap: (id: String) -> Unit = {},
) {
    val density = LocalDensity.current
    val locale = LocalConfiguration.current.locales[0] ?: Locale.getDefault()
    val measurer = rememberTextMeasurer()
    val italic by LocalFontFamilyResolver.current.resolve(typography.serif, FontWeight.Normal, FontStyle.Italic)
    val order = remember(state.chapters, state.today) { LifeGeometry.order(state.chapters, state.today) }
    // A chapter deleted while in view leaves the year.
    val chapter = order.firstOrNull { it.id == chapterId }
    val ring = remember(chapter, state.today) { chapter?.let { Ring.of(it, state.today) } ?: Ring.year(state.today) }
    val bands = remember(state.chapters, ring, state.today) { LifeGeometry.bands(state.chapters, ring, state.today) }
    val milestones = remember(state.milestones, ring) { LifeGeometry.on(ring, state.milestones) }
    val latest = remember(milestones, ring, state.today) { LifeGeometry.latest(ring, milestones, state.today) }
    val chapterTap by rememberUpdatedState(onChapterTap)
    var selectedId by remember(chapter?.id) { mutableStateOf<String?>(null) }
    // One that has gone from the ring, deleted or at the turn of the year, is no longer selected.
    val selected = milestones.firstOrNull { it.id == selectedId }
    LaunchedEffect(selectedId) {
        if (selectedId != null) {
            delay(SELECTION_MS)
            selectedId = null
        }
    }

    BoxWithConstraints(modifier, contentAlignment = Alignment.Center) {
        val side = min(maxWidth, maxHeight)
        val sidePx = with(density) { side.toPx() }
        val scale = sidePx / DialGeometry.BOX
        val description = remember(state, ring, bands, milestones) {
            (if (chapter == null) "The year ${state.today.year}. " else "The chapter ${chapter.title}. ") + listOfNotNull(
                bands.filter { it.chapter.id != chapter?.id }.takeIf { it.isNotEmpty() }?.joinToString(prefix = if (chapter == null) "Chapters: " else "Beside it: ") { it.chapter.title },
                milestones.takeIf { it.isNotEmpty() }?.let { if (it.size == 1) "1 milestone" else "${it.size} milestones" },
            ).joinToString(". ")
        }
        Canvas(
            Modifier
                .size(side)
                .semantics { contentDescription = description }
                .pointerInput(ring, bands, milestones, scale) {
                    detectTapGestures { pos ->
                        val c = size.width / 2f
                        val m = LifeGeometry.milestoneAt(milestones, ring, c, c, scale, pos.x, pos.y, reach = TOUCH_REACH.toPx())
                        if (m != null) {
                            selectedId = m.id.takeIf { it != selectedId }
                        } else {
                            selectedId = null
                            LifeGeometry.chapterAt(bands, c, c, scale, pos.x, pos.y)?.let { chapterTap(it.id) }
                        }
                    }
                },
        ) {
            val c = size.width / 2f
            drawFace(c, c, scale)
            drawTicks(c, scale, ring)
            drawLabels(c, scale, ring, locale, measurer, typography.sans)
            for (b in bands) drawBand(c, scale, b, ring, italic as? Typeface)
            // The longest first, so that a day is never under a month, nor a month under a year.
            for (m in milestones.sortedByDescending { it.precision }) drawMilestone(c, scale, m, ring, state, emphasised = m == latest, selected = m == selected)
            if (state.today in ring) {
                val now = ring.dayMid(state.today)
                drawNow(c, c, scale, now.roundToInt(), DialGeometry.degrees(now))
            }
        }
        // A phone's hub is a fixed space with little to spare: past this, larger text runs into the ring.
        val textScale = if (side.value >= MIN_FULL_HUB) density.fontScale else min(density.fontScale, MOST_SMALL_HUB_TEXT)
        CompositionLocalProvider(LocalDensity provides Density(density.density, textScale)) {
            if (selected != null) {
                // A disc, not the hub's whole height: the top and bottom of that are the ring's.
                MilestoneHub(selected, state.hub.openLabel, side.value, typography, Modifier.size(side * HUB_DISC).clip(CircleShape)) {
                    selectedId = null
                    onMilestoneOpen(selected.id)
                }
            } else {
                if (chapter != null) ChapterHub(chapter, state.hub.openLabel, side.value, typography, Modifier.size(side * HUB_DISC).clip(CircleShape)) { onChapterTap(chapter.id) }
                else Hub(state, side.value, typography, onChapterTap, Modifier.width(side * HUB_WIDTH).height(side))
                if (order.isNotEmpty()) {
                    fun to(by: Int) = onView(LifeGeometry.step(state.chapters, state.today, chapter?.id, by))
                    // Either side of the year's line, and in the same place whichever is in view.
                    val y = side * (hubLine(state.hub, side.value, textScale) - 0.5f)
                    HubArrow(back = true, "Earlier chapter", side.value, Modifier.offset(-side * ARROW_AT, y)) { to(1) }
                    HubArrow(back = false, "Later chapter", side.value, Modifier.offset(side * ARROW_AT, y)) { to(-1) }
                }
                if (chapter != null) ReturnPill("Back to ${state.today.year}", side.value, typography, Modifier.offset(y = side * RETURN_AT)) { onView(null) }
            }
        }
    }
}

/** How near a mark a touch may land and still find it: a 48 dp target. */
private val TOUCH_REACH = 24.dp
/** How long a touched milestone stays in the hub: time to read it and reach for it. */
private const val SELECTION_MS = 8_000L
/** The hub's share of the dial: inside the innermost chapter lane. */
private const val HUB_WIDTH = 0.48f
/** The disc a chapter or a milestone is drawn in, and is touched in: as wide as the innermost lane allows, so that its edge cuts no text. */
private const val HUB_DISC = 0.51f
/** The widest a title is on a phone, whose hub it nearly fills: the disc is narrower than its middle where a second line puts the first. */
private const val SMALL_TITLE_WIDTH = 0.39f
/** How far from the middle the hub's arrows are, as a share of the dial. */
private const val ARROW_AT = 0.2f
/** How far below the middle the way back to the year is, and how far above it a chapter's own lines may begin: where the ring leaves them width enough. */
private const val RETURN_AT = 0.198f
private const val CHAPTER_TOP = 0.215f

// region the ring

private fun DrawScope.drawTicks(c: Float, s: Float, ring: Ring) {
    for (t in LifeGeometry.ticks(ring)) {
        val (from, to) = if (t.major) 400f to 436f else 408f to 420f
        val (x1, y1) = DialGeometry.point(c, c, from * s, t.at)
        val (x2, y2) = DialGeometry.point(c, c, to * s, t.at)
        drawLine(DialColors.Ink, Offset(x1, y1), Offset(x2, y2), strokeWidth = max(1f, (if (t.major) 2.2f else 1f) * s), alpha = if (t.major) 0.4f else 0.12f)
    }
}

/**
 * The names of the months, or of whatever the ring is long enough to count. On the year the
 * quarters' first months are a shade brighter, as the Day Dial's cardinals; in a chapter the years are.
 */
private fun DrawScope.drawLabels(c: Float, s: Float, ring: Ring, locale: Locale, measurer: TextMeasurer, font: FontFamily) {
    val dayAndMonth by lazy { DateTimeFormatter.ofPattern(android.text.format.DateFormat.getBestDateTimePattern(locale, "MMMd"), locale) }
    for (l in LifeGeometry.labels(ring)) {
        val text = when (l.unit) {
            LifeGeometry.LabelUnit.DAY -> l.date.format(dayAndMonth)
            LifeGeometry.LabelUnit.MONTH -> l.date.month.getDisplayName(MonthStyle.SHORT, locale).trimEnd('.')
            LifeGeometry.LabelUnit.YEAR -> l.date.year.toString()
        }.uppercase(locale)
        val style = TextStyle(
            color = DialColors.Ink.copy(alpha = if (l.bright) 0.42f else 0.28f),
            fontSize = (20f * s / density / fontScale).sp, fontWeight = FontWeight.Medium, fontFamily = font, letterSpacing = 0.08.em,
        )
        val layout = measurer.measure(AnnotatedString(text), style)
        val (x, y) = DialGeometry.point(c, c, LifeGeometry.R_LABEL * s, l.at)
        drawText(layout, topLeft = Offset(x - layout.size.width / 2f, y - layout.size.height / 2f))
    }
}

private fun DrawScope.drawBand(c: Float, s: Float, b: LifeGeometry.Band, ring: Ring, face: Typeface?) {
    val color = DialGeometry.muteColor(b.chapter.color)
    val rIn = b.rInner * s
    val rOut = b.rOuter * s
    val own = b.chapter.id == ring.chapter?.id
    val shade = if (b.quiet) 0.55f else 1f
    // A gap at the top, so a band running all the way round still shows where the ring turns.
    val gap = if (ring.chapter == null) LifeGeometry.YEAR_GAP else LifeGeometry.CHAPTER_GAP
    val from = if (b.start <= 0f) gap else b.start
    val until = if (b.end >= LifeGeometry.TURN) LifeGeometry.TURN - gap else b.end
    val lived = b.livedUntil.coerceIn(from, max(from, until))
    if (lived > from) {
        drawPath(sectorPath(c, c, rIn, rOut, from, lived), color, alpha = 0.2f * shade)
        strokeArc(c, c, rOut, from, lived, color, 10f * s, 0.12f * shade)
        strokeArc(c, c, rOut, from, lived, color, 3f * s, 0.9f * shade)
        // The chapter the ring is of has its name in the hub.
        if (!own) face?.let { drawBandTitle(c, s, b, from, lived, it) }
    }
    if (until > lived) {
        if (b.openEnd && own) {
            // Past today a chapter's own ring thins out: how far it goes, nobody knows.
            var at = lived + 4f
            while (at < until) {
                strokeArc(c, c, rOut, at, min(at + 4f, until), color, 2.5f * s, 0.6f * (1f - (at - lived) / (until - lived)))
                at += 8f
            }
            drawPath(sectorPath(c, c, rIn, rOut, lived, until), color, alpha = 0.04f)
        } else if (b.openEnd) {
            // Not lived yet, and nobody has said it will be: the edge alone, dashed.
            val dash = PathEffect.dashPathEffect(floatArrayOf(9f * s, 9f * s))
            strokeArc(c, c, rOut, lived, until, color, 2.5f * s, 0.45f * shade, dash = dash)
            drawPath(sectorPath(c, c, rIn, rOut, lived, until), color, alpha = 0.04f * shade)
        } else {
            drawPath(sectorPath(c, c, rIn, rOut, lived, until), color, alpha = 0.09f * shade)
            strokeArc(c, c, rOut, lived, until, color, 2.5f * s, 0.4f * shade)
        }
    }
}

/**
 * A chapter's title along the middle of what has been lived of it, when it fits and would be large
 * enough to read; a short chapter or a crowded year goes without. In the lower half of the dial it
 * runs the other way round, so that it is never upside down.
 */
private fun DrawScope.drawBandTitle(c: Float, s: Float, b: LifeGeometry.Band, from: Float, until: Float, face: Typeface) {
    val depth = (b.rOuter - b.rInner) * s
    val textSize = depth * 0.62f
    if (textSize < MIN_TITLE.toPx() || b.chapter.title.isBlank()) return
    val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        typeface = face
        this.textSize = textSize
        color = DialColors.Ink.copy(alpha = if (b.quiet) 0.5f else 0.78f).toArgb()
        textAlign = Paint.Align.CENTER
    }
    val r = (b.rOuter + b.rInner) / 2f * s
    val arc = (until - from) / LifeGeometry.TURN * 2f * PI.toFloat() * r
    if (paint.measureText(b.chapter.title) > arc * 0.9f) return
    val middle = (from + until) / 2f
    val below = middle > LifeGeometry.TURN * 0.25f && middle < LifeGeometry.TURN * 0.75f
    val start = DialGeometry.degrees(from) - 90f
    val sweep = DialGeometry.degrees(until - from)
    val path = android.graphics.Path().apply {
        val box = RectF(c - r, c - r, c + r, c + r)
        if (below) addArc(box, start + sweep, -sweep) else addArc(box, start, sweep)
    }
    val lift = -(paint.ascent() + paint.descent()) / 2f
    drawContext.canvas.nativeCanvas.drawTextOnPath(b.chapter.title, path, 0f, lift, paint)
}

private val MIN_TITLE = 8.dp

private fun DrawScope.drawMilestone(c: Float, s: Float, m: LifeDialMilestone, ring: Ring, state: LifeDialState, emphasised: Boolean, selected: Boolean) {
    // Touched, it is in its full colour, as a Day Dial block is.
    val color = if (selected) m.color else DialGeometry.muteColor(m.color)
    val ahead = m.date.isAfter(state.today)
    val arc = LifeGeometry.arcOf(ring, m)
    if (arc != null) {
        strokeArc(c, c, LifeGeometry.R_MILESTONE * s, arc.first, arc.second, color, 9f * s, if (selected) 1f else if (ahead) 0.22f else 0.5f, StrokeCap.Round)
        return
    }
    val (x, y) = DialGeometry.point(c, c, LifeGeometry.R_MILESTONE * s, LifeGeometry.dotAt(ring, m))
    val at = Offset(x, y)
    if (selected) drawCircle(color, radius = 22f * s, center = at, alpha = 0.4f)
    else if (emphasised) drawCircle(color, radius = 17f * s, center = at, alpha = 0.25f)
    // The face behind each, so the ticks and an arc do not run through it.
    drawCircle(DialColors.Face, radius = 11f * s, center = at)
    if (ahead) drawCircle(color, radius = 7f * s, center = at, style = Stroke(2.5f * s))
    else drawCircle(color, radius = (if (emphasised) 10f else 7.5f) * s, center = at)
}

// endregion

// region the hub

/** The Day Dial's hub, quieter: the age, the year, today, a line, the chapter and what is left of the year. */
@Composable
private fun Hub(state: LifeDialState, side: Float, typography: DayDialTypography, onChapterTap: (String) -> Unit, modifier: Modifier) {
    val hub = state.hub
    fun size(share: Float, least: Float, most: Float) = (side * share).coerceIn(least, most).sp
    val full = side >= MIN_FULL_HUB
    val line = hubLine(hub, side, LocalDensity.current.fontScale)
    var titleLines by remember(hub.chapterTitle) { mutableIntStateOf(1) }
    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        Box(Modifier.weight(line).fillMaxWidth(), contentAlignment = Alignment.BottomCenter) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                if (hub.age != null) {
                    Text(
                        hub.age, color = DialColors.Ink.copy(alpha = 0.45f), fontSize = size(0.018f, 10f, 15f), letterSpacing = 0.3.em,
                        fontFamily = typography.sans, maxLines = 1, textAlign = TextAlign.Center,
                    )
                }
                Text(
                    state.today.year.toString(), color = DialColors.Ink, fontSize = size(0.125f, 40f, 96f), lineHeight = size(0.145f, 46f, 112f),
                    fontFamily = typography.serif, fontWeight = FontWeight.Medium, maxLines = 1,
                )
                if (hub.date != null) {
                    Text(
                        hub.date, color = DialColors.Ink.copy(alpha = 0.7f), fontSize = size(0.034f, 15f, 26f), lineHeight = dateLineHeight(side).sp,
                        fontFamily = typography.serif, maxLines = 1, textAlign = TextAlign.Center,
                    )
                }
                Spacer(Modifier.height((side * 0.018f).dp))
            }
        }
        Box(Modifier.width(96.dp).height(1.dp).background(DialColors.Ink.copy(alpha = 0.15f)))
        Box(Modifier.weight(1f - line).fillMaxWidth(), contentAlignment = Alignment.TopCenter) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Spacer(Modifier.height((side * 0.022f).dp))
                val title = hub.chapterTitle
                if (title != null) {
                    val tap = hub.chapterId?.let { id ->
                        Modifier.clickable(remember { MutableInteractionSource() }, indication = null, onClickLabel = "Open this chapter") { onChapterTap(id) }
                    } ?: Modifier
                    Column(tap, horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(
                            title, color = DialColors.Ink.copy(alpha = 0.88f), fontSize = size(0.036f, 16f, 28f), lineHeight = size(0.044f, 20f, 34f),
                            fontFamily = typography.serif, fontStyle = FontStyle.Italic, textAlign = TextAlign.Center, maxLines = 2, overflow = TextOverflow.Ellipsis,
                            onTextLayout = { titleLines = it.lineCount },
                        )
                        // Under a title of two lines, a phone's ring is already too near.
                        hub.chapterLength?.takeIf { full || titleLines == 1 }?.let { Quiet(it, size(0.021f, 12f, 17f), typography, 0.5f) }
                    }
                    Spacer(Modifier.height((side * 0.018f).dp))
                }
                // Nor has a phone room for a last line.
                hub.footer?.takeIf { full }?.let { Quiet(it, size(0.019f, 11f, 15f), typography, 0.35f) }
            }
        }
    }
}

/** The least side, in dp, of a dial whose hub has room for all its lines. */
private const val MIN_FULL_HUB = 480f
/** The largest text size, as a share of the usual, that a smaller one's hub takes. */
private const val MOST_SMALL_HUB_TEXT = 1.15f

private fun dateLineHeight(side: Float): Float = (side * 0.042f).coerceIn(19f, 32f)

/**
 * How far down the dial the year hub's line is. The age is as high as a phone's ring lets it be, so
 * there the date moves what follows it down.
 */
private fun hubLine(hub: LifeDialHub, side: Float, fontScale: Float): Float =
    if (side >= MIN_FULL_HUB || hub.date == null) 0.52f else 0.52f + dateLineHeight(side) * fontScale / side

/** One of the hub's arrows, the Day Dial's in size and shade, with a touch target larger than it looks. */
@Composable
private fun HubArrow(back: Boolean, label: String, side: Float, modifier: Modifier, onClick: () -> Unit) {
    val glyph = if (side >= MIN_FULL_HUB) 28.dp else 20.dp
    Box(
        modifier.size(if (side >= MIN_FULL_HUB) 56.dp else 40.dp).clip(CircleShape)
            .clickable(onClickLabel = label, role = Role.Button, onClick = onClick).semantics { contentDescription = label },
        contentAlignment = Alignment.Center,
    ) {
        Canvas(Modifier.size(glyph)) {
            val x = size.width * (if (back) 0.60f else 0.40f)
            val tip = size.width * (if (back) 0.36f else 0.64f)
            val arrow = Path().apply { moveTo(x, size.height * 0.26f); lineTo(tip, size.height * 0.5f); lineTo(x, size.height * 0.74f) }
            drawPath(arrow, DialColors.Ink, alpha = 0.35f, style = Stroke(size.width * 0.085f, cap = StrokeCap.Round, join = StrokeJoin.Round))
        }
    }
}

/**
 * A chapter in its own view: the user's ages, its name, its dates and how long it was, over the way
 * back to the year. All of it opens the chapter. Where there is no room for every line, the words
 * that say so go first, then the length, which the dates give anyway.
 */
@Composable
private fun ChapterHub(chapter: LifeDialChapter, openLabel: String?, side: Float, typography: DayDialTypography, modifier: Modifier, onOpen: () -> Unit) {
    val full = side >= MIN_FULL_HUB
    SubcomposeLayout(
        modifier.clickable(remember { MutableInteractionSource() }, indication = null, onClickLabel = openLabel, role = Role.Button, onClick = onOpen),
    ) { constraints ->
        val top = constraints.maxHeight / 2 - (side * CHAPTER_TOP).dp.roundToPx()
        val bottom = constraints.maxHeight / 2 + ((side * RETURN_AT).dp - returnPillHeight(full) / 2 - 4.dp).roundToPx()
        fun lines(open: Boolean, length: Boolean) = subcompose(open to length) {
            ChapterLines(chapter, openLabel.takeIf { open }, length, side, typography)
        }.single().measure(constraints.copy(minHeight = 0))
        var placed = lines(open = full, length = true)
        if (placed.height > bottom - top && full) placed = lines(open = false, length = true)
        if (placed.height > bottom - top) placed = lines(open = false, length = false)
        layout(constraints.maxWidth, constraints.maxHeight) { placed.place(0, top + (bottom - top - placed.height) / 2) }
    }
}

@Composable
private fun ChapterLines(chapter: LifeDialChapter, openLabel: String?, length: Boolean, side: Float, typography: DayDialTypography) {
    fun size(share: Float, least: Float, most: Float) = (side * share).coerceIn(least, most).sp
    val full = side >= MIN_FULL_HUB
    // Clear of the arrows, which are beside the middle of it. On a phone the title is above them and has the whole width.
    val inset = (side * (HUB_DISC / 2 - ARROW_AT)).dp + (if (full) 22.dp else 12.dp) - 8.dp
    Column(Modifier.fillMaxWidth().padding(horizontal = 8.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        if (chapter.ages != null) {
            Text(
                chapter.ages, color = DialColors.Ink.copy(alpha = 0.45f), fontSize = size(0.018f, 10f, 15f), letterSpacing = if (full) 0.3.em else 0.12.em,
                fontFamily = typography.sans, maxLines = 1, textAlign = TextAlign.Center, style = balanced(),
            )
            Spacer(Modifier.height((side * 0.018f).dp))
        }
        HubTitle(chapter.title, side, typography, FontStyle.Italic, maxLines = if (full) 3 else 2, if (full) Modifier.padding(horizontal = inset) else Modifier.widthIn(max = (side * SMALL_TITLE_WIDTH).dp))
        Spacer(Modifier.height((side * 0.016f).dp))
        if (chapter.dates.isNotEmpty()) Quiet(chapter.dates, size(0.024f, 12f, 19f), typography, 0.7f, Modifier.padding(horizontal = inset))
        if (length && chapter.length.isNotEmpty()) Quiet(chapter.length, size(0.021f, 12f, 17f), typography, 0.5f, Modifier.padding(horizontal = inset))
        if (openLabel != null) {
            Spacer(Modifier.height((side * 0.02f).dp))
            Quiet(openLabel, size(0.019f, 11f, 15f), typography, 0.45f)
        }
    }
}

private fun returnPillHeight(full: Boolean): Dp = if (full) 32.dp else 24.dp

/** From a chapter, however far back, to the year: at the foot of the hub, in the same place in every chapter. */
@Composable
private fun ReturnPill(label: String, side: Float, typography: DayDialTypography, modifier: Modifier, onClick: () -> Unit) {
    val full = side >= MIN_FULL_HUB
    // The target is taller than the pill, as the arrows' is.
    Box(modifier.height(if (full) 48.dp else 40.dp).clickable(remember { MutableInteractionSource() }, indication = null, role = Role.Button, onClick = onClick), contentAlignment = Alignment.Center) {
        Box(
            Modifier.height(returnPillHeight(full)).background(DialColors.Ink.copy(alpha = 0.08f), CircleShape)
                .border(1.dp, DialColors.Ink.copy(alpha = 0.16f), CircleShape).padding(horizontal = if (full) 16.dp else 8.dp),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                label, color = DialColors.Ink.copy(alpha = 0.7f), fontSize = if (full) 14.sp else 11.sp, fontFamily = typography.sans,
                fontWeight = FontWeight.Medium, maxLines = 1, style = balanced(),
            )
        }
    }
}

/**
 * The name of what the hub shows. Smaller where one of its words is wider than the hub, which would
 * otherwise be cut in two.
 */
@Composable
private fun HubTitle(text: String, side: Float, typography: DayDialTypography, slant: FontStyle, maxLines: Int, modifier: Modifier = Modifier) {
    val size = (side * 0.056f).coerceIn(20f, 44f)
    val measurer = rememberTextMeasurer()
    val style = balanced().merge(TextStyle(fontSize = size.sp, fontFamily = typography.serif, fontStyle = slant, fontWeight = if (slant == FontStyle.Italic) FontWeight.Normal else FontWeight.Medium))
    BoxWithConstraints(modifier, contentAlignment = Alignment.Center) {
        val fit = remember(text, style, constraints.maxWidth) {
            val widest = text.split(' ').maxOf { measurer.measure(it, style, softWrap = false, maxLines = 1).size.width }
            LifeGeometry.titleScale(widest, constraints.maxWidth)
        }
        // By its drawn size: Android enlarges small text by more than large, so part of an sp size is not that part of its width.
        val drawn = with(LocalDensity.current) { (size.sp.toPx() * fit).toSp() }
        Text(
            text, color = DialColors.Ink, style = style, fontSize = drawn, lineHeight = 1.22.em,
            textAlign = TextAlign.Center, maxLines = maxLines, overflow = TextOverflow.Ellipsis,
        )
    }
}

/** A touched milestone, in the hub's place: how far off it is, its name, its date. All of it is the way in. */
@Composable
private fun MilestoneHub(m: LifeDialMilestone, openLabel: String?, side: Float, typography: DayDialTypography, modifier: Modifier, onOpen: () -> Unit) {
    fun size(share: Float, least: Float, most: Float) = (side * share).coerceIn(least, most).sp
    Column(
        modifier.clickable(remember { MutableInteractionSource() }, indication = null, onClickLabel = openLabel, role = Role.Button, onClick = onOpen)
            .padding(horizontal = (side * 0.035f).dp),
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center,
    ) {
        Box(Modifier.size((side * 0.016f).coerceIn(8f, 13f).dp).background(m.color, CircleShape))
        Spacer(Modifier.height((side * 0.02f).dp))
        HubTitle(m.title, side, typography, FontStyle.Normal, maxLines = if (side >= MIN_FULL_HUB) 3 else 2, if (side >= MIN_FULL_HUB) Modifier else Modifier.widthIn(max = (side * SMALL_TITLE_WIDTH).dp))
        Spacer(Modifier.height((side * 0.012f).dp))
        if (m.dateText.isNotEmpty()) Quiet(m.dateText, size(0.024f, 13f, 19f), typography, 0.7f)
        if (m.distance.isNotEmpty()) {
            Text(
                m.distance, color = DialColors.Ink.copy(alpha = 0.6f), fontSize = size(0.026f, 14f, 20f), fontFamily = typography.serif,
                fontStyle = FontStyle.Italic, textAlign = TextAlign.Center, maxLines = 1,
            )
        }
        if (openLabel != null) {
            Spacer(Modifier.height((side * if (side >= MIN_FULL_HUB) 0.024f else 0.012f).dp))
            Quiet(openLabel, size(0.019f, 11f, 15f), typography, 0.45f)
        }
    }
}

/** A line of two at most, and smaller where it would need a third: a date without its year is a different date. */
@Composable
private fun Quiet(text: String, size: TextUnit, typography: DayDialTypography, alpha: Float, modifier: Modifier = Modifier) {
    val measurer = rememberTextMeasurer()
    val style = balanced().merge(TextStyle(fontSize = size, fontFamily = typography.sans))
    BoxWithConstraints(modifier, contentAlignment = Alignment.Center) {
        val density = LocalDensity.current
        val fitted = remember(text, style, constraints.maxWidth, density) {
            QUIET_SIZES.map { with(density) { (size.toPx() * it).toSp() } }.let { sizes ->
                sizes.firstOrNull {
                    !measurer.measure(text, style.copy(fontSize = it), maxLines = 2, constraints = Constraints(maxWidth = constraints.maxWidth)).hasVisualOverflow
                } ?: sizes.last()
            }
        }
        Text(text, color = DialColors.Ink.copy(alpha = alpha), style = style, fontSize = fitted, textAlign = TextAlign.Center, maxLines = 2)
    }
}

private val QUIET_SIZES = listOf(1f, 0.94f, 0.88f, 0.82f, 0.76f, 0.7f)

/** Two lines share their words, so that a year is not left alone on the second. */
@Composable
private fun balanced(): TextStyle = LocalTextStyle.current.merge(TextStyle(lineBreak = LineBreak.Heading, lineHeight = 1.35.em))

// endregion
