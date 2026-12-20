package app.glance.launcher.data.provider

import app.glance.launcher.data.Chapter
import app.glance.launcher.data.LifeCategory
import app.glance.launcher.data.LifeGlance
import app.glance.launcher.data.LifeGlanceData
import app.glance.launcher.data.Milestone
import app.glance.launcher.data.Precision
import java.time.Instant
import org.json.JSONObject

/** lifeGLANCE's launcher snapshot as the launcher's models (its `docs/launcher-integration.md`). */
data class LifeGlanceSnapshot(
    val data: LifeGlanceData,
    val updatedAt: Instant?,
    val handledWrites: List<HandledWrite>,
    val meta: AppMeta = AppMeta.EMPTY,
) {
    /**
     * The writes this snapshot shows as landed: those in the app's ledger, and any milestone
     * created under the write's own id, which outlives the ledger.
     */
    val reflected: Set<String> get() = HashSet<String>().apply {
        handledWrites.forEach { add(it.clientId) }
        data.milestones.forEach { add(it.id) }
    }
}

/**
 * Turns the rows lifeGLANCE's provider serves into the launcher's models. Its `meta` row carries
 * the same freshness fields as the other apps', so [SnapshotParser.appMeta] reads them. Pure over
 * the row text, and a malformed row is skipped, never fatal.
 */
object LifeGlanceParser {

    /**
     * Null when there is no `meta` row: a lifeGLANCE updated but not opened since has a provider
     * and nothing in it, which is no data rather than an empty life.
     */
    fun parse(rows: Map<String, List<String>>): LifeGlanceSnapshot? {
        val meta = rows["meta"]?.firstOrNull()?.let { obj(it) } ?: return null
        val appMeta = SnapshotParser.appMeta(meta)
        val data = LifeGlanceData(
            birthDate = SnapshotParser.date(meta.str("birthDate")),
            milestones = rows.objects("milestones").mapNotNull { milestone(it) },
            chapters = rows.objects("chapters").mapNotNull { chapter(it) },
            categories = rows.objects("categories").mapNotNull { o ->
                val id = o.str("id") ?: return@mapNotNull null
                LifeCategory(id, o.str("label") ?: id, color(o))
            },
        )
        return LifeGlanceSnapshot(data, appMeta.updatedAt, handledWrites(meta), appMeta)
    }

    private fun milestone(o: JSONObject): Milestone? {
        val id = o.str("id") ?: return null
        val date = SnapshotParser.date(o.str("date")) ?: return null
        return Milestone(
            id = id,
            title = o.str("title") ?: "",
            date = date,
            precision = precision(o.str("precision")),
            category = o.str("category") ?: LifeGlance.DEFAULT_CATEGORY,
            colorHex = color(o),
            annual = o.optBoolean("annual", false),
            seriesId = o.str("seriesId"),
        )
    }

    private fun chapter(o: JSONObject): Chapter? {
        val id = o.str("id") ?: return null
        val start = SnapshotParser.date(o.str("start")) ?: return null
        val end = SnapshotParser.date(o.str("end"))
        // A chapter that ends before it starts has no length to draw.
        if (end != null && end.isBefore(start)) return null
        return Chapter(id, o.str("title") ?: "", start, end, color(o), o.str("category"))
    }

    fun precision(value: String?): Precision = when (value) {
        "month" -> Precision.MONTH
        "year" -> Precision.YEAR
        else -> Precision.DAY
    }

    private val HEX = Regex("#[0-9A-Fa-f]{6}")

    /** The app sends resolved hex. Anything else would reach the drawing code as an unreadable colour. */
    private fun color(o: JSONObject): String = o.str("color")?.takeIf { HEX.matches(it) } ?: LifeGlance.AMBER

    private fun handledWrites(meta: JSONObject): List<HandledWrite> {
        val arr = meta.optJSONArray("handledWrites") ?: return emptyList()
        val out = ArrayList<HandledWrite>(arr.length())
        for (i in 0 until arr.length()) {
            val o = arr.optJSONObject(i) ?: continue
            out.add(HandledWrite(o.str("clientId") ?: continue, o.str("action"), o.str("entityId")))
        }
        return out
    }

    private fun obj(json: String): JSONObject? = try { JSONObject(json) } catch (e: Exception) { null }

    private fun Map<String, List<String>>.objects(collection: String): List<JSONObject> = this[collection]?.mapNotNull { obj(it) } ?: emptyList()

    private fun JSONObject.str(key: String): String? = if (!has(key) || isNull(key)) null else optString(key)
}
