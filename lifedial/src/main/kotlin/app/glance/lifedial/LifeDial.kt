package app.glance.lifedial

import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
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
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.pointerInput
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
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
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
import java.time.Month
import java.time.YearMonth
import java.time.format.TextStyle as MonthStyle
import java.util.Locale
import kotlinx.coroutines.delay
import kotlin.math.PI
import kotlin.math.max
import kotlin.math.roundToInt

/**
 * The Life Dial: this year as a ring, January at the top and clockwise, in the Day Dial's hand.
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
    onMilestoneOpen: (id: String) -> Unit = {},
    onChapterTap: (id: String) -> Unit = {},
) {
    val density = LocalDensity.current
    val locale = LocalConfiguration.current.locales[0] ?: Locale.getDefault()
    val measurer = rememberTextMeasurer()
    val italic by LocalFontFamilyResolver.current.resolve(typography.serif, FontWeight.Normal, FontStyle.Italic)
    val bands = remember(state.chapters, state.today) { YearGeometry.bands(state.chapters, state.today) }
    val milestones = remember(state.milestones, state.today) { YearGeometry.ofYear(state.milestones, state.today) }
    val latest = remember(milestones, state.today) { YearGeometry.latest(milestones, state.today) }
    val chapterTap by rememberUpdatedState(onChapterTap)
    var selectedId by remember { mutableStateOf<String?>(null) }
    // One that has gone from the year, deleted or at the turn of it, is no longer selected.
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
        val description = remember(state, bands, milestones) {
            "The year ${state.today.year}. " + listOfNotNull(
                bands.takeIf { it.isNotEmpty() }?.joinToString(prefix = "Chapters: ") { it.chapter.title },
                milestones.takeIf { it.isNotEmpty() }?.let { if (it.size == 1) "1 milestone" else "${it.size} milestones" },
            ).joinToString(". ")
        }
        Canvas(
            Modifier
                .size(side)
                .semantics { contentDescription = description }
                .pointerInput(bands, milestones, scale) {
                    detectTapGestures { pos ->
                        val c = size.width / 2f
                        val m = YearGeometry.milestoneAt(milestones, state.today, c, c, scale, pos.x, pos.y, reach = TOUCH_REACH.toPx())
                        if (m != null) {
                            selectedId = m.id.takeIf { it != selectedId }
                        } else {
                            selectedId = null
                            YearGeometry.chapterAt(bands, c, c, scale, pos.x, pos.y)?.let { chapterTap(it.id) }
                        }
                    }
                },
        ) {
            val c = size.width / 2f
            drawFace(c, c, scale)
            drawYearTicks(c, scale, state.today.year)
            drawMonthLabels(c, scale, state.today.year, locale, measurer, typography.sans)
            for (b in bands) drawBand(c, scale, b, italic as? Typeface)
            for (m in milestones.sortedByDescending { it.wholeMonth }) drawMilestone(c, scale, m, state, emphasised = m == latest, selected = m == selected)
            val now = YearGeometry.dayMid(state.today)
            drawNow(c, c, scale, now.roundToInt(), DialGeometry.degrees(now))
        }
        if (selected != null) {
            // A disc, not the hub's whole height: the top and bottom of that are the ring's.
            MilestoneHub(selected, state.hub.openLabel, side.value, typography, Modifier.size(side * HUB_WIDTH).clip(CircleShape)) {
                selectedId = null
                onMilestoneOpen(selected.id)
            }
        } else {
            Hub(state, side.value, typography, onChapterTap, Modifier.width(side * HUB_WIDTH).height(side))
        }
    }
}

/** How near a mark a touch may land and still find it: a 48 dp target. */
private val TOUCH_REACH = 24.dp
/** How long a touched milestone stays in the hub: time to read it and reach for it. */
private const val SELECTION_MS = 8_000L
/** The hub's share of the dial: inside the innermost chapter lane. */
private const val HUB_WIDTH = 0.48f

// region the ring

private fun DrawScope.drawYearTicks(c: Float, s: Float, year: Int) {
    for (t in YearGeometry.ticks(year)) {
        val (from, to) = if (t.month) 400f to 436f else 408f to 420f
        val (x1, y1) = DialGeometry.point(c, c, from * s, t.at)
        val (x2, y2) = DialGeometry.point(c, c, to * s, t.at)
        drawLine(DialColors.Ink, Offset(x1, y1), Offset(x2, y2), strokeWidth = max(1f, (if (t.month) 2.2f else 1f) * s), alpha = if (t.month) 0.4f else 0.12f)
    }
}

/** Each month's name over the middle of its month; the quarters' first months a shade brighter, as the Day Dial's cardinals. */
private fun DrawScope.drawMonthLabels(c: Float, s: Float, year: Int, locale: Locale, measurer: TextMeasurer, font: FontFamily) {
    for (month in Month.entries) {
        val (from, to) = YearGeometry.monthSpan(YearMonth.of(year, month))
        val text = month.getDisplayName(MonthStyle.SHORT, locale).uppercase(locale).trimEnd('.')
        val style = TextStyle(
            color = DialColors.Ink.copy(alpha = if (month.value % 3 == 1) 0.42f else 0.28f),
            fontSize = (20f * s / density / fontScale).sp, fontWeight = FontWeight.Medium, fontFamily = font, letterSpacing = 0.08.em,
        )
        val layout = measurer.measure(AnnotatedString(text), style)
        val (x, y) = DialGeometry.point(c, c, YearGeometry.R_MONTH_LABEL * s, (from + to) / 2f)
        drawText(layout, topLeft = Offset(x - layout.size.width / 2f, y - layout.size.height / 2f))
    }
}

private fun DrawScope.drawBand(c: Float, s: Float, b: YearGeometry.Band, face: Typeface?) {
    val color = DialGeometry.muteColor(b.chapter.color)
    val rIn = b.rInner * s
    val rOut = b.rOuter * s
    // A gap at the top, so a band running all year still shows where the year turns.
    val from = if (b.start <= 0f) YearGeometry.YEAR_GAP else b.start
    val until = if (b.end >= YearGeometry.TURN) YearGeometry.TURN - YearGeometry.YEAR_GAP else b.end
    val lived = b.livedUntil.coerceIn(from, max(from, until))
    if (lived > from) {
        drawPath(sectorPath(c, c, rIn, rOut, from, lived), color, alpha = 0.2f)
        strokeArc(c, c, rOut, from, lived, color, 10f * s, 0.12f)
        strokeArc(c, c, rOut, from, lived, color, 3f * s, 0.9f)
        face?.let { drawBandTitle(c, s, b, from, lived, it) }
    }
    if (until > lived) {
        if (b.openEnd) {
            // Not lived yet, and nobody has said it will be: the edge alone, dashed.
            val dash = PathEffect.dashPathEffect(floatArrayOf(9f * s, 9f * s))
            strokeArc(c, c, rOut, lived, until, color, 2.5f * s, 0.45f, dash = dash)
            drawPath(sectorPath(c, c, rIn, rOut, lived, until), color, alpha = 0.04f)
        } else {
            drawPath(sectorPath(c, c, rIn, rOut, lived, until), color, alpha = 0.09f)
            strokeArc(c, c, rOut, lived, until, color, 2.5f * s, 0.4f)
        }
    }
}

/**
 * A chapter's title along the middle of what has been lived of it, when it fits and would be large
 * enough to read; a short chapter or a crowded year goes without. In the lower half of the dial it
 * runs the other way round, so that it is never upside down.
 */
private fun DrawScope.drawBandTitle(c: Float, s: Float, b: YearGeometry.Band, from: Float, until: Float, face: Typeface) {
    val depth = (b.rOuter - b.rInner) * s
    val textSize = depth * 0.62f
    if (textSize < MIN_TITLE.toPx() || b.chapter.title.isBlank()) return
    val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        typeface = face
        this.textSize = textSize
        color = DialColors.Ink.copy(alpha = 0.78f).toArgb()
        textAlign = Paint.Align.CENTER
    }
    val r = (b.rOuter + b.rInner) / 2f * s
    val arc = (until - from) / YearGeometry.TURN * 2f * PI.toFloat() * r
    if (paint.measureText(b.chapter.title) > arc * 0.9f) return
    val middle = (from + until) / 2f
    val below = middle > YearGeometry.TURN * 0.25f && middle < YearGeometry.TURN * 0.75f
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

private fun DrawScope.drawMilestone(c: Float, s: Float, m: LifeDialMilestone, state: LifeDialState, emphasised: Boolean, selected: Boolean) {
    // Touched, it is in its full colour, as a Day Dial block is.
    val color = if (selected) m.color else DialGeometry.muteColor(m.color)
    val ahead = m.date.isAfter(state.today)
    if (m.wholeMonth) {
        val (a, b) = YearGeometry.monthSpan(YearMonth.from(m.date))
        strokeArc(c, c, YearGeometry.R_MILESTONE * s, a + 12f, b - 12f, color, 9f * s, if (selected) 1f else if (ahead) 0.22f else 0.5f, StrokeCap.Round)
        return
    }
    val (x, y) = DialGeometry.point(c, c, YearGeometry.R_MILESTONE * s, YearGeometry.dayMid(m.date))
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
    val dateLine = size(0.042f, 19f, 32f)
    // The age is as high as a phone's ring lets it be, so there the date moves what follows it down.
    val drop = if (full || hub.date == null) 0f else with(LocalDensity.current) { dateLine.toDp().value } / side
    var titleLines by remember(hub.chapterTitle) { mutableIntStateOf(1) }
    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        Box(Modifier.weight(0.52f + drop).fillMaxWidth(), contentAlignment = Alignment.BottomCenter) {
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
                        hub.date, color = DialColors.Ink.copy(alpha = 0.7f), fontSize = size(0.034f, 15f, 26f), lineHeight = dateLine,
                        fontFamily = typography.serif, maxLines = 1, textAlign = TextAlign.Center,
                    )
                }
                Spacer(Modifier.height((side * 0.018f).dp))
            }
        }
        Box(Modifier.width(96.dp).height(1.dp).background(DialColors.Ink.copy(alpha = 0.15f)))
        Box(Modifier.weight(0.48f - drop).fillMaxWidth(), contentAlignment = Alignment.TopCenter) {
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

/** A touched milestone, in the hub's place: how far off it is, its name, its date. All of it is the way in. */
@Composable
private fun MilestoneHub(m: LifeDialMilestone, openLabel: String?, side: Float, typography: DayDialTypography, modifier: Modifier, onOpen: () -> Unit) {
    fun size(share: Float, least: Float, most: Float) = (side * share).coerceIn(least, most).sp
    Column(
        modifier.clickable(remember { MutableInteractionSource() }, indication = null, onClickLabel = openLabel, role = Role.Button, onClick = onOpen)
            .padding(horizontal = (side * 0.02f).dp),
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center,
    ) {
        Box(Modifier.size((side * 0.016f).coerceIn(8f, 13f).dp).background(m.color, CircleShape))
        Spacer(Modifier.height((side * 0.02f).dp))
        Text(
            m.title, color = DialColors.Ink, fontSize = size(0.056f, 20f, 44f), lineHeight = size(0.068f, 25f, 54f),
            fontFamily = typography.serif, fontWeight = FontWeight.Medium, textAlign = TextAlign.Center, maxLines = 3, overflow = TextOverflow.Ellipsis,
        )
        Spacer(Modifier.height((side * 0.012f).dp))
        if (m.dateText.isNotEmpty()) Quiet(m.dateText, size(0.024f, 13f, 19f), typography, 0.7f)
        if (m.distance.isNotEmpty()) {
            Text(
                m.distance, color = DialColors.Ink.copy(alpha = 0.6f), fontSize = size(0.026f, 14f, 20f), fontFamily = typography.serif,
                fontStyle = FontStyle.Italic, textAlign = TextAlign.Center, maxLines = 1,
            )
        }
        if (openLabel != null) {
            Spacer(Modifier.height((side * 0.024f).dp))
            Quiet(openLabel, size(0.019f, 11f, 15f), typography, 0.45f)
        }
    }
}

@Composable
private fun Quiet(text: String, size: androidx.compose.ui.unit.TextUnit, typography: DayDialTypography, alpha: Float) =
    Text(text, color = DialColors.Ink.copy(alpha = alpha), fontSize = size, fontFamily = typography.sans, textAlign = TextAlign.Center, maxLines = 2)

// endregion
