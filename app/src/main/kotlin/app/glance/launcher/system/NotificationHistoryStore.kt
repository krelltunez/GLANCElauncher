package app.glance.launcher.system

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import android.util.Log
import java.io.File
import java.util.concurrent.Executors
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Where notification history is kept: one SQLite table on this device. The file sits in the
 * no-backup directory, so Android's cloud backup and device-to-device transfer never carry it,
 * and the launcher has no INTERNET permission, so nothing in it leaves the phone.
 *
 * Writes run in order on one background thread and never throw to the caller: a full disk costs
 * an entry, not the notification listener. [all] blocks, so call it off the main thread.
 */
class NotificationHistoryStore(context: Context) {
    private val file = File(context.noBackupFilesDir, "notification_history.db")
    private val helper = object : SQLiteOpenHelper(context, file.path, null, 1) {
        override fun onCreate(db: SQLiteDatabase) {
            db.execSQL(
                "CREATE TABLE entries (" +
                    "id INTEGER PRIMARY KEY AUTOINCREMENT, " +
                    "key TEXT NOT NULL, pkg TEXT NOT NULL, posted INTEGER NOT NULL, " +
                    "title TEXT NOT NULL, body TEXT NOT NULL, " +
                    // 1 until the notification is dismissed: NotificationHistory.isRepeat.
                    "showing INTEGER NOT NULL DEFAULT 1)",
            )
            db.execSQL("CREATE INDEX entries_key ON entries (key, showing)")
        }

        override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) = Unit
    }
    private val writer = Executors.newSingleThreadExecutor()
    private var writesSincePrune = 0

    private val _revision = MutableStateFlow(0)
    /** Moves on after every change, so a screen showing the history reads it again. */
    val revision: StateFlow<Int> = _revision.asStateFlow()

    private fun write(what: String, block: (SQLiteDatabase) -> Boolean) {
        writer.execute {
            try {
                if (block(helper.writableDatabase)) _revision.value += 1
            } catch (e: RuntimeException) {
                Log.w(TAG, "Could not $what", e)
            }
        }
    }

    /** Keeps [n] unless it repeats the entry of the same notification that is still showing. */
    fun record(n: HistoryCandidate) = write("keep a notification") { db ->
        val showing = db.rawQuery(
            "SELECT id, pkg, posted, title, body FROM entries WHERE key = ? AND showing = 1 ORDER BY id DESC LIMIT 1", arrayOf(n.key),
        ).use { c -> if (c.moveToFirst()) HistoryEntry(c.getLong(0), c.getString(1), c.getLong(2), c.getString(3), c.getString(4)) else null }
        if (NotificationHistory.isRepeat(showing, n)) return@write false
        db.beginTransaction()
        try {
            // An update replaces what was showing under this key.
            db.execSQL("UPDATE entries SET showing = 0 WHERE key = ? AND showing = 1", arrayOf(n.key))
            db.insert("entries", null, ContentValues().apply {
                put("key", n.key)
                put("pkg", n.packageName)
                put("posted", n.postedAt)
                put("title", n.title)
                put("body", n.text)
            })
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
        if (++writesSincePrune >= PRUNE_EVERY) prune(db)
        true
    }

    /** The notification was dismissed: the same words under its key are news from now on. */
    fun dismissed(key: String) = write("mark a notification dismissed") { db ->
        db.execSQL("UPDATE entries SET showing = 0 WHERE key = ? AND showing = 1", arrayOf(key))
        false
    }

    /**
     * The listener (re)connected and [activeKeys] is everything showing now: whatever else was
     * marked as showing was dismissed while nobody was listening. Old entries go here too.
     */
    fun sync(activeKeys: Set<String>) = write("sync with the active notifications") { db ->
        val stale = db.rawQuery("SELECT DISTINCT key FROM entries WHERE showing = 1", null).use { c ->
            val keys = ArrayList<String>()
            while (c.moveToNext()) c.getString(0).takeIf { it !in activeKeys }?.let { keys += it }
            keys
        }
        for (key in stale) db.execSQL("UPDATE entries SET showing = 0 WHERE key = ?", arrayOf(key))
        prune(db)
    }

    /**
     * Drops what is past its time or over the limit. Called on start, so what was kept ages out
     * also while the listener is not running or history has been turned off since. An install
     * that never kept anything has no file, and this does not make one.
     */
    fun prune() {
        if (file.exists()) write("prune old notifications") { db -> prune(db) }
    }

    private fun prune(db: SQLiteDatabase): Boolean {
        writesSincePrune = 0
        val old = db.delete("entries", "posted < ?", arrayOf(NotificationHistory.cutoff(System.currentTimeMillis()).toString()))
        val over = db.delete(
            "entries", "id NOT IN (SELECT id FROM entries ORDER BY posted DESC, id DESC LIMIT ${NotificationHistory.MAX_ENTRIES})", null,
        )
        return old + over > 0
    }

    fun delete(id: Long) = write("delete a notification") { db -> db.delete("entries", "id = ?", arrayOf(id.toString())) > 0 }

    /** Everything, or only [packageName]'s entries. */
    fun clear(packageName: String? = null) = write("clear the history") { db ->
        if (packageName == null) db.delete("entries", null, null) > 0
        else db.delete("entries", "pkg = ?", arrayOf(packageName)) > 0
    }

    /** Every entry, newest first. Blocking. Empty when the file cannot be read. */
    fun all(): List<HistoryEntry> = try {
        helper.readableDatabase.rawQuery("SELECT id, pkg, posted, title, body FROM entries ORDER BY posted DESC, id DESC", null).use { c ->
            val out = ArrayList<HistoryEntry>(c.count)
            while (c.moveToNext()) out += HistoryEntry(c.getLong(0), c.getString(1), c.getLong(2), c.getString(3), c.getString(4))
            out
        }
    } catch (e: RuntimeException) {
        Log.w(TAG, "Could not read the history", e)
        emptyList()
    }

    private companion object {
        const val TAG = "NotificationHistory"
        const val PRUNE_EVERY = 100
    }
}
