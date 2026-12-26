package app.glance.launcher.apps

import org.json.JSONArray
import org.json.JSONObject

/**
 * A shortcut the user made in an app's own picker (`ACTION_CREATE_SHORTCUT`: a Tasker task), in
 * the form where the app hands back a name, an intent and an icon and the launcher keeps them.
 * Android knows nothing of it, unlike a pinned `ShortcutInfo`. Pure, tested on the JVM.
 *
 * @param id [CreatedShortcuts.ID_PREFIX] and a random part, unique on this device
 * @param packageName the app whose picker made it
 * @param intentUri what a tap starts, as `Intent.toUri` writes it
 * @param iconPng the icon as a base64 PNG, or null to show the app's own
 */
data class CreatedShortcut(
    val id: String,
    val label: String,
    val packageName: String,
    val intentUri: String,
    val iconPng: String? = null,
) {
    /** The key in [app.glance.launcher.prefs.LauncherPrefs.homePins]. */
    val pinKey: String get() = Pins.keyOf(packageName, id)
}

object CreatedShortcuts {
    /** Marks the ids the launcher made itself, which Android's own pin list must not be told of. */
    const val ID_PREFIX = "glance-created:"

    fun isCreated(shortcutId: String): Boolean = shortcutId.startsWith(ID_PREFIX)

    /** [created] as search, the pinned row and the menus take shortcuts; those of an app that is gone are left out. */
    fun toAppShortcuts(created: List<CreatedShortcut>, appLabels: Map<String, String>): List<AppShortcut> =
        created.mapNotNull { s ->
            val appLabel = appLabels[s.packageName] ?: return@mapNotNull null
            AppShortcut(packageName = s.packageName, id = s.id, shortLabel = s.label, appLabel = appLabel, listed = false)
        }

    /** A created shortcut lives as long as its Home pin: the ones [homeKeys] still holds. */
    fun keepPinned(created: List<CreatedShortcut>, homeKeys: List<String>): List<CreatedShortcut> {
        val keys = homeKeys.toHashSet()
        return created.filter { it.pinKey in keys }
    }

    fun serialise(created: List<CreatedShortcut>): String {
        val arr = JSONArray()
        for (s in created) {
            arr.put(
                JSONObject()
                    .put("id", s.id)
                    .put("label", s.label)
                    .put("package", s.packageName)
                    .put("intent", s.intentUri)
                    .apply { s.iconPng?.let { put("icon", it) } },
            )
        }
        return arr.toString()
    }

    /** The stored list, without any entry that is damaged; null when [text] is not such a list at all. */
    fun parse(text: String): List<CreatedShortcut>? {
        val arr = runCatching { JSONArray(text) }.getOrNull() ?: return null
        return (0 until arr.length()).mapNotNull { i ->
            val o = arr.optJSONObject(i) ?: return@mapNotNull null
            fun field(name: String) = (o.opt(name) as? String)?.takeIf { it.isNotBlank() }
            CreatedShortcut(
                id = field("id")?.takeIf(::isCreated) ?: return@mapNotNull null,
                label = field("label") ?: return@mapNotNull null,
                packageName = field("package") ?: return@mapNotNull null,
                intentUri = field("intent") ?: return@mapNotNull null,
                iconPng = field("icon"),
            )
        }.distinctBy { it.id }
    }
}
