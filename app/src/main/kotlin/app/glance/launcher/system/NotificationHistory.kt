package app.glance.launcher.system

import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

/** What [NotificationHistory] needs to know of a notification an app just posted. */
data class HistoryCandidate(
    /** The system's key for the notification: the same one while an app keeps updating it. */
    val key: String,
    val packageName: String,
    /** When it was posted, epoch ms. */
    val postedAt: Long,
    val title: String,
    val text: String,
    /** Ongoing or a foreground service's: a music player, navigation, a download in progress. */
    val ongoing: Boolean = false,
    val groupSummary: Boolean = false,
    /** A summary whose group has other notifications showing, which are kept on their own. */
    val groupHasChildren: Boolean = false,
)

/** One kept notification. */
data class HistoryEntry(
    val id: Long,
    val packageName: String,
    val postedAt: Long,
    val title: String,
    val text: String,
)

/**
 * Notification history's rules: which notifications are kept, when one is only a repeat of the
 * last, how long they stay and how a search finds them. Pure, tested on the JVM;
 * [NotificationDotsService] feeds it what the system posts and [NotificationHistoryStore] keeps
 * the result.
 */
object NotificationHistory {
    /** Entries older than this are dropped. */
    const val RETENTION_DAYS = 30L
    /** And never more than this many, the oldest going first. */
    const val MAX_ENTRIES = 5000
    /** A title or text longer than this is cut: a notification is read at a glance, not an archive. */
    const val MAX_TEXT = 2000

    /**
     * Whether [n] is kept: only with the switch on, only from an app the user chose, and only when
     * there is something to read. Ongoing ones (a player's, a download's progress) are states,
     * not messages, and a group's summary stands for children that are kept themselves.
     */
    fun keeps(n: HistoryCandidate, enabled: Boolean, apps: Set<String>, ownPackage: String): Boolean =
        enabled && n.packageName in apps && n.packageName != ownPackage &&
            !n.ongoing && !(n.groupSummary && n.groupHasChildren) &&
            (n.title.isNotBlank() || n.text.isNotBlank())

    /**
     * Whether [n] only repeats what is already kept. [showing] is the latest entry of the same
     * notification that has not been dismissed since, or null. Apps post a notification again
     * unchanged all the time (a messenger re-posts every conversation when one gets a message);
     * the same words after a dismissal are a new notification (a daily reminder).
     */
    fun isRepeat(showing: HistoryEntry?, n: HistoryCandidate): Boolean =
        showing != null && showing.title == n.title && showing.text == n.text

    /** A notification's title or text as it is kept: trimmed and cut to [MAX_TEXT]. */
    fun clean(text: CharSequence?): String {
        val t = text?.toString()?.trim().orEmpty()
        return if (t.length > MAX_TEXT) t.substring(0, MAX_TEXT) + "…" else t
    }

    /**
     * The longer of a notification's two texts: the expanded one, which holds the collapsed one
     * and more (an email's subject, then its first lines), or the collapsed one when an app sets
     * only that.
     */
    fun body(text: CharSequence?, bigText: CharSequence?): String {
        val small = clean(text)
        val big = clean(bigText)
        return if (big.length > small.length) big else small
    }

    /** Entries posted before this are past [RETENTION_DAYS]. */
    fun cutoff(now: Long): Long = now - RETENTION_DAYS * 24 * 60 * 60 * 1000

    /**
     * [entries] for a search, in the order given: of [packageName] alone when one is picked, and
     * holding every word of [query] somewhere in the title, the text or the app's name
     * ([appLabel]), whatever the case. "bank transfer" finds "Transfer received" from a bank app.
     */
    fun filter(entries: List<HistoryEntry>, query: String, packageName: String?, appLabel: (String) -> String): List<HistoryEntry> {
        val words = query.lowercase().split(' ', '\n', '\t').filter { it.isNotEmpty() }
        if (words.isEmpty() && packageName == null) return entries
        return entries.filter { e ->
            if (packageName != null && e.packageName != packageName) return@filter false
            if (words.isEmpty()) return@filter true
            val hay = (e.title + "\n" + e.text + "\n" + appLabel(e.packageName)).lowercase()
            words.all { it in hay }
        }
    }

    /** The apps with entries, most entries first: the filter chips. */
    fun packagesByCount(entries: List<HistoryEntry>): List<String> =
        entries.groupingBy { it.packageName }.eachCount().entries
            .sortedWith(compareByDescending<Map.Entry<String, Int>> { it.value }.thenBy { it.key })
            .map { it.key }

    /** The heading over a day's entries. */
    fun dayLabel(day: LocalDate, today: LocalDate, locale: Locale = Locale.getDefault()): String = when {
        day == today -> "Today"
        day == today.minusDays(1) -> "Yesterday"
        day.year == today.year -> day.format(DateTimeFormatter.ofPattern("EEEE, MMM d", locale))
        else -> day.format(DateTimeFormatter.ofPattern("EEEE, MMM d, yyyy", locale))
    }
}
