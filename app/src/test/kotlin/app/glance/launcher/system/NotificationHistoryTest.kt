package app.glance.launcher.system

import java.time.LocalDate
import java.util.Locale
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class NotificationHistoryTest {
    private val own = "app.glance.launcher"
    private val chosen = setOf("com.chat", "com.bank")

    private fun posted(
        pkg: String = "com.chat", title: String = "Ana", text: String = "On my way", key: String = "0|$pkg|1",
        ongoing: Boolean = false, groupSummary: Boolean = false, groupHasChildren: Boolean = false,
    ) = HistoryCandidate(key, pkg, 1_000L, title, text, ongoing, groupSummary, groupHasChildren)

    private fun keeps(n: HistoryCandidate, enabled: Boolean = true, apps: Set<String> = chosen) =
        NotificationHistory.keeps(n, enabled, apps, own)

    private fun entry(id: Long, pkg: String, title: String, text: String) = HistoryEntry(id, pkg, id * 1000, title, text)

    @Test fun `a chosen app's notification is kept`() {
        assertTrue(keeps(posted()))
    }

    @Test fun `nothing is kept while history is off, whatever is chosen`() {
        assertFalse(keeps(posted(), enabled = false))
    }

    @Test fun `an app that was not chosen is never kept, and none is chosen to begin with`() {
        assertFalse(keeps(posted(pkg = "com.mail")))
        assertFalse(keeps(posted(), apps = emptySet()))
    }

    @Test fun `the launcher's own notifications are not kept even if it is in the set`() {
        assertFalse(keeps(posted(pkg = own), apps = setOf(own)))
    }

    @Test fun `ongoing notifications (music, navigation, a download) are not kept`() {
        assertFalse(keeps(posted(ongoing = true)))
    }

    @Test fun `a group summary is left to its children, and kept when it stands alone`() {
        assertFalse(keeps(posted(groupSummary = true, groupHasChildren = true)))
        assertTrue(keeps(posted(groupSummary = true, groupHasChildren = false)))
    }

    @Test fun `a notification with nothing to read is not kept, one with only a title or only text is`() {
        assertFalse(keeps(posted(title = "", text = " ")))
        assertTrue(keeps(posted(title = "Ana", text = "")))
        assertTrue(keeps(posted(title = "", text = "On my way")))
    }

    @Test fun `the same words while the notification is still up are a repeat`() {
        val showing = entry(1, "com.chat", "Ana", "On my way")
        assertTrue(NotificationHistory.isRepeat(showing, posted()))
    }

    @Test fun `new words under the same notification are not a repeat`() {
        val showing = entry(1, "com.chat", "Ana", "On my way")
        assertFalse(NotificationHistory.isRepeat(showing, posted(text = "Here")))
        assertFalse(NotificationHistory.isRepeat(showing, posted(title = "Ana (2)")))
    }

    @Test fun `the same words after a dismissal are news`() {
        // Nothing of this notification is showing any more: the store hands in null.
        assertFalse(NotificationHistory.isRepeat(null, posted()))
    }

    @Test fun `text is trimmed and an overlong one is cut`() {
        assertEquals("hello", NotificationHistory.clean("  hello \n"))
        assertEquals("", NotificationHistory.clean(null))
        val long = "x".repeat(NotificationHistory.MAX_TEXT + 50)
        assertEquals(NotificationHistory.MAX_TEXT + 1, NotificationHistory.clean(long).length)
        assertTrue(NotificationHistory.clean(long).endsWith("…"))
    }

    @Test fun `the expanded text is kept when it says more than the collapsed one`() {
        assertEquals("Invoice\nPlease find attached", NotificationHistory.body("Invoice", "Invoice\nPlease find attached"))
        assertEquals("Invoice", NotificationHistory.body("Invoice", null))
        assertEquals("Invoice", NotificationHistory.body("Invoice", ""))
        assertEquals("Long one", NotificationHistory.body(null, "Long one"))
    }

    @Test fun `entries are past their time after thirty days`() {
        val day = 24L * 60 * 60 * 1000
        val now = 100 * day
        assertEquals(70 * day, NotificationHistory.cutoff(now))
    }

    private val entries = listOf(
        entry(4, "com.bank", "Transfer received", "€120.00 from Ana Pérez"),
        entry(3, "com.chat", "Ana", "On my way"),
        entry(2, "com.chat", "Team", "Standup moved to 10"),
        entry(1, "com.bank", "Card payment", "Café Übermut 4,50"),
    )
    private val labels = mapOf("com.bank" to "Sparbank", "com.chat" to "Chat")
    private fun find(query: String, pkg: String? = null) =
        NotificationHistory.filter(entries, query, pkg) { labels[it] ?: it }.map { it.id }

    @Test fun `an empty search shows everything, in the order given`() {
        assertEquals(listOf(4L, 3L, 2L, 1L), find(""))
        assertEquals(listOf(4L, 3L, 2L, 1L), find("   "))
    }

    @Test fun `a search finds words in the title or the text, whatever the case`() {
        assertEquals(listOf(4L, 3L), find("ana"))
        assertEquals(listOf(2L), find("STANDUP"))
    }

    @Test fun `every word must be there, in any order and any field`() {
        assertEquals(listOf(4L), find("ana transfer"))
        assertEquals(emptyList<Long>(), find("ana standup"))
    }

    @Test fun `the app's name is searched too`() {
        assertEquals(listOf(4L, 1L), find("sparbank"))
        assertEquals(listOf(1L), find("sparbank card"))
    }

    @Test fun `letters outside ASCII match whatever the case`() {
        assertEquals(listOf(1L), find("übermut"))
        assertEquals(listOf(4L), find("PÉREZ"))
    }

    @Test fun `one app's entries alone, with or without a search`() {
        assertEquals(listOf(3L, 2L), find("", "com.chat"))
        assertEquals(listOf(3L), find("ana", "com.chat"))
    }

    @Test fun `the chips list apps by how much they have, ties by name`() {
        val more = entries + entry(5, "com.chat", "Ana", "Late")
        assertEquals(listOf("com.chat", "com.bank"), NotificationHistory.packagesByCount(more))
        assertEquals(listOf("com.bank", "com.chat"), NotificationHistory.packagesByCount(entries))
        assertEquals(emptyList<String>(), NotificationHistory.packagesByCount(emptyList()))
    }

    @Test fun `days are headed Today, Yesterday, then the date, with the year once it differs`() {
        val today = LocalDate.of(2026, 12, 6)
        assertEquals("Today", NotificationHistory.dayLabel(today, today, Locale.US))
        assertEquals("Yesterday", NotificationHistory.dayLabel(today.minusDays(1), today, Locale.US))
        assertEquals("Friday, Dec 4", NotificationHistory.dayLabel(today.minusDays(2), today, Locale.US))
        assertEquals("Thursday, Dec 25, 2025", NotificationHistory.dayLabel(LocalDate.of(2025, 12, 25), today, Locale.US))
    }
}
