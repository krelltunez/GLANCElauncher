package app.glance.launcher.data.provider

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.database.ContentObserver
import android.net.Uri
import android.os.Build
import android.os.Handler
import android.os.Looper
import java.time.Duration

/**
 * The apps, with the authority each serves its launcher snapshot on and the receiver that takes
 * writes. [refreshEvery] is how often a return to the launcher asks the app to confirm its data,
 * and [staleAfter] how old a confirmation may be before the app is called out as stale: a day
 * planner's and a chore list's data moves by the minute, thingGLANCE's by the day (D81).
 */
enum class GlanceApp(
    val packageName: String,
    val authority: String,
    val receiver: String,
    val collections: List<String>,
    val refreshEvery: Duration = Duration.ofMinutes(2),
    val staleAfter: Duration = Duration.ofHours(1),
    /**
     * Those of [collections] a supported build of the app may not serve: its provider answers with
     * no cursor, and the collection is left out of the read rather than failing it.
     */
    val optional: Set<String> = emptySet(),
    /** Whether the app answers `REFRESH`. One that does not is never asked, and its snapshot is as of its last run. */
    val refreshes: Boolean = true,
    /** How long a write waits for the app to reflect it before the launcher gives it up and its own copy snaps back. */
    val writeExpiry: Duration = Duration.ofHours(24),
) {
    DAYGLANCE("com.dayglance.app", "com.dayglance.app.launcher", "com.dayglance.app.launcher.LauncherIntentReceiver",
        // Every collection SnapshotParser.dayGlance reads: one left out here is never queried, and
        // its part of the launcher stays empty with nothing failing (the weather ring did).
        listOf("meta", "tasks", "goals", "projects", "routines", "frames", "dayShape", "weather", "seriesGroups", "missed"),
        // Newer than the rest (dayGLANCE #2593, #2656).
        optional = setOf("seriesGroups", "missed")),
    LASTGLANCE("com.lastglance.app", "com.lastglance.app.launcher", "com.lastglance.app.launcher.LauncherIntentReceiver",
        listOf("meta", "chores", "people")),
    THINGGLANCE("com.thingglance.app", "com.thingglance.app.launcher", "com.thingglance.app.launcher.LauncherIntentReceiver",
        // Every collection ThingGlanceParser reads (thingGLANCE's docs/launcher.md).
        listOf("meta", "attention", "upcoming", "things", "charges"),
        refreshEvery = Duration.ofHours(3), staleAfter = Duration.ofHours(24)),
    LIFEGLANCE("com.lifeglance.app", "com.lifeglance.app.launcher", "com.lifeglance.app.launcher.LauncherIntentReceiver",
        // Every collection LifeGlanceParser reads (lifeGLANCE's docs/launcher-integration.md).
        listOf("meta", "milestones", "chapters", "categories"),
        // It runs only when opened (decision 88). Its dates hardly move, and a captured milestone
        // waits in the app's own queue until then, so neither a quiet month nor a write from weeks
        // ago is a fault.
        staleAfter = Duration.ofDays(30), refreshes = false, writeExpiry = Duration.ofDays(90));

    /** `com.dayglance.app.launcher.COMPLETE` and the like. */
    fun action(name: String): String = "$authority.$name"
}

/**
 * What [app.glance.launcher.data.ProviderRepository] needs from Android, behind an interface so
 * the repository is tested on the JVM with a scripted client. [AndroidGlanceClient] is the real one.
 */
interface GlanceClient {
    /** `knownSigner` exists from Android 12; below that the apps' permission is signature-only and real data is off. */
    val realDataSupported: Boolean

    fun isInstalled(app: GlanceApp): Boolean

    /**
     * Every row of each of [app]'s collections, as the JSON text of its `json` column, or null when
     * the provider cannot be read: the app is not installed, is older than its launcher integration,
     * or refuses the launcher's signature. A collection the app may lack ([GlanceApp.optional])
     * is only missing from the map.
     */
    fun read(app: GlanceApp): Map<String, List<String>>?

    /** Broadcast one launcher write to [app]'s receiver: `payload` JSON and the `clientId` beside it. */
    fun send(app: GlanceApp, action: String, payload: String, clientId: String)

    /** Call [onChange] whenever [app]'s provider notifies; the returned handle stops it. */
    fun observe(app: GlanceApp, onChange: () -> Unit): AutoCloseable
}

/**
 * Every collection of [app] through [query], which answers null for no cursor. One that cannot be
 * read means no live data from the app, unless it is [GlanceApp.optional]: then it is left out.
 */
internal fun readCollections(app: GlanceApp, query: (String) -> List<String>?): Map<String, List<String>>? {
    val out = HashMap<String, List<String>>()
    for (collection in app.collections) {
        // SecurityException (not our signer), IllegalArgumentException (unknown authority) and
        // anything else all mean the same thing to the launcher: the collection is not there.
        val rows = try { query(collection) } catch (e: Exception) { null }
        if (rows != null) out[collection] = rows
        else if (collection !in app.optional) return null
    }
    return out
}

class AndroidGlanceClient(private val context: Context) : GlanceClient {
    override val realDataSupported: Boolean get() = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S

    override fun isInstalled(app: GlanceApp): Boolean = try {
        context.packageManager.getPackageInfo(app.packageName, 0)
        true
    } catch (e: PackageManager.NameNotFoundException) {
        false
    }

    override fun read(app: GlanceApp): Map<String, List<String>>? = readCollections(app) { collection ->
        val uri = Uri.parse("content://${app.authority}/$collection")
        context.contentResolver.query(uri, arrayOf("json"), null, null, null)?.use {
            val col = it.getColumnIndex("json")
            if (col < 0) return@use null
            val rows = ArrayList<String>()
            while (it.moveToNext()) rows.add(it.getString(col))
            rows
        }
    }

    override fun send(app: GlanceApp, action: String, payload: String, clientId: String) {
        val intent = Intent(action)
            .setComponent(ComponentName(app.packageName, app.receiver))
            .putExtra("payload", payload)
            .putExtra("clientId", clientId)
        try {
            context.sendBroadcast(intent)
        } catch (e: Exception) {
            // The outbox keeps the write; it is re-sent on the next tick.
        }
    }

    override fun observe(app: GlanceApp, onChange: () -> Unit): AutoCloseable {
        val observer = object : ContentObserver(Handler(Looper.getMainLooper())) {
            override fun onChange(selfChange: Boolean) = onChange()
        }
        val uri = Uri.parse("content://${app.authority}")
        try {
            context.contentResolver.registerContentObserver(uri, true, observer)
        } catch (e: Exception) {
            return AutoCloseable { }
        }
        return AutoCloseable {
            try { context.contentResolver.unregisterContentObserver(observer) } catch (e: Exception) { /* already gone */ }
        }
    }
}
