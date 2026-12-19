package app.glance.launcher.data.provider

import app.glance.launcher.data.LifeGlance
import app.glance.launcher.data.Precision
import java.time.Instant
import java.time.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** Rows as lifeGLANCE's `launcherSnapshot.js` writes them. */
class LifeGlanceParserTest {
    private val rows = mapOf(
        "meta" to listOf("""{"version":1,"updatedAt":"2026-12-18T15:00:00.000Z","timezone":"America/Denver","today":"2026-12-18","birthDate":"1974-09-13",
            "handledWrites":[{"clientId":"w1","action":"CREATE","entityId":"w1","at":"2026-12-18T14:00:00.000Z"}],"checkedAt":"2026-12-18T15:10:00.000Z","syncedAt":null,"rendererAlive":true}"""),
        "milestones" to listOf(
            """{"id":"m1","title":"Moved","date":"2020-11-08","precision":"day","category":"personal","color":"#C8A96E","annual":false,"seriesId":null,"updatedAt":"x"}""",
            """{"id":"m2","title":"Thesis","date":"1999-12-15","precision":"month","category":"education","color":"#9370DB"}""",
            """{"id":"m3","title":"Wedding","date":"2027-01-20","precision":"day","category":"family","color":"#E85D75","annual":true,"seriesId":"s1"}""",
            """{"id":"m4","title":"Odd colour","date":"2001-01-01","precision":"year","color":"var(--purple)"}""",
            """{"id":"m5","title":"No date"}""", "not json",
        ),
        "chapters" to listOf(
            """{"id":"c1","title":"Coast","start":"2020-11-08","end":null,"color":"#38B2AC","category":null}""",
            """{"id":"c2","title":"School","start":"1996-09-01","end":"1999-12-15","color":"#9370DB","category":"education"}""",
            """{"id":"c3","title":"Backwards","start":"2020-01-01","end":"2019-01-01","color":"#9370DB"}""",
        ),
        "categories" to listOf("""{"id":"personal","label":"Personal","color":"#C8A96E"}"""),
    )

    @Test
    fun `a life comes across with its precision, series and colours`() {
        val s = LifeGlanceParser.parse(rows)!!
        assertEquals(LocalDate.of(1974, 9, 13), s.data.birthDate)
        assertEquals(listOf("m1", "m2", "m3", "m4"), s.data.milestones.map { it.id })
        assertEquals(listOf(Precision.DAY, Precision.MONTH, Precision.DAY, Precision.YEAR), s.data.milestones.map { it.precision })
        assertEquals(listOf(null, null, "s1", null), s.data.milestones.map { it.seriesId })
        assertTrue(s.data.milestones[2].annual)
        // Only a hex reaches the drawing code.
        assertEquals(LifeGlance.AMBER, s.data.milestones[3].colorHex)
        assertEquals(listOf("c1", "c2"), s.data.chapters.map { it.id })
        assertNull(s.data.chapters[0].end)
        assertNull(s.data.chapters[0].category)
        assertEquals("Personal", s.data.categories.single().label)
        assertEquals(Instant.parse("2026-12-18T15:00:00Z"), s.updatedAt)
        assertEquals(Instant.parse("2026-12-18T15:10:00Z"), s.meta.checkedAt)
        assertNull(s.meta.syncedAt)
    }

    @Test
    fun `a write has landed when the ledger or a milestone carries its id`() {
        assertEquals(setOf("w1", "m1", "m2", "m3", "m4"), LifeGlanceParser.parse(rows)!!.reflected)
    }

    @Test
    fun `an app that has shared nothing yet is no data, and one with an empty timeline is an empty life`() {
        assertNull(LifeGlanceParser.parse(mapOf("meta" to emptyList(), "milestones" to emptyList(), "chapters" to emptyList(), "categories" to emptyList())))
        val empty = LifeGlanceParser.parse(mapOf("meta" to listOf("""{"version":1,"birthDate":null}""")))!!
        assertNull(empty.data.birthDate)
        assertEquals(emptyList(), empty.data.milestones)
    }
}
