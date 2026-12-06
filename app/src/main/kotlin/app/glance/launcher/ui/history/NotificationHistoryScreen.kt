package app.glance.launcher.ui.history

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.glance.daydial.formatClock
import app.glance.launcher.apps.AppEntry
import app.glance.launcher.system.HistoryEntry
import app.glance.launcher.system.NotificationDotsService
import app.glance.launcher.system.NotificationHistory
import app.glance.launcher.ui.LauncherController
import app.glance.launcher.ui.common.AppIcon
import app.glance.launcher.ui.settings.RestrictedSettingsHint
import app.glance.launcher.ui.theme.GlanceTheme
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Notification history: what the chosen apps' notifications said, newest first under a heading
 * per day, with a search over titles, texts and app names and a chip per app to narrow it to
 * one. A tap opens an entry in full, with its app, Copy and Delete. A line over the list counts
 * what is shown and clears it (all, or the picked app's). "Apps" turns into the list of every
 * app with a switch each: only the ones switched on are kept.
 *
 * The screen also walks through what is still missing: the switch, notification access, or a
 * first app.
 */
@Composable
fun NotificationHistoryScreen(controller: LauncherController, modifier: Modifier = Modifier) {
    val c = GlanceTheme.colors
    val context = LocalContext.current
    val prefs = controller.graph.prefs
    val store = controller.graph.notificationHistory
    val enabled by prefs.notificationHistory.collectAsState()
    val chosen by prefs.notificationHistoryApps.collectAsState()
    val connected by NotificationDotsService.connected.collectAsState()
    val apps by controller.graph.apps.apps.collectAsState()
    // One entry per package: an app with several launcher activities is one app here.
    val byPackage = remember(apps) { apps.distinctBy { it.packageName }.associateBy { it.packageName } }
    val label = { pkg: String -> byPackage[pkg]?.label ?: pkg }

    // With nothing chosen yet there is nothing to show: start on the list of apps.
    var picking by remember { mutableStateOf(enabled && chosen.isEmpty()) }
    var query by remember { mutableStateOf("") }
    var onlyPackage by remember { mutableStateOf<String?>(null) }
    var openId by remember { mutableStateOf<Long?>(null) }
    var confirmClear by remember { mutableStateOf(false) }

    val revision by store.revision.collectAsState()
    // Null until the first read comes back, so "nothing yet" is not shown over a history still loading.
    val entries by produceState<List<HistoryEntry>?>(null, revision, enabled) {
        value = if (enabled) withContext(Dispatchers.IO) { store.all() } else emptyList()
    }
    val close = { controller.notificationHistoryOpen = false }

    Column(
        modifier
            .background(c.background)
            .clickable(enabled = false) {}
            .safeDrawingPadding()
            .imePadding()
            .padding(horizontal = 16.dp, vertical = 12.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                if (picking) "Apps to keep" else "Notification history",
                color = c.text, fontSize = 20.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            if (enabled) {
                HeaderChip(if (picking) "Done" else "Apps (${chosen.size})") {
                    picking = !picking
                    query = ""
                }
                Spacer(Modifier.width(10.dp))
            }
            Icon(Icons.Filled.Close, contentDescription = "Close", tint = c.textSecondary, modifier = Modifier.size(28.dp).clickable { close() })
        }
        Spacer(Modifier.height(10.dp))

        if (!enabled) {
            Text(
                "Notification history is off. Turned on, GLANCElauncher keeps the title and text of notifications from the apps " +
                    "you choose, for ${NotificationHistory.RETENTION_DAYS} days, so you can read one again after it is gone. " +
                    "They are kept on this device only: the launcher has no internet access, and the history is left out of backups.",
                color = c.textSecondary, fontSize = 14.sp,
            )
            Spacer(Modifier.height(14.dp))
            Text(
                "Turn on notification history",
                color = c.card, fontSize = 14.sp, fontWeight = FontWeight.Medium,
                modifier = Modifier
                    .background(c.accent, RoundedCornerShape(8.dp))
                    .clickable {
                        prefs.setNotificationHistory(true)
                        picking = chosen.isEmpty()
                    }
                    .padding(horizontal = 14.dp, vertical = 8.dp),
            )
            Spacer(Modifier.weight(1f))
            return@Column
        }

        if (!(connected || NotificationDotsService.hasAccess(context))) {
            Text(
                "Allow notification access: without it nothing can be kept",
                color = c.accent, fontSize = 13.sp,
                modifier = Modifier.clickable { NotificationDotsService.openAccessSettings(context) }.padding(vertical = 4.dp),
            )
            RestrictedSettingsHint()
            Spacer(Modifier.height(6.dp))
        }

        if (picking) {
            AppPicker(controller, byPackage.values, chosen, query, Modifier.weight(1f))
        } else {
            val all = entries
            val packages = remember(all) { NotificationHistory.packagesByCount(all.orEmpty()) }
            // A chip is there only while its app has entries; once it has none the list is back on All.
            val only = onlyPackage?.takeIf { it in packages }
            val shown = remember(all, query, only, byPackage) {
                NotificationHistory.filter(all.orEmpty(), query, only, label)
            }
            if (packages.size > 1) {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp)) {
                    item(key = "all") { FilterChip("All", null, only == null, controller) { onlyPackage = null } }
                    items(packages, key = { it }) { pkg ->
                        FilterChip(label(pkg), byPackage[pkg], only == pkg, controller) { onlyPackage = if (only == pkg) null else pkg }
                    }
                }
            }
            // How much there is, and Clear at the far end: the header has no room for it on a phone
            // beside the title, and it is the one button here that should not sit under a thumb.
            if (!all.isNullOrEmpty()) {
                Row(Modifier.fillMaxWidth().padding(horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        if (shown.size == all.size) "${all.size} ${if (all.size == 1) "notification" else "notifications"}"
                        else "${shown.size} of ${all.size}",
                        color = c.textMuted, fontSize = 12.sp, maxLines = 1, modifier = Modifier.weight(1f),
                    )
                    Text(
                        if (only == null) "Clear all" else "Clear ${label(only)}",
                        color = c.textSecondary, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.clickable { confirmClear = true }.padding(start = 12.dp, top = 4.dp, bottom = 4.dp),
                    )
                }
            }
            when {
                all == null -> Spacer(Modifier.weight(1f))
                shown.isEmpty() -> {
                    Text(
                        when {
                            chosen.isEmpty() -> "No apps chosen yet. Tap Apps and switch on the ones whose notifications you want kept."
                            all.isEmpty() -> "Nothing yet. Notifications from the ${chosen.size} chosen ${if (chosen.size == 1) "app" else "apps"} appear here as they arrive; " +
                                "ones from before history was turned on cannot be brought back."
                            else -> "Nothing matches."
                        },
                        color = c.textMuted, fontSize = 13.sp, modifier = Modifier.padding(horizontal = 4.dp, vertical = 6.dp),
                    )
                    Spacer(Modifier.weight(1f))
                }
                else -> EntryList(
                    controller, shown, byPackage, label, openId,
                    onToggle = { openId = if (openId == it) null else it },
                    onDelete = { store.delete(it) },
                    onOpenApp = { entry -> controller.graph.apps.launch(entry); close() },
                    modifier = Modifier.weight(1f),
                )
            }
        }

        Spacer(Modifier.height(10.dp))
        // Search at the bottom, where the thumbs are, and above the keyboard when it opens: as the drawer's.
        Row(
            Modifier
                .fillMaxWidth()
                .background(c.card, RoundedCornerShape(12.dp))
                .border(1.dp, c.border, RoundedCornerShape(12.dp))
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(Icons.Filled.Search, contentDescription = null, tint = c.textMuted, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(8.dp))
            BasicTextField(
                value = query,
                onValueChange = { query = it },
                singleLine = true,
                textStyle = TextStyle(color = c.text, fontSize = 15.sp),
                cursorBrush = SolidColor(c.accent),
                modifier = Modifier.weight(1f),
                decorationBox = { inner ->
                    if (query.isEmpty()) Text(if (picking) "Search apps" else "Search notifications", color = c.textMuted, fontSize = 15.sp)
                    inner()
                },
            )
            if (query.isNotEmpty()) {
                Icon(Icons.Filled.Close, contentDescription = "Clear", tint = c.textMuted, modifier = Modifier.size(20.dp).clickable { query = "" })
            }
        }
    }

    if (confirmClear) {
        val pkg = onlyPackage
        AlertDialog(
            onDismissRequest = { confirmClear = false },
            title = { Text(if (pkg == null) "Clear the history?" else "Clear ${label(pkg)}'s history?") },
            text = {
                Text(
                    if (pkg == null) "Every kept notification is deleted. This cannot be undone."
                    else "Every kept notification from ${label(pkg)} is deleted. This cannot be undone.",
                )
            },
            confirmButton = { TextButton(onClick = { store.clear(pkg); confirmClear = false }) { Text("Clear") } },
            dismissButton = { TextButton(onClick = { confirmClear = false }) { Text("Cancel") } },
        )
    }
}

/** One row of the list: a day's heading or an entry. */
private sealed class HistoryRow {
    data class Day(val date: LocalDate) : HistoryRow()
    data class Item(val entry: HistoryEntry, val minuteOfDay: Int) : HistoryRow()
}

@Composable
private fun EntryList(
    controller: LauncherController,
    entries: List<HistoryEntry>,
    byPackage: Map<String, AppEntry>,
    label: (String) -> String,
    openId: Long?,
    onToggle: (Long) -> Unit,
    onDelete: (Long) -> Unit,
    onOpenApp: (AppEntry) -> Unit,
    modifier: Modifier = Modifier,
) {
    val c = GlanceTheme.colors
    val context = LocalContext.current
    val clockOverride by controller.graph.prefs.use24HourClock.collectAsState()
    val shape by controller.repository.dayShape.collectAsState()
    val use24 = clockOverride ?: shape.use24HourClock
    val today = controller.today
    val rows = remember(entries) {
        val zone = ZoneId.systemDefault()
        val out = ArrayList<HistoryRow>(entries.size + 8)
        var day: LocalDate? = null
        for (e in entries) {
            val at = Instant.ofEpochMilli(e.postedAt).atZone(zone)
            if (at.toLocalDate() != day) {
                day = at.toLocalDate()
                out += HistoryRow.Day(at.toLocalDate())
            }
            out += HistoryRow.Item(e, at.hour * 60 + at.minute)
        }
        out
    }
    LazyColumn(modifier.fillMaxWidth()) {
        items(
            rows,
            key = { row -> when (row) { is HistoryRow.Day -> "day:" + row.date; is HistoryRow.Item -> row.entry.id } },
            contentType = { row -> if (row is HistoryRow.Day) "day" else "entry" },
        ) { row ->
            when (row) {
                is HistoryRow.Day -> Text(
                    NotificationHistory.dayLabel(row.date, today).uppercase(),
                    color = c.textMuted, fontSize = 11.sp, fontWeight = FontWeight.SemiBold, letterSpacing = 0.6.sp,
                    modifier = Modifier.padding(start = 4.dp, top = 12.dp, bottom = 4.dp),
                )
                is HistoryRow.Item -> {
                    val e = row.entry
                    val app = byPackage[e.packageName]
                    val open = openId == e.id
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .padding(vertical = 3.dp)
                            .background(c.card, RoundedCornerShape(12.dp))
                            .border(1.dp, if (open) c.accent else c.border, RoundedCornerShape(12.dp))
                            .clickable { onToggle(e.id) }
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                    ) {
                        if (app != null) AppIcon(app, controller.graph.apps, size = 28.dp)
                        else Box(Modifier.size(28.dp).background(c.track, RoundedCornerShape(8.dp)))
                        Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(
                                    label(e.packageName), color = c.textSecondary, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f),
                                )
                                Text(formatClock(row.minuteOfDay, use24), color = c.textMuted, fontSize = 12.sp, maxLines = 1)
                            }
                            if (e.title.isNotEmpty()) {
                                Text(
                                    e.title, color = c.text, fontSize = 14.sp, fontWeight = FontWeight.Medium,
                                    maxLines = if (open) Int.MAX_VALUE else 1, overflow = TextOverflow.Ellipsis,
                                )
                            }
                            if (e.text.isNotEmpty()) {
                                Text(
                                    e.text, color = if (e.title.isEmpty()) c.text else c.textSecondary, fontSize = 13.sp,
                                    maxLines = if (open) Int.MAX_VALUE else 2, overflow = TextOverflow.Ellipsis,
                                )
                            }
                            if (open) {
                                Row(Modifier.padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    if (app != null) EntryAction("Open ${app.label}") { onOpenApp(app) }
                                    EntryAction("Copy") {
                                        val clipboard = context.getSystemService(android.content.ClipboardManager::class.java)
                                        clipboard?.setPrimaryClip(
                                            android.content.ClipData.newPlainText("Notification", listOf(e.title, e.text).filter { it.isNotEmpty() }.joinToString("\n")),
                                        )
                                        controller.toast = "Copied"
                                    }
                                    EntryAction("Delete") { onDelete(e.id) }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

/** Every app with a switch: on means its notifications are kept. The ones already on come first. */
@Composable
private fun AppPicker(controller: LauncherController, apps: Collection<AppEntry>, chosen: Set<String>, query: String, modifier: Modifier = Modifier) {
    val c = GlanceTheme.colors
    val prefs = controller.graph.prefs
    // As chosen when the list opened: a row does not jump to the top the moment it is switched on.
    val first = remember { chosen }
    val listed = remember(apps, query, first) {
        apps.filter { query.isBlank() || it.label.contains(query.trim(), ignoreCase = true) }
            .sortedWith(compareBy({ it.packageName !in first }, { it.label.lowercase() }))
    }
    Text(
        "Only the apps switched on here are kept. Switching one off stops keeping it; what was already kept stays until it is " +
            "${NotificationHistory.RETENTION_DAYS} days old or you clear it.",
        color = c.textMuted, fontSize = 12.sp, modifier = Modifier.padding(horizontal = 4.dp).padding(bottom = 6.dp),
    )
    LazyColumn(modifier.fillMaxWidth()) {
        items(listed, key = { it.packageName }) { app ->
            val on = app.packageName in chosen
            Row(
                Modifier.fillMaxWidth().clickable { prefs.setNotificationHistoryApp(app.packageName, !on) }.padding(horizontal = 4.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                AppIcon(app, controller.graph.apps, size = 32.dp)
                Spacer(Modifier.width(12.dp))
                Text(app.label, color = c.text, fontSize = 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                Switch(checked = on, onCheckedChange = { prefs.setNotificationHistoryApp(app.packageName, it) })
            }
        }
    }
}

@Composable
private fun HeaderChip(text: String, onClick: () -> Unit) {
    val c = GlanceTheme.colors
    Text(
        text, color = c.textSecondary, fontSize = 12.sp, maxLines = 1,
        modifier = Modifier.clickable(onClick = onClick).border(1.dp, c.border, RoundedCornerShape(8.dp)).padding(horizontal = 10.dp, vertical = 6.dp),
    )
}

@Composable
private fun FilterChip(text: String, app: AppEntry?, selected: Boolean, controller: LauncherController, onClick: () -> Unit) {
    val c = GlanceTheme.colors
    Row(
        Modifier
            .background(if (selected) c.accent else c.cardSubtle, RoundedCornerShape(8.dp))
            .border(1.dp, if (selected) c.accent else c.border, RoundedCornerShape(8.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (app != null) {
            AppIcon(app, controller.graph.apps, size = 18.dp)
            Spacer(Modifier.width(6.dp))
        }
        Text(text, color = if (selected) c.card else c.text, fontSize = 13.sp, maxLines = 1)
    }
}

@Composable
private fun EntryAction(text: String, onClick: () -> Unit) {
    val c = GlanceTheme.colors
    Text(
        text, color = c.accent, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis,
        modifier = Modifier.clickable(onClick = onClick).border(1.dp, c.border, RoundedCornerShape(8.dp)).padding(horizontal = 10.dp, vertical = 6.dp),
    )
}
