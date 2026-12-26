package app.glance.launcher.apps

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.LauncherApps
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.drawable.BitmapDrawable
import android.graphics.drawable.Drawable
import android.os.Bundle
import android.util.Base64
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.result.ActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.IntentCompat
import app.glance.launcher.LauncherApp
import java.io.ByteArrayOutputStream
import java.util.UUID

/**
 * Runs one app's own shortcut picker (`ACTION_CREATE_SHORTCUT`: Tasker's task list) and puts what
 * the user made there at the end of Home's pinned row. It draws nothing itself. An activity of
 * its own because HOME is `stateNotNeeded`: the system may drop that one while the picker is up,
 * and the answer with it.
 */
class CreateShortcutActivity : ComponentActivity() {
    private val picker = registerForActivityResult(ActivityResultContracts.StartActivityForResult(), ::onPicked)

    private val creator: ComponentName? get() = intent.getStringExtra(EXTRA_CREATOR)?.let(ComponentName::unflattenFromString)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // Recreated with the picker still up: its answer is on the way.
        if (savedInstanceState != null) return
        val component = creator
        if (component == null) {
            finish()
            return
        }
        try {
            picker.launch(Intent(Intent.ACTION_CREATE_SHORTCUT).setComponent(component))
        } catch (e: Exception) {
            // Gone since it was listed, or it will not open for another app.
            say("That app did not open its shortcuts")
            finish()
        }
    }

    private fun onPicked(result: ActivityResult) {
        val data = result.data
        val packageName = creator?.packageName
        if (result.resultCode == RESULT_OK && packageName != null) {
            val label = data?.let { runCatching { add(it, packageName) }.getOrNull() }
            say(if (label != null) "Added to Home: $label" else "That app gave no shortcut to add")
        }
        finish()
    }

    /** Puts the shortcut in [data] on Home and returns its label, or null when there is none to add. */
    private fun add(data: Intent, packageName: String): String? {
        val graph = (application as LauncherApp).graph
        // The newer answer, a request for a shortcut Android itself keeps, as "Add to Home screen" sends.
        val request = getSystemService(LauncherApps::class.java).getPinItemRequest(data)
        if (request != null) {
            val info = request.takeIf { it.requestType == LauncherApps.PinItemRequest.REQUEST_TYPE_SHORTCUT }?.shortcutInfo ?: return null
            if (!request.isValid || !request.accept()) return null
            graph.prefs.addHomePin(Pins.keyOf(info.`package`, info.id))
            graph.apps.refreshShortcuts()
            return (info.longLabel?.takeIf { it.isNotBlank() } ?: info.shortLabel).toString()
        }
        // The older one: the parts of a shortcut, for the launcher to keep.
        @Suppress("DEPRECATION")
        val target = IntentCompat.getParcelableExtra(data, Intent.EXTRA_SHORTCUT_INTENT, Intent::class.java) ?: return null
        @Suppress("DEPRECATION")
        val name = data.getCharSequenceExtra(Intent.EXTRA_SHORTCUT_NAME)?.toString()?.trim()?.takeIf { it.isNotEmpty() }
        val shortcut = CreatedShortcut(
            id = CreatedShortcuts.ID_PREFIX + UUID.randomUUID(),
            label = name ?: graph.apps.apps.value.firstOrNull { it.packageName == packageName }?.label ?: return null,
            packageName = packageName,
            intentUri = target.toUri(0),
            iconPng = runCatching { iconOf(data)?.let(::encodePng) }.getOrNull(),
        )
        graph.prefs.addCreatedShortcut(shortcut)
        return shortcut.label
    }

    /** The icon the app sent: a bitmap, or the name of one of its drawables. */
    @Suppress("DEPRECATION")
    private fun iconOf(data: Intent): Drawable? {
        IntentCompat.getParcelableExtra(data, Intent.EXTRA_SHORTCUT_ICON, Bitmap::class.java)?.let { sent ->
            // A hardware bitmap cannot be drawn on a software canvas.
            val bitmap = if (sent.config == Bitmap.Config.HARDWARE) sent.copy(Bitmap.Config.ARGB_8888, false) else sent
            return BitmapDrawable(resources, bitmap)
        }
        val res = IntentCompat.getParcelableExtra(data, Intent.EXTRA_SHORTCUT_ICON_RESOURCE, Intent.ShortcutIconResource::class.java) ?: return null
        val theirs = packageManager.getResourcesForApplication(res.packageName)
        val id = theirs.getIdentifier(res.resourceName, null, null)
        return if (id == 0) null else theirs.getDrawableForDensity(id, resources.displayMetrics.densityDpi, null)
    }

    /** [drawable] fitted in the middle of an [ICON_PX] square: stored with the settings, so kept small. */
    private fun encodePng(drawable: Drawable): String {
        val w = drawable.intrinsicWidth.takeIf { it > 0 } ?: ICON_PX
        val h = drawable.intrinsicHeight.takeIf { it > 0 } ?: ICON_PX
        val scale = ICON_PX.toFloat() / maxOf(w, h)
        val dw = (w * scale).toInt().coerceAtLeast(1)
        val dh = (h * scale).toInt().coerceAtLeast(1)
        val left = (ICON_PX - dw) / 2
        val top = (ICON_PX - dh) / 2
        val bitmap = Bitmap.createBitmap(ICON_PX, ICON_PX, Bitmap.Config.ARGB_8888)
        drawable.setBounds(left, top, left + dw, top + dh)
        drawable.draw(Canvas(bitmap))
        val out = ByteArrayOutputStream()
        bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)
        return Base64.encodeToString(out.toByteArray(), Base64.NO_WRAP)
    }

    private fun say(text: String) = Toast.makeText(applicationContext, text, Toast.LENGTH_SHORT).show()

    companion object {
        private const val EXTRA_CREATOR = "creator"
        private const val ICON_PX = 144

        /** Opens [creator]'s picker over the launcher. [context] is the launcher's activity, so Home still closes it. */
        fun start(context: Context, creator: ShortcutCreator) {
            context.startActivity(
                Intent(context, CreateShortcutActivity::class.java)
                    .putExtra(EXTRA_CREATOR, ComponentName(creator.app.packageName, creator.className).flattenToString()),
            )
        }
    }
}
