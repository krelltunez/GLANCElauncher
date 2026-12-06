package app.glance.launcher.system

import android.app.Notification
import android.app.NotificationManager
import android.content.ActivityNotFoundException
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Process
import android.provider.Settings
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import android.util.Log
import app.glance.launcher.LauncherApp
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * The launcher's notification listener, bound by the system once the user grants notification
 * access (from Settings → Notification dots or Notification history).
 *
 * Notification dots: it publishes which apps have something to read ([NotificationDots]), from
 * which app posted what kind of notification alone. Without access, or with the switch off, no
 * app has a dot.
 *
 * Notification history, off unless the user turns it on: the title and text of notifications
 * from the apps they chose are kept on the device ([NotificationHistory],
 * [NotificationHistoryStore]). Of every other app, and of every app while it is off, no content
 * is read. Nothing leaves the device either way.
 *
 * The class keeps the name it had when it only drew dots: the name is what the user's grant of
 * notification access is recorded against, and a rename would silently take the access away.
 */
class NotificationDotsService : NotificationListenerService() {
    private val graph get() = (application as LauncherApp).graph

    override fun onListenerConnected() {
        _connected.value = true
        publish()
        syncHistory()
    }

    override fun onListenerDisconnected() {
        _connected.value = false
        _dots.value = emptySet()
    }

    override fun onNotificationPosted(sbn: StatusBarNotification?, rankingMap: RankingMap?) {
        publish()
        if (sbn != null) keep(sbn, active = null)
    }

    override fun onNotificationRemoved(sbn: StatusBarNotification?, rankingMap: RankingMap?) {
        publish()
        if (sbn != null && graph.prefs.notificationHistory.value) graph.notificationHistory.dismissed(sbn.key)
    }

    override fun onNotificationRankingUpdate(rankingMap: RankingMap?) = publish()

    /** Rebuilt from the active list each time: a missed or out-of-order event can never leave a dot stuck. */
    private fun publish() {
        val active = try {
            activeNotifications
        } catch (e: RuntimeException) {
            // SecurityException while the listener is not (or no longer) connected.
            Log.w(TAG, "Could not read the active notifications", e)
            null
        } ?: return
        val rankings = try { currentRanking } catch (e: RuntimeException) { null }
        val me = Process.myUserHandle()
        val posted = active.map { sbn ->
            val ranking = Ranking()
            val ranked = rankings?.getRanking(sbn.key, ranking) == true
            val n = sbn.notification
            val extras = n.extras
            PostedNotification(
                packageName = sbn.packageName,
                user = NotificationDots.userKey(sbn.user, me),
                canShowBadge = !ranked || ranking.canShowBadge(),
                ongoing = sbn.isOngoing || n.flags and Notification.FLAG_FOREGROUND_SERVICE != 0,
                groupSummary = n.flags and Notification.FLAG_GROUP_SUMMARY != 0,
                hasContent = !extras?.getCharSequence(Notification.EXTRA_TITLE).isNullOrBlank() ||
                    !extras?.getCharSequence(Notification.EXTRA_TEXT).isNullOrBlank(),
                suspended = ranked && Build.VERSION.SDK_INT >= 29 && ranking.isSuspended,
            )
        }
        _dots.value = NotificationDots.packages(posted, packageName)
    }

    // region history

    /**
     * On (re)connecting: whatever is showing now is kept, if it is not already, so notifications
     * that arrived while the listener was not bound are in the history as long as they are still
     * up; and what was dismissed meanwhile is marked so.
     */
    private fun syncHistory() {
        if (!graph.prefs.notificationHistory.value) return
        val active = try { activeNotifications } catch (e: RuntimeException) { null } ?: return
        graph.notificationHistory.sync(active.mapTo(HashSet()) { it.key })
        for (sbn in active) keep(sbn, active)
    }

    /**
     * Keeps [sbn] in the history when [NotificationHistory.keeps] says so. The switch and the
     * app are checked before anything of the notification's content is read. [active] is the
     * active list when the caller already has it.
     */
    private fun keep(sbn: StatusBarNotification, active: Array<StatusBarNotification>?) {
        val prefs = graph.prefs
        if (!prefs.notificationHistory.value || sbn.packageName !in prefs.notificationHistoryApps.value) return
        val n = sbn.notification ?: return
        val extras = n.extras
        val summary = n.flags and Notification.FLAG_GROUP_SUMMARY != 0
        val candidate = HistoryCandidate(
            key = sbn.key,
            packageName = sbn.packageName,
            postedAt = sbn.postTime,
            title = NotificationHistory.clean(extras?.getCharSequence(Notification.EXTRA_TITLE) ?: extras?.getCharSequence(Notification.EXTRA_TITLE_BIG)),
            text = NotificationHistory.body(
                extras?.getCharSequence(Notification.EXTRA_TEXT) ?: extras?.getCharSequenceArray(Notification.EXTRA_TEXT_LINES)?.joinToString("\n"),
                extras?.getCharSequence(Notification.EXTRA_BIG_TEXT),
            ),
            ongoing = sbn.isOngoing || n.flags and Notification.FLAG_FOREGROUND_SERVICE != 0,
            groupSummary = summary,
            groupHasChildren = summary && hasChildren(sbn, active),
        )
        if (NotificationHistory.keeps(candidate, enabled = true, apps = prefs.notificationHistoryApps.value, ownPackage = packageName)) {
            graph.notificationHistory.record(candidate)
        }
    }

    /** Whether the group [summary] stands for has another notification showing. */
    private fun hasChildren(summary: StatusBarNotification, active: Array<StatusBarNotification>?): Boolean {
        val all = active ?: try { activeNotifications } catch (e: RuntimeException) { null } ?: return false
        return all.any { it.key != summary.key && it.groupKey == summary.groupKey && it.notification.flags and Notification.FLAG_GROUP_SUMMARY == 0 }
    }

    // endregion

    companion object {
        private const val TAG = "NotificationDots"
        private val _dots = MutableStateFlow<Set<DotKey>>(emptySet())
        /** The apps with a dot right now; empty while the listener is not connected. */
        val dots: StateFlow<Set<DotKey>> = _dots.asStateFlow()

        private val _connected = MutableStateFlow(false)
        /** The system has bound the listener: access was granted, and it shows at once in Settings. */
        val connected: StateFlow<Boolean> = _connected.asStateFlow()

        fun hasAccess(context: Context): Boolean {
            val me = ComponentName(context, NotificationDotsService::class.java)
            if (Build.VERSION.SDK_INT >= 27) {
                return context.getSystemService(NotificationManager::class.java).isNotificationListenerAccessGranted(me)
            }
            // Android 8.0: the setting the system itself reads, a ':'-separated list of components.
            val enabled = Settings.Secure.getString(context.contentResolver, "enabled_notification_listeners") ?: return false
            return enabled.split(':').any { ComponentName.unflattenFromString(it) == me }
        }

        /**
         * Opens the system page that grants access: this listener's own switch where Android has
         * one (11+), else the list of listeners, which some builds keep as the only page.
         */
        fun openAccessSettings(context: Context) {
            val list = Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            if (Build.VERSION.SDK_INT >= 30) {
                val detail = Intent(Settings.ACTION_NOTIFICATION_LISTENER_DETAIL_SETTINGS)
                    .putExtra(
                        Settings.EXTRA_NOTIFICATION_LISTENER_COMPONENT_NAME,
                        ComponentName(context, NotificationDotsService::class.java).flattenToString(),
                    )
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                try {
                    context.startActivity(detail)
                    return
                } catch (e: ActivityNotFoundException) {
                    Log.w(TAG, "No per-listener page; opening the list", e)
                }
            }
            try {
                context.startActivity(list)
            } catch (e: ActivityNotFoundException) {
                Log.w(TAG, "No notification access settings", e)
            }
        }
    }
}
