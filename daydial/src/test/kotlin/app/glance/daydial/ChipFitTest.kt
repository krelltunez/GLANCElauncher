package app.glance.daydial

import org.junit.Assert.assertEquals
import org.junit.Test

/** The tablet pill's wrapping rows, capped at a number of lines. */
class ChipFitTest {
    private val more = { n: Int -> 20 + n.toString().length * 6 } // "+3" is 26 wide

    @Test
    fun `chips wrap greedily, and a wide chip has a line to itself`() {
        assertEquals(listOf(2, 1), ChipFit.lines(listOf(60, 60, 60), available = 130, gap = 10))
        assertEquals(listOf(1, 1, 1), ChipFit.lines(listOf(60, 300, 60), available = 130, gap = 10))
    }

    @Test
    fun `past the cap the rest stay on the last line`() {
        assertEquals(listOf(1, 2), ChipFit.lines(listOf(100, 100, 26), available = 100, gap = 10, maxLines = 2))
    }

    @Test
    fun `everything shows when it fits the cap`() {
        assertEquals(7, ChipFit.shown(List(7) { 100 }, extra = 0, available = 100, gap = 10, maxLines = 7, moreWidth = more))
    }

    @Test
    fun `one deadline per line, capped at three, leaves two and a +N`() {
        // Seven full-width deadlines in three lines: two of them, then "+5" on its own line.
        assertEquals(2, ChipFit.shown(List(7) { 100 }, extra = 0, available = 100, gap = 10, maxLines = 3, moreWidth = more))
    }

    @Test
    fun `the +N shares the last line when there is room`() {
        // 60 + 10 + 26 fits a line of 100, so three lines hold three chips and "+4".
        assertEquals(3, ChipFit.shown(List(7) { 60 }, extra = 0, available = 100, gap = 10, maxLines = 3, moreWidth = more))
    }

    @Test
    fun `one line matches the phone's fit`() {
        assertEquals(2, ChipFit.shown(listOf(60, 60, 60), extra = 0, available = 199, gap = 10, maxLines = 1, moreWidth = more))
        assertEquals(1, ChipFit.shown(listOf(300, 60), extra = 0, available = 100, gap = 10, maxLines = 1, moreWidth = more))
    }
}
