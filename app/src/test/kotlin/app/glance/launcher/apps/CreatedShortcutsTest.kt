package app.glance.launcher.apps

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** Shortcuts made in an app's own picker, which the launcher keeps itself. */
class CreatedShortcutsTest {
    private val tasker = AppEntry("Tasker", "net.dinglisch.android.taskerm", "Main")
    private val lights = CreatedShortcut("glance-created:1", "Lights \"off\"\nnow", tasker.packageName, "id:5#Intent;action=RUN;end", "aWNvbg==")
    private val scene = CreatedShortcut("glance-created:2", "Movie", tasker.packageName, "#Intent;action=RUN;end")
    private val labels = mapOf(tasker.packageName to tasker.label)

    @Test
    fun `the stored list round-trips, with and without an icon`() {
        assertEquals(listOf(lights, scene), CreatedShortcuts.parse(CreatedShortcuts.serialise(listOf(lights, scene))))
        assertEquals(emptyList<CreatedShortcut>(), CreatedShortcuts.parse("[]"))
    }

    @Test
    fun `a damaged entry is dropped alone, and what is no list is refused`() {
        val text = """[7, {"id":"glance-created:3"}, {"id":"theirs","label":"x","package":"p","intent":"i"},
            {"id":"glance-created:2","label":"Movie","package":"${tasker.packageName}","intent":"#Intent;action=RUN;end"}]"""
        assertEquals(listOf(scene), CreatedShortcuts.parse(text))
        assertNull(CreatedShortcuts.parse("nope"))
        assertNull(CreatedShortcuts.parse("{}"))
    }

    @Test
    fun `a created shortcut resolves as a Home pin, and goes with its app`() {
        val shortcuts = CreatedShortcuts.toAppShortcuts(listOf(lights, scene), labels)
        val pins = Pins.resolve(listOf(scene.pinKey, tasker.key), listOf(tasker), shortcuts)
        assertEquals(listOf("Movie", "Tasker"), pins.map { it.label })
        assertEquals(emptyList<AppShortcut>(), CreatedShortcuts.toAppShortcuts(listOf(scene), emptyMap()))
    }

    @Test
    fun `it is not among the actions the app itself lists on a long-press`() {
        val shortcuts = CreatedShortcuts.toAppShortcuts(listOf(scene), labels)
        assertEquals(emptyList<AppShortcut>(), ShortcutMenu.forApp(shortcuts, tasker.packageName))
    }

    @Test
    fun `Android is never asked to pin one`() {
        val keys = listOf(scene.pinKey, Pins.keyOf(tasker.packageName, "theirs"))
        assertEquals(mapOf(tasker.packageName to setOf("theirs")), Pins.pinChanges(keys, emptyMap()))
        assertEquals(emptyMap<String, Set<String>>(), Pins.pinChanges(listOf(scene.pinKey), emptyMap()))
    }

    @Test
    fun `one taken off Home is let go`() {
        assertEquals(listOf(scene), CreatedShortcuts.keepPinned(listOf(lights, scene), listOf(tasker.key, scene.pinKey)))
    }
}
