package app.glance.launcher.data

import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

/** Planned dates and snoozes, held to lastGLANCE's `utils/choreDue.ts`. */
class ChoreDueTest {
    private val zone = ZoneId.of("America/Denver")
    private fun at(s: String): Instant = java.time.LocalDateTime.parse("2026-$s").atZone(zone).toInstant()
    private fun ratio(c: Chore, now: String) = Cadence.choreRatio(c, at(now), zone)
    private fun state(c: Chore, now: String) = Cadence.state(ratio(c, now))
    private fun due(c: Chore, now: String) = Cadence.formatNextDue(c, at(now), zone)

    private val mop = Chore("c1", "Mop", "Kitchen", targetCadenceDays = 7, lastDoneAt = at("10-01T09:00"))
    private val snoozed = mop.copy(snoozedAt = at("11-01T09:00"), snoozedUntil = at("11-11T09:00"))
    private val gutters = Chore("c2", "Gutters", "Home")

    @Test
    fun `a snoozed chore is not due until the snooze ends`() {
        assertEquals("due now", due(mop, "11-02T09:00"))
        assertEquals("in 9d", due(snoozed, "11-02T09:00"))
        assertEquals(CadenceState.FINE, state(snoozed, "11-02T09:00"))
        assertEquals(CadenceState.DUE_SOON, state(snoozed, "11-09T09:00")) // 8 of 10 days
        assertEquals("due now", due(snoozed, "11-11T09:00"))
        assertEquals(1.0, ratio(snoozed, "11-11T09:00"))
        assertEquals(2.0, ratio(snoozed, "11-18T09:00")) // a cadence late
    }

    @Test
    fun `an all-day plan is due soon on its day and overdue once it is over`() {
        val c = gutters.copy(plannedDay = LocalDate.of(2026, 11, 20), plannedSetAt = at("11-01T09:00"))
        assertEquals("in 18d", due(c, "11-02T09:00"))
        assertEquals("tomorrow", due(c, "11-19T23:00"))
        assertEquals("today", due(c, "11-20T23:59"))
        assertEquals(CadenceState.DUE_SOON, state(c, "11-20T00:00"))
        assertEquals("due now", due(c, "11-21T00:00"))
        assertEquals(2.0, ratio(c, "11-28T00:00")) // a week late
    }

    @Test
    fun `a timed plan is due at its time, and due soon all of its day`() {
        val c = gutters.copy(plannedAt = at("11-02T17:00"), plannedSetAt = at("11-02T08:00"))
        assertEquals("today", due(c, "11-02T08:01"))
        assertEquals(0.75, ratio(c, "11-02T08:01"))
        assertEquals(0.99, ratio(c, "11-02T16:59:59")) // never due early
        assertEquals("due now", due(c, "11-02T17:00"))
    }

    @Test
    fun `without the moment it was set, a plan or snooze is fine until its due day`() {
        val c = snoozed.copy(snoozedAt = null)
        assertEquals(0.0, ratio(c, "11-10T09:00"))
        assertEquals(CadenceState.DUE_SOON, state(c, "11-11T08:00"))
        assertEquals(CadenceState.OVERDUE, state(c, "11-11T09:00"))
    }

    @Test
    fun `a plan goes by no cadence and a snooze by one`() {
        assertNull(ratio(gutters.copy(snoozedUntil = at("11-11T09:00")), "11-02T09:00"))
        assertEquals("due now", due(mop.copy(plannedDay = LocalDate.of(2026, 12, 1)), "11-02T09:00"))
    }

    @Test
    fun `done ends both`() {
        val now = at("11-02T09:00")
        assertEquals(mop.copy(lastDoneAt = now), snoozed.doneAt(now))
        assertEquals(gutters.copy(lastDoneAt = now), gutters.copy(plannedDay = LocalDate.of(2026, 11, 20), plannedSetAt = now).doneAt(now))
    }

    @Test
    fun `pins go by the plan and the snooze`() {
        val now = Instant.now()
        val late = Chore("a", "Late", "Home", targetCadenceDays = 7, lastDoneAt = now.minus(Duration.ofDays(8)), pinned = true)
        val putOff = late.copy(id = "b", name = "Put off", snoozedAt = now, snoozedUntil = now.plus(Duration.ofDays(9)))
        val planned = Chore("c", "Planned", "Home", plannedAt = now.minus(Duration.ofDays(7)), pinned = true)
        assertEquals(listOf("Planned", "Late", "Put off"), Cadence.pinned(listOf(putOff, late, planned), now).map { it.name })
    }
}
