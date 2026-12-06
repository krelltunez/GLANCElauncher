package app.glance.launcher.ui.search

import kotlin.test.Test
import kotlin.test.assertEquals

class SuggestedAppsTest {
    @Test
    fun `a phone and a tablet in portrait show four, a tablet in landscape eight`() {
        assertEquals(4, SuggestedApps.count(360))
        assertEquals(4, SuggestedApps.count(412))
        assertEquals(4, SuggestedApps.count(800))
        assertEquals(4, SuggestedApps.count(959))
        assertEquals(8, SuggestedApps.count(960))
        assertEquals(8, SuggestedApps.count(1280))
    }
}
