package app.glance.launcher.ui.common

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.glance.launcher.data.SeriesChip
import app.glance.launcher.intents.GlanceIntents
import app.glance.launcher.ui.GlanceIcons
import app.glance.launcher.ui.LauncherController
import app.glance.launcher.ui.theme.GlanceTheme
import app.glance.launcher.ui.theme.hexColor

/**
 * What a repeating project's chip opens (dayGLANCE's `SeriesSummaryChip` list): the day's tasks,
 * titles whole, ticked in place by the write any task uses. A title opens the task in dayGLANCE.
 * [opened] is the chip as it was pressed; its tasks are read again from the repository, so a tick
 * shows at once, and the list stays up when the chip leaves the agenda (done, with "hide completed").
 */
@Composable
fun SeriesList(controller: LauncherController, opened: SeriesChip, modifier: Modifier = Modifier) {
    val c = GlanceTheme.colors
    val context = LocalContext.current
    val all by controller.repository.tasks.collectAsState()
    val ids = opened.tasks.map { it.id }
    val byId = all.filter { it.id in ids }.associateBy { it.id }
    val chip = opened.copy(tasks = ids.mapNotNull { byId[it] })
    // Every one gone (the project deleted on another device): nothing left to list.
    LaunchedEffect(chip.tasks.isEmpty()) { if (chip.tasks.isEmpty()) controller.seriesOpen = null }

    BoxWithConstraints(
        modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.4f))
            .clickable { controller.seriesOpen = null },
    ) {
        val maxH = maxHeight * 0.75f
        Column(
            Modifier
                .align(Alignment.Center)
                .padding(horizontal = 16.dp)
                .widthIn(max = 400.dp)
                .fillMaxWidth()
                .heightIn(max = maxH)
                .clip(RoundedCornerShape(16.dp))
                .background(c.card, RoundedCornerShape(16.dp))
                .clickable(enabled = false) {}
                .padding(vertical = 12.dp),
        ) {
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Box(Modifier.size(10.dp).background(hexColor(chip.group.colorHex), CircleShape))
                Text(
                    chip.group.title, color = c.text, fontSize = 16.sp, fontWeight = FontWeight.SemiBold,
                    maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f),
                )
                Text(chip.count, color = c.textSecondary, fontSize = 14.sp)
            }
            Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState())) {
                for (t in chip.tasks) {
                    Row(Modifier.fillMaxWidth().padding(start = 9.dp, end = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            Modifier.size(44.dp).clip(CircleShape).clickable(enabled = t.completable) { controller.toggleTask(t) },
                            contentAlignment = Alignment.Center,
                        ) {
                            if (t.completed) Icon(GlanceIcons.CheckCircle, "Mark incomplete", tint = Color(0xFF22C55E), modifier = Modifier.size(22.dp))
                            else Icon(GlanceIcons.Circle, "Mark complete", tint = c.textMuted, modifier = Modifier.size(22.dp))
                        }
                        Text(
                            t.cleanTitle, color = if (t.completed) c.textSecondary else c.text, fontSize = 16.sp,
                            textDecoration = if (t.completed) TextDecoration.LineThrough else null,
                            modifier = Modifier.weight(1f).clip(RoundedCornerShape(8.dp))
                                .clickable { GlanceIntents.openTask(context, t.id) }.padding(horizontal = 4.dp, vertical = 11.dp),
                        )
                    }
                }
            }
        }
    }
}
