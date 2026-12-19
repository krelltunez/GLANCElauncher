package app.glance.launcher.ui.planning

import app.glance.launcher.data.Availability
import app.glance.launcher.data.DataSource
import app.glance.launcher.data.provider.GlanceApp

/**
 * Which pages the launcher has and in what order (D80, D88): the planning pages, one per app,
 * each a swipe further left of Home; Home; and lifeGLANCE's page one swipe right of it. Pure, so
 * the order is tested on the JVM; `LauncherRoot` lays the pager out from it and the page
 * indicator draws its dots from it.
 *
 * Pager indices count from the right, since the pager is laid out in reverse (`reverseLayout`):
 * Home is 0 and the app nearest it 1, or, with lifeGLANCE's page there, that page is 0, Home 1
 * and the apps from 2. So an app that joins the far end takes a new highest index and moves
 * nothing. lifeGLANCE's page coming or going does move every index, Home's with them, which is
 * why each page has a stable [key]: the pager finds the page it was showing by its key while it
 * measures, before anything is drawn. Nothing may hold an index across a change of [apps].
 */
object PlanningPages {
    /** Home's pager index: the start page, and where Home and Back return. */
    fun home(apps: List<GlanceApp>): Int = if (GlanceApp.LIFEGLANCE in apps) 1 else 0

    /**
     * The apps with a page: lifeGLANCE's first, if it has one, then the planning pages, nearest
     * Home first. dayGLANCE and lastGLANCE always have one
     * (an app that is not installed shows its demo data). thingGLANCE is optional and has a page
     * only while its own data can be read, or under the screenshot demo: there is no demo page
     * for an app the user does not have (D81). It is the last of the list, so it comes and goes
     * without any other page moving. lifeGLANCE is optional in the same way.
     */
    fun apps(availability: Availability): List<GlanceApp> = buildList {
        if (availability.lifeGlanceShown) add(GlanceApp.LIFEGLANCE)
        add(GlanceApp.DAYGLANCE)
        add(GlanceApp.LASTGLANCE)
        if (availability.thingGlance == DataSource.LIVE || availability.demoForced) add(GlanceApp.THINGGLANCE)
    }

    /** How many pages the pager has: Home and one per app. */
    fun count(apps: List<GlanceApp>): Int = apps.size + 1

    /** [app]'s pager index, or null when it has no page. */
    fun indexOf(app: GlanceApp, apps: List<GlanceApp>): Int? =
        apps.indexOf(app).takeIf { it >= 0 }?.let { if (it < home(apps)) it else it + 1 }

    /** The app whose page is at pager [index]; null on Home and past either end. */
    fun appAt(index: Int, apps: List<GlanceApp>): GlanceApp? {
        val home = home(apps)
        return if (index == home) null else apps.getOrNull(if (index < home) index else index - 1)
    }

    /** A page's identity for the pager, the same wherever the page sits: "home" or the app's name. */
    fun key(index: Int, apps: List<GlanceApp>): String = appAt(index, apps)?.name ?: "home"

    /** The planning apps as their pages sit on screen, furthest from Home first; Home follows the last. */
    fun leftOfHome(apps: List<GlanceApp>): List<GlanceApp> = apps.drop(home(apps)).asReversed()

    /** The apps whose pages follow Home: lifeGLANCE, or none. */
    fun rightOfHome(apps: List<GlanceApp>): List<GlanceApp> = apps.take(home(apps))

    /** The app's name as the launcher writes it, for labels and content descriptions. */
    fun name(app: GlanceApp): String = when (app) {
        GlanceApp.DAYGLANCE -> "dayGLANCE"
        GlanceApp.LASTGLANCE -> "lastGLANCE"
        GlanceApp.THINGGLANCE -> "thingGLANCE"
        GlanceApp.LIFEGLANCE -> "lifeGLANCE"
    }
}
