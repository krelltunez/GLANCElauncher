package app.glance.launcher.ui.common

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.glance.launcher.apps.CreateShortcutActivity
import app.glance.launcher.apps.ShortcutCreator
import app.glance.launcher.ui.LauncherController
import app.glance.launcher.ui.theme.GlanceTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * The kinds of shortcut the installed apps let the user make (Tasker's "Task Shortcut"), or only
 * [packageName]'s. A tap opens that app's own picker ([CreateShortcutActivity]). An app hidden
 * from the drawer is left out, as its other shortcuts are.
 */
@Composable
fun ShortcutPicker(controller: LauncherController, packageName: String?, onDismiss: () -> Unit) {
    val c = GlanceTheme.colors
    val context = LocalContext.current
    val apps = controller.graph.apps
    val all by apps.apps.collectAsState()
    val hidden by controller.graph.prefs.hiddenApps.collectAsState()
    var creators by remember { mutableStateOf<List<ShortcutCreator>?>(null) }
    LaunchedEffect(packageName, all) { creators = withContext(Dispatchers.IO) { apps.shortcutCreators(packageName) } }
    // Asked for one app, it is that app's menu that asked: hidden or not, the user is looking at it.
    val shown = creators?.filter { packageName != null || it.app.key !in hidden }

    Box(
        Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.4f)).clickable(onClick = onDismiss),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            Modifier
                .fillMaxWidth(0.85f)
                .widthIn(max = 400.dp)
                .background(c.card, RoundedCornerShape(16.dp))
                .border(1.dp, c.border, RoundedCornerShape(16.dp))
                .clickable(enabled = false) {}
                .padding(8.dp),
        ) {
            Text("Create a shortcut", color = c.text, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(start = 12.dp, end = 12.dp, top = 10.dp))
            Text(
                if (shown?.isEmpty() == true) "None of your apps offers shortcuts to create."
                else "The app asks what the shortcut should do, then it goes at the end of your pinned apps.",
                color = c.textMuted, fontSize = 12.sp, modifier = Modifier.padding(start = 12.dp, end = 12.dp, top = 4.dp, bottom = 8.dp),
            )
            LazyColumn(Modifier.fillMaxWidth().heightIn(max = 420.dp)) {
                items(shown.orEmpty(), key = { "${it.app.packageName}/${it.className}" }) { creator ->
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .clickable {
                                onDismiss()
                                CreateShortcutActivity.start(context, creator)
                            }
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        AppIcon(creator.app, apps, size = 32.dp)
                        Spacer(Modifier.width(12.dp))
                        Column {
                            Text(creator.label, color = c.text, fontSize = 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            if (creator.label != creator.app.label) {
                                Text(creator.app.label, color = c.textSecondary, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                        }
                    }
                }
            }
        }
    }
}
