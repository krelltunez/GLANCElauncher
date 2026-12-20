package app.glance.launcher.ui.planning

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.Placeable
import androidx.compose.ui.layout.SubcomposeLayout
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.glance.daydial.DayDialTypography
import app.glance.daydial.DialColors
import app.glance.launcher.data.LifeGlance
import app.glance.launcher.data.LifeGlanceData
import app.glance.launcher.data.Milestone
import app.glance.launcher.data.Precision
import app.glance.launcher.data.provider.GlanceApp
import app.glance.launcher.intents.GlanceIntents
import app.glance.launcher.ui.LauncherController
import app.glance.launcher.ui.common.GlanceCard
import app.glance.launcher.ui.common.SectionHeader
import app.glance.launcher.ui.common.lifeAccent
import app.glance.launcher.ui.theme.GlanceTheme
import app.glance.launcher.ui.theme.LoraFamily
import app.glance.launcher.ui.theme.hexColor
import app.glance.lifedial.LifeDial
import app.glance.lifedial.LifeDialChapter
import app.glance.lifedial.LifeDialHub
import app.glance.lifedial.LifeDialMilestone
import app.glance.lifedial.LifeDialPrecision
import app.glance.lifedial.LifeDialState
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.roundToInt

/**
 * lifeGLANCE's page, right of Home (D88): the long view. On a tablet nothing scrolls (D89): Home's
 * own layouts, the dial full height with a column beside it in landscape, and over the cards in
 * portrait, so a swipe turns the day into the year in the same place. A phone has the dial over
 * the column, scrolling. Everything on it comes from the snapshot's dates. A tap on a card's
 * milestone or on a chapter opens it in lifeGLANCE; one on the ring's milestones shows it in the
 * hub first.
 */
@Composable
internal fun LifePage(controller: LauncherController, modifier: Modifier) {
    val data by controller.repository.lifeGlance.collectAsState()
    val dockEnabled by controller.graph.prefs.dockEnabled.collectAsState()
    val today = controller.today
    PageFrame(GlanceApp.LIFEGLANCE, controller, modifier) { landscape, compact ->
        // The page is on its way out (the app was removed): nothing to draw for a frame or two.
        val d = data ?: return@PageFrame
        val bottomPad = if (dockEnabled) Modifier else Modifier.navigationBarsPadding()
        BoxWithConstraints(Modifier.fillMaxSize()) {
            // Home's dial panel to the dp, so the two dials sit in the same place.
            val dialSide = minOf(maxHeight - 16.dp, maxWidth - 28.dp - 560.dp)
            if (landscape && dialSide >= MIN_BESIDE) {
                // On a narrower tablet the column begins under the page indicator, and ends above it.
                val underPill = 12.dp + dialSide + 16.dp < maxWidth / 2 + PillHalfWidth
                Row(Modifier.fillMaxSize().then(bottomPad).padding(start = 12.dp, end = 16.dp, top = 8.dp, bottom = 8.dp)) {
                    LifeDialPanel(d, controller, Modifier.fillMaxHeight().width(dialSide))
                    Spacer(Modifier.width(16.dp))
                    Column(Modifier.weight(1f).fillMaxHeight()) {
                        PlanningHeader(GlanceApp.LIFEGLANCE, controller)
                        BoxWithConstraints(Modifier.weight(1f).fillMaxWidth().padding(bottom = if (underPill) PillClearance else 0.dp)) {
                            val room = constraints.maxHeight
                            // Scrolls only in a window too short for even the fewest rows.
                            Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState())) { FittedColumn(d, today, room) }
                        }
                    }
                }
            } else if (!landscape && !compact && maxHeight >= MIN_PORTRAIT) {
                Column(Modifier.fillMaxSize().then(bottomPad).padding(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 8.dp + PillClearance)) {
                    PlanningHeader(GlanceApp.LIFEGLANCE, controller)
                    DialOverCards(d, controller, Modifier.weight(1f).fillMaxWidth())
                }
            } else {
                val config = LocalConfiguration.current
                val side: Dp = minOf(config.screenWidthDp.dp - 32.dp, config.screenHeightDp.dp * 0.62f)
                OneColumn(GlanceApp.LIFEGLANCE, controller, compact, rememberScrollState()) {
                    LifeDialPanel(d, controller, Modifier.fillMaxWidth().height(side))
                    Spacer(Modifier.height(16.dp))
                    LifeCards(d, today, LifeRows(Int.MAX_VALUE, COMING_UP, RECENTLY_SCROLLING))
                    Spacer(Modifier.height(PillClearance))
                }
            }
        }
    }
}

/** What the page indicator covers above the page's own 8 dp foot, and a little air. */
private val PillClearance = 26.dp
/** Half the indicator's width with all its dots, and a little air. */
private val PillHalfWidth = 76.dp
/** The least dial worth putting beside the cards; in a window near square it goes over them, scrolling. */
private val MIN_BESIDE = 240.dp
/** The least height a portrait window needs for the dial and the cards at once; a shorter one scrolls. */
private val MIN_PORTRAIT = 700.dp
private val CardGap = 16.dp

/**
 * Landscape's column, with the most rows that fit in [room] px ([LifeRows.column]). Measured, since
 * a title can take two lines and the text size is the user's.
 */
@Composable
private fun FittedColumn(d: LifeGlanceData, today: LocalDate, room: Int) {
    val plans = remember(d, today) { LifeRows.column(LifeRows.all(d, today)) }
    SubcomposeLayout(Modifier.fillMaxWidth()) { constraints ->
        var cards = emptyList<Placeable>()
        for (plan in plans) {
            cards = subcompose(plan) { LifeCards(d, today, plan) }.map { it.measure(constraints) }
            if (cards.maxOf { it.height } <= room) break
        }
        layout(constraints.maxWidth, cards.maxOf { it.height }) { cards.forEach { it.place(0, 0) } }
    }
}

/**
 * Tablet portrait: the dial over the cards, On this day beside Coming up and Recently. The cards
 * are measured first and the dial has the rest. They may take it below the window's width, though
 * not below [DIAL_SHARE] of it: past that they lose rows instead. Recently is only longer than
 * usual in height the dial cannot use.
 */
@Composable
private fun DialOverCards(d: LifeGlanceData, controller: LauncherController, modifier: Modifier) {
    val today = controller.today
    val all = remember(d, today) { LifeRows.all(d, today) }
    SubcomposeLayout(modifier) { constraints ->
        val w = constraints.maxWidth
        val h = constraints.maxHeight
        val gap = CardGap.roundToPx()
        val most = h - gap - (w * DIAL_SHARE).roundToInt()
        val beside = all.comingUp > 0 || all.recently > 0
        val column = Constraints.fixedWidth(if (beside) (w - gap) / 2 else w)
        fun heightOf(slot: Any, of: Constraints, content: @Composable () -> Unit): Int = subcompose(slot, content).maxOfOrNull { it.measure(of).height } ?: 0

        val (cards, cardsHeight) = if (d.milestones.isEmpty()) {
            val content = @Composable { EmptyLife(d) }
            content to heightOf("empty", Constraints.fixedWidth(w), content)
        } else {
            var left = all.onThisDay.coerceAtMost(LifeRows.ON_THIS_DAY_MOST)
            fun leftHeight() = heightOf("left" to left, column) { OnThisDayCard(d, today, left) }
            var leftHeight = leftHeight()
            while (left > 1 && leftHeight > most) {
                left--
                leftHeight = leftHeight()
            }
            val spare = maxOf(h - gap - w, leftHeight)
            var right = LifeRows(left, 0, 0)
            var rightHeight = 0
            if (beside) {
                for (plan in LifeRows.beside(all)) {
                    right = plan
                    rightHeight = heightOf("right" to plan, column) { AheadAndBehind(d, today, plan) }
                    if (rightHeight <= if (plan.recently > RECENTLY) spare else most) break
                }
            }
            val height = maxOf(leftHeight, rightHeight)
            val content = @Composable {
                Row(Modifier.fillMaxWidth().height(height.toDp()), horizontalArrangement = Arrangement.spacedBy(CardGap)) {
                    OnThisDayCard(d, today, left, Modifier.weight(1f).fillMaxHeight())
                    if (beside) AheadAndBehind(d, today, right, Modifier.weight(1f).fillMaxHeight(), fill = true)
                }
            }
            content to height
        }
        val dialHeight = (h - gap - cardsHeight).coerceAtLeast(0)
        val dial = subcompose("dial") { LifeDialPanel(d, controller, Modifier.fillMaxSize()) }.map { it.measure(Constraints.fixed(w, dialHeight)) }
        val row = subcompose("cards", cards).map { it.measure(Constraints.fixedWidth(w)) }
        layout(w, h) {
            dial.forEach { it.place(0, 0) }
            row.forEach { it.place(0, dialHeight + gap) }
        }
    }
}

/** The least of the window's width the portrait dial gives up height for the cards at. */
private const val DIAL_SHARE = 0.8f

@Composable
private fun LifeDialPanel(d: LifeGlanceData, controller: LauncherController, modifier: Modifier) {
    val today = controller.today
    val context = LocalContext.current
    val state = remember(d, today) { lifeDialState(d, today) }
    Box(modifier.clip(RoundedCornerShape(20.dp)).background(DialColors.Face), contentAlignment = Alignment.Center) {
        LifeDial(
            state, Modifier.fillMaxSize().padding(6.dp), DayDialTypography(serif = LoraFamily),
            chapterId = controller.lifeChapter,
            onView = { controller.lifeChapter = it },
            onMilestoneOpen = { GlanceIntents.openMilestone(context, it) },
            onChapterTap = { GlanceIntents.openChapter(context, it) },
        )
    }
}

/** The launcher's data as the dial takes it: all of it, since a chapter's view goes back as far as the chapter. */
internal fun lifeDialState(d: LifeGlanceData, today: LocalDate): LifeDialState {
    val current = LifeGlance.currentChapter(d.chapters, today)
    val age = LifeGlance.age(d.birthDate, today)
    return LifeDialState(
        today = today,
        chapters = d.chapters.map {
            LifeDialChapter(
                it.id, it.title, it.start, it.end, hexColor(it.colorHex),
                ages = LifeGlance.chapterAges(d.birthDate, it, today)?.uppercase(Locale.getDefault()),
                dates = LifeGlance.chapterDates(it, today),
                length = LifeGlance.chapterLength(it, today),
            )
        },
        milestones = d.milestones.map {
            LifeDialMilestone(
                it.id, it.title, it.date,
                when (it.precision) {
                    Precision.DAY -> LifeDialPrecision.DAY
                    Precision.MONTH -> LifeDialPrecision.MONTH
                    Precision.YEAR -> LifeDialPrecision.YEAR
                },
                hexColor(it.colorHex), dateText = LifeGlance.dateText(it), distance = LifeGlance.relative(it, today),
            )
        },
        hub = LifeDialHub(
            age = age?.let { if (it == 1) "1 YEAR OLD" else "$it YEARS OLD" },
            date = monthAndDay(today),
            chapterId = current?.id,
            chapterTitle = current?.title,
            chapterLength = current?.let { LifeGlance.runningLength(it.start, today) },
            footer = LifeGlance.daysLeftText(today),
            openLabel = "Open in lifeGLANCE",
        ),
    )
}

private fun monthAndDay(day: LocalDate): String = day.format(DateTimeFormatter.ofPattern("MMMM d", Locale.getDefault()))

private const val COMING_UP = 3
/** Recently's rows: as a rule, and the most it has where there is room to spare. */
private const val RECENTLY = 2
private const val RECENTLY_MOST = 5
/** Where the page scrolls there is always room, so it has as many as Coming up. */
private const val RECENTLY_SCROLLING = 3

/** How many milestones each card lists; a card with none is left out, except On this day. */
internal data class LifeRows(val onThisDay: Int, val comingUp: Int, val recently: Int) {
    companion object {
        /** More than this many of one day are for the app to show. */
        const val ON_THIS_DAY_MOST = 8
        /** On this day keeps this many before the other cards give up any of theirs. */
        private const val ON_THIS_DAY_KEPT = 3

        /** Everything there is to list, up to the most each card has. */
        fun all(d: LifeGlanceData, today: LocalDate): LifeRows = LifeRows(
            LifeGlance.onThisDay(d, today).size,
            LifeGlance.comingUp(d, today, COMING_UP).size,
            LifeGlance.recently(d, today, RECENTLY_MOST).size,
        )

        /**
         * Coming up over Recently, from the most rows to the fewest: what the page tries in turn
         * until one fits. Recently's extra rows go first, then each gives up one at a time, and at
         * the last Recently goes.
         */
        fun beside(all: LifeRows): List<LifeRows> =
            ((RECENTLY_MOST downTo RECENTLY).map { COMING_UP to it } + listOf(2 to 2, 2 to 1, 1 to 1, 1 to 0))
                .map { (ahead, behind) -> all.copy(comingUp = minOf(ahead, all.comingUp), recently = minOf(behind, all.recently)) }
                // With nothing ahead, Recently is all there is and stays.
                .map { if (it.comingUp == 0 && it.recently == 0) it.copy(recently = minOf(1, all.recently)) else it }
                .distinct()

        /** All three cards in one column, in the same way: On this day is cut to three before the others lose theirs, and below that last. */
        fun column(all: LifeRows): List<LifeRows> {
            val day = minOf(all.onThisDay, ON_THIS_DAY_MOST)
            val kept = minOf(day, ON_THIS_DAY_KEPT)
            val plans = beside(all)
            val (usual, fewer) = plans.partition { it.recently >= minOf(RECENTLY, all.recently) && it.comingUp == all.comingUp }
            return buildList {
                usual.mapTo(this) { it.copy(onThisDay = day) }
                for (n in day - 1 downTo kept) add(usual.last().copy(onThisDay = n))
                fewer.mapTo(this) { it.copy(onThisDay = kept) }
                for (n in kept - 1 downTo 1) add(plans.last().copy(onThisDay = n))
            }.distinct()
        }
    }
}

/** The cards in one column: On this day, Coming up, Recently. */
@Composable
private fun LifeCards(d: LifeGlanceData, today: LocalDate, rows: LifeRows) {
    if (d.milestones.isEmpty()) {
        EmptyLife(d)
        return
    }
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(CardGap)) {
        OnThisDayCard(d, today, rows.onThisDay)
        if (rows.comingUp > 0 || rows.recently > 0) AheadAndBehind(d, today, rows)
    }
}

/** Today in earlier years: the first [limit], then how many more, which lifeGLANCE has. An empty day says so. */
@Composable
private fun OnThisDayCard(d: LifeGlanceData, today: LocalDate, limit: Int, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val onThisDay = remember(d, today) { LifeGlance.onThisDay(d, today) }
    val c = GlanceTheme.colors
    LifeCard("On this day", modifier) {
        Text(
            monthAndDay(today),
            color = c.text, fontFamily = LoraFamily, fontWeight = FontWeight.Medium, fontSize = 26.sp, lineHeight = 34.sp,
        )
        if (onThisDay.isEmpty()) {
            Text("A day with nothing on it yet.", color = c.textMuted, fontFamily = LoraFamily, fontStyle = FontStyle.Italic, fontSize = 15.sp, modifier = Modifier.padding(top = 4.dp))
        } else {
            Spacer(Modifier.height(4.dp))
            for (a in onThisDay.take(limit)) {
                // A month's own anniversary is not today's: it says which month.
                val where = if (a.milestone.precision == Precision.MONTH) "${LifeGlance.dateText(a.milestone)} · " else ""
                MilestoneRow(a.milestone, where + LifeGlance.anniversaryText(a), null)
            }
            val more = onThisDay.size - limit
            if (more > 0) {
                Text(
                    "+$more more", color = c.textSecondary, fontSize = 13.sp, lineHeight = 18.sp,
                    modifier = Modifier.fillMaxWidth().clickable(onClickLabel = "Open lifeGLANCE", role = Role.Button) { GlanceIntents.launchLifeGlance(context) }
                        .padding(start = 23.dp, top = 6.dp, bottom = 6.dp),
                )
            }
        }
    }
}

/** Coming up over Recently. With [fill], the lower card takes the height to spare. */
@Composable
private fun AheadAndBehind(d: LifeGlanceData, today: LocalDate, rows: LifeRows, modifier: Modifier = Modifier, fill: Boolean = false) {
    val comingUp = remember(d, today, rows.comingUp) { LifeGlance.comingUp(d, today, rows.comingUp) }
    val recently = remember(d, today, rows.recently) { LifeGlance.recently(d, today, rows.recently) }
    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(CardGap)) {
        val last = if (fill) Modifier.weight(1f) else Modifier
        if (comingUp.isNotEmpty()) {
            LifeCard("Coming up", if (recently.isEmpty()) last else Modifier) {
                for (m in comingUp) MilestoneRow(m, LifeGlance.dateText(m), LifeGlance.relative(m, today))
            }
        }
        if (recently.isNotEmpty()) {
            LifeCard("Recently", last) { for (m in recently) MilestoneRow(m, LifeGlance.dateText(m), LifeGlance.relative(m, today)) }
        }
    }
}

@Composable
private fun LifeCard(title: String, modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    GlanceCard(modifier.fillMaxWidth(), padding = PaddingValues(horizontal = 20.dp, vertical = 16.dp)) {
        SectionHeader(title)
        Spacer(Modifier.height(6.dp))
        content()
    }
}

/** One milestone: its category's dot, its title in the serif, its date, and how far off it is. */
@Composable
private fun MilestoneRow(m: Milestone, detail: String, distance: String?) {
    val c = GlanceTheme.colors
    val context = LocalContext.current
    Row(
        Modifier.fillMaxWidth().clickable(onClickLabel = "Open in lifeGLANCE", role = Role.Button) { GlanceIntents.openMilestone(context, m.id) }.padding(vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(9.dp).background(hexColor(m.colorHex), CircleShape))
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Text(m.title, color = c.text, fontFamily = LoraFamily, fontSize = 17.sp, lineHeight = 23.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
            Text(detail, color = c.textSecondary, fontSize = 12.sp, lineHeight = 17.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        if (distance != null) {
            Spacer(Modifier.width(12.dp))
            Text(distance, color = c.textSecondary, fontFamily = LoraFamily, fontStyle = FontStyle.Italic, fontSize = 14.sp, maxLines = 1)
        }
    }
}

/** Nothing recorded yet, or everything in it is a chapter: where milestones come from. */
@Composable
private fun EmptyLife(d: LifeGlanceData) {
    val c = GlanceTheme.colors
    val context = LocalContext.current
    GlanceCard(Modifier.fillMaxWidth(), padding = PaddingValues(24.dp)) {
        Text("No milestones yet", color = c.text, fontFamily = LoraFamily, fontWeight = FontWeight.Medium, fontSize = 22.sp)
        Text(
            if (d.chapters.isEmpty()) "Add the days that mattered and the chapters they belong to in lifeGLANCE, and they take their places on this ring."
            else "Add the days that mattered in lifeGLANCE, and they take their places on this ring.",
            color = c.textSecondary, fontSize = 14.sp, lineHeight = 20.sp, modifier = Modifier.padding(top = 6.dp, bottom = 14.dp),
        )
        Text(
            "Open lifeGLANCE", color = lifeAccent(), fontSize = 14.sp, fontWeight = FontWeight.SemiBold,
            modifier = Modifier.clickable(role = Role.Button) { GlanceIntents.launchLifeGlance(context) }.padding(vertical = 6.dp),
        )
    }
}
