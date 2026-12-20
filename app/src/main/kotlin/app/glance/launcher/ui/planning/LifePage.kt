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
import androidx.compose.ui.layout.SubcomposeLayout
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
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
import app.glance.lifedial.LifeDialState
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

/**
 * lifeGLANCE's page, right of Home (D88): the long view. Home's own layout, the dial full height
 * with a column beside it, so a swipe turns the day into the year in the same place; a window
 * that is not landscape gets the dial over the column, scrolling. Everything on it comes from the
 * snapshot's dates. A tap on a card's milestone or on a chapter opens it in lifeGLANCE; one on the
 * ring's milestones shows it in the hub first.
 */
@Composable
internal fun LifePage(controller: LauncherController, modifier: Modifier) {
    val data by controller.repository.lifeGlance.collectAsState()
    val dockEnabled by controller.graph.prefs.dockEnabled.collectAsState()
    val today = controller.today
    PageFrame(GlanceApp.LIFEGLANCE, controller, modifier) { landscape, compact ->
        // The page is on its way out (the app was removed): nothing to draw for a frame or two.
        val d = data ?: return@PageFrame
        if (landscape) {
            BoxWithConstraints(Modifier.fillMaxSize()) {
                // Home's dial panel to the dp, so the two dials sit in the same place.
                val dialSide = minOf(maxHeight - 16.dp, maxWidth - 28.dp - 560.dp)
                val bottomPad = if (dockEnabled) Modifier else Modifier.navigationBarsPadding()
                Row(Modifier.fillMaxSize().then(bottomPad).padding(start = 12.dp, end = 16.dp, top = 8.dp, bottom = 8.dp)) {
                    LifeDialPanel(d, today, Modifier.fillMaxHeight().width(dialSide))
                    Spacer(Modifier.width(16.dp))
                    Column(Modifier.weight(1f).fillMaxHeight()) {
                        PlanningHeader(GlanceApp.LIFEGLANCE, controller)
                        BoxWithConstraints(Modifier.weight(1f).fillMaxWidth()) {
                            val room = constraints.maxHeight
                            Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState())) {
                                FilledCards(d, today, room)
                                CardsFoot()
                            }
                        }
                    }
                }
            }
        } else {
            val config = LocalConfiguration.current
            val side: Dp = minOf(config.screenWidthDp.dp - 32.dp, config.screenHeightDp.dp * 0.62f)
            OneColumn(GlanceApp.LIFEGLANCE, controller, compact, rememberScrollState()) {
                LifeDialPanel(d, today, Modifier.fillMaxWidth().height(side))
                Spacer(Modifier.height(16.dp))
                LifeCards(d, today, RECENTLY)
                CardsFoot()
            }
        }
    }
}

/** Room for the last card to scroll clear of the page indicator. */
@Composable
private fun CardsFoot() = Spacer(Modifier.height(24.dp))

/**
 * The cards beside the dial, with Recently as long as [room] px allows: the other two say all they
 * have to, and this one takes what they leave, up to [RECENTLY_MOST]. With no room to spare it
 * keeps its [RECENTLY] and the column scrolls. Measured, since a title can take two lines.
 */
@Composable
private fun FilledCards(d: LifeGlanceData, today: LocalDate, room: Int) {
    val most = remember(d, today) { LifeGlance.recently(d, today, RECENTLY_MOST).size }
    SubcomposeLayout(Modifier.fillMaxWidth()) { constraints ->
        var rows = maxOf(most, RECENTLY)
        var cards = subcompose(rows) { LifeCards(d, today, rows) }.map { it.measure(constraints) }
        while (rows > RECENTLY && cards.maxOf { it.height } > room) {
            rows--
            val n = rows
            cards = subcompose(n) { LifeCards(d, today, n) }.map { it.measure(constraints) }
        }
        layout(constraints.maxWidth, cards.maxOf { it.height }) { cards.forEach { it.place(0, 0) } }
    }
}

@Composable
private fun LifeDialPanel(d: LifeGlanceData, today: LocalDate, modifier: Modifier) {
    val context = LocalContext.current
    val state = remember(d, today) { lifeDialState(d, today) }
    Box(modifier.clip(RoundedCornerShape(20.dp)).background(DialColors.Face), contentAlignment = Alignment.Center) {
        LifeDial(
            state, Modifier.fillMaxSize().padding(6.dp), DayDialTypography(serif = LoraFamily),
            onMilestoneOpen = { GlanceIntents.openMilestone(context, it) },
            onChapterTap = { GlanceIntents.openChapter(context, it) },
        )
    }
}

/** The launcher's data as the dial takes it. A milestone dated by its year has no place on a ring of one year. */
internal fun lifeDialState(d: LifeGlanceData, today: LocalDate): LifeDialState {
    val current = LifeGlance.currentChapter(d.chapters, today)
    val age = LifeGlance.age(d.birthDate, today)
    return LifeDialState(
        today = today,
        chapters = d.chapters.map { LifeDialChapter(it.id, it.title, it.start, it.end, hexColor(it.colorHex)) },
        milestones = d.milestones.filter { it.precision != Precision.YEAR }
            .map {
                LifeDialMilestone(
                    it.id, it.title, it.date, wholeMonth = it.precision == Precision.MONTH, hexColor(it.colorHex),
                    dateText = LifeGlance.dateText(it), distance = LifeGlance.relative(it, today),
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
/** Recently's rows: these at least, and up to the most where there is room beside the dial. */
private const val RECENTLY = 2
private const val RECENTLY_MOST = 5

/** On this day, Coming up, Recently: an empty one is left out, except On this day, which says so. */
@Composable
private fun LifeCards(d: LifeGlanceData, today: LocalDate, recentRows: Int) {
    val context = LocalContext.current
    if (d.milestones.isEmpty()) {
        EmptyLife(d)
        return
    }
    val onThisDay = remember(d, today) { LifeGlance.onThisDay(d, today) }
    val comingUp = remember(d, today) { LifeGlance.comingUp(d, today, COMING_UP) }
    val recently = remember(d, today, recentRows) { LifeGlance.recently(d, today, recentRows) }
    val open = { m: Milestone -> GlanceIntents.openMilestone(context, m.id) }
    val c = GlanceTheme.colors
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(16.dp)) {
        LifeCard("On this day") {
            Text(
                monthAndDay(today),
                color = c.text, fontFamily = LoraFamily, fontWeight = FontWeight.Medium, fontSize = 26.sp, lineHeight = 34.sp,
            )
            if (onThisDay.isEmpty()) {
                Text("A day with nothing on it yet.", color = c.textMuted, fontFamily = LoraFamily, fontStyle = FontStyle.Italic, fontSize = 15.sp, modifier = Modifier.padding(top = 4.dp))
            } else {
                Spacer(Modifier.height(4.dp))
                for (a in onThisDay) {
                    // A month's own anniversary is not today's: it says which month.
                    val where = if (a.milestone.precision == Precision.MONTH) "${LifeGlance.dateText(a.milestone)} · " else ""
                    MilestoneRow(a.milestone, where + LifeGlance.anniversaryText(a), null, open)
                }
            }
        }
        if (comingUp.isNotEmpty()) {
            LifeCard("Coming up") { for (m in comingUp) MilestoneRow(m, LifeGlance.dateText(m), LifeGlance.relative(m, today), open) }
        }
        if (recently.isNotEmpty()) {
            LifeCard("Recently") { for (m in recently) MilestoneRow(m, LifeGlance.dateText(m), LifeGlance.relative(m, today), open) }
        }
    }
}

@Composable
private fun LifeCard(title: String, content: @Composable () -> Unit) {
    GlanceCard(Modifier.fillMaxWidth(), padding = PaddingValues(horizontal = 20.dp, vertical = 16.dp)) {
        SectionHeader(title)
        Spacer(Modifier.height(6.dp))
        content()
    }
}

/** One milestone: its category's dot, its title in the serif, its date, and how far off it is. */
@Composable
private fun MilestoneRow(m: Milestone, detail: String, distance: String?, onOpen: (Milestone) -> Unit) {
    val c = GlanceTheme.colors
    Row(
        Modifier.fillMaxWidth().clickable(onClickLabel = "Open in lifeGLANCE", role = Role.Button) { onOpen(m) }.padding(vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(9.dp).background(hexColor(m.colorHex), CircleShape))
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Text(m.title, color = c.text, fontFamily = LoraFamily, fontSize = 17.sp, lineHeight = 23.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
            Text(detail, color = c.textSecondary, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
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
