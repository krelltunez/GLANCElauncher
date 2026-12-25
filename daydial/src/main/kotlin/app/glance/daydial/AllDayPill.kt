package app.glance.daydial

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * The "All Day" pill beside the dial: one wrapping row of all-day items as chips (a 6dp dot in
 * the muted colour plus the title, incomplete first; a missed one is dimmed like a done one and
 * struck through), and a second wrapping row for the
 * deadlines (a rose dot). Each chip is a button; rows wrap rather than truncate, and a chip
 * ellipsises only when its title is longer than the whole row. An item with a
 * [DialBlock.count] shows it whole after the title, which gives way first.
 *
 * With [singleLine] (a phone, where the pill sits under a full-width dial) each row is exactly
 * one line: the chips that fit, then "+N" for the rest, which calls [onMore]. A wrapping pill
 * grew to three or four lines and took that height from the dial. [maxLines] caps a wrapping
 * row the same way, for a host that measures how many lines it has room for.
 *
 * [ink] is the text colour of the surface the pill sits on: [DialColors.Ink] (white) on the dark
 * face, the host's text colour on a light one. A dark [ink] also deepens the all-day dots, which
 * are muted for the dark face and wash out on light.
 */
@Composable
fun AllDayPill(
    items: List<DialBlock>,
    modifier: Modifier = Modifier,
    deadlines: List<DialBlock> = emptyList(),
    title: String? = null,
    maxChips: Int = 8,
    sans: FontFamily = FontFamily.Default,
    /** Looser padding and row spacing when the host has height to spare. */
    roomy: Boolean = false,
    singleLine: Boolean = false,
    /** Lines each wrapping row may take; past it, "+N" (which calls [onMore]) stands for the rest. */
    maxLines: Int = Int.MAX_VALUE,
    onMore: (() -> Unit)? = null,
    ink: Color = DialColors.Ink,
    onItemTap: (DialBlock) -> Unit = {},
) {
    val onLight = ink.luminance() < 0.5f
    val sorted = items.filter { it.isAllDay }.sortedBy { it.completed || it.skipped }
    Column(
        modifier
            .background(ink.copy(alpha = 0.04f), RoundedCornerShape(16.dp))
            .padding(horizontal = 14.dp, vertical = if (roomy) 12.dp else 8.dp),
        verticalArrangement = Arrangement.spacedBy(if (roomy) 8.dp else 4.dp),
    ) {
        if (title != null) {
            Text(
                title.uppercase(),
                color = ink.copy(alpha = 0.45f),
                fontSize = 11.sp,
                fontFamily = sans,
                letterSpacing = 1.sp,
                modifier = Modifier.padding(bottom = 2.dp),
            )
        }
        ChipRow(
            glyph = DialGlyphs.CalendarDays, glyphLabel = "All day",
            chips = sorted.take(maxChips), overflow = sorted.size - minOf(sorted.size, maxChips),
            empty = "Nothing all day", dotFor = { if (onLight) DialGeometry.deepenColor(it.color) else DialGeometry.muteColor(it.color) },
            sans = sans, ink = ink, onItemTap = onItemTap, singleLine = singleLine, maxLines = maxLines, onMore = onMore,
        )
        ChipRow(
            glyph = DialGlyphs.CalendarClock, glyphLabel = "Deadlines",
            chips = deadlines.take(maxChips), overflow = deadlines.size - minOf(deadlines.size, maxChips),
            empty = "No deadlines this week", dotFor = { Color(0xFFFB7185) },
            sans = sans, ink = ink, onItemTap = onItemTap, singleLine = singleLine, maxLines = maxLines, onMore = onMore,
        )
    }
}

@Composable
private fun ChipRow(
    glyph: ImageVector,
    glyphLabel: String,
    chips: List<DialBlock>,
    overflow: Int,
    empty: String,
    dotFor: (DialBlock) -> Color,
    sans: FontFamily,
    ink: Color,
    onItemTap: (DialBlock) -> Unit,
    singleLine: Boolean = false,
    maxLines: Int = Int.MAX_VALUE,
    onMore: (() -> Unit)? = null,
) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Top) {
        Icon(
            glyph, contentDescription = glyphLabel, tint = ink.copy(alpha = 0.45f),
            modifier = Modifier.padding(top = 3.dp).size(15.dp),
        )
        Spacer(Modifier.width(10.dp))
        if (chips.isEmpty()) {
            Text(empty, color = ink.copy(alpha = 0.35f), fontSize = 14.sp, fontFamily = sans, modifier = Modifier.padding(vertical = 2.dp))
            return@Row
        }
        // The phone's one line caps each chip so several share it; a wrapping row lets a chip
        // take the whole row before it ellipsises.
        ChipLines(
            items = chips,
            extra = overflow,
            maxLines = if (singleLine) 1 else maxLines,
            chip = { b -> Chip(b, dotFor, sans, ink, onItemTap, capped = singleLine) },
            more = { n -> MoreLabel(n, sans, ink, onMore) },
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

@Composable
private fun Chip(b: DialBlock, dotFor: (DialBlock) -> Color, sans: FontFamily, ink: Color, onItemTap: (DialBlock) -> Unit, capped: Boolean) {
    Row(
        Modifier.clickable { onItemTap(b) }.padding(vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(6.dp).background(dotFor(b), CircleShape))
        Spacer(Modifier.width(6.dp))
        val alpha = if (b.completed || b.skipped) 0.4f else 0.85f
        val cap = if (capped) Modifier.widthIn(max = 200.dp) else Modifier
        val count = b.count
        val title = if (count == null) titleWithoutTags(b.title) else b.title
        // Struck through says nothing to a screen reader.
        val said = if (b.skipped) Modifier.semantics { contentDescription = "$title, ${b.skippedWord}" } else Modifier
        Text(
            title,
            textDecoration = if (b.skipped) TextDecoration.LineThrough else null,
            color = ink.copy(alpha = alpha),
            fontSize = 14.sp,
            fontFamily = sans,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            // Weighted, the title is measured after the count and takes what that leaves.
            modifier = (if (count == null) cap else Modifier.weight(1f, fill = false).then(cap)).then(said),
        )
        if (count != null) {
            Spacer(Modifier.width(6.dp))
            Text(count, color = ink.copy(alpha = alpha * 0.75f), fontSize = 14.sp, fontFamily = sans, maxLines = 1, softWrap = false)
        }
    }
}

@Composable
private fun MoreLabel(n: Int, sans: FontFamily, ink: Color, onMore: (() -> Unit)?) {
    Text(
        "+$n", color = ink.copy(alpha = 0.55f), fontSize = 12.sp, fontFamily = sans,
        modifier = (if (onMore != null) Modifier.clickable(onClick = onMore) else Modifier).padding(vertical = 2.dp, horizontal = 2.dp),
    )
}

/**
 * Chips wrapping onto at most [maxLines] lines: as many as fit in order, then "+N" for every
 * chip that did not plus [extra] (those already past the pill's chip limit). The first chip
 * always shows, ellipsised to the row, so a row is never only "+N".
 *
 * A plain [Layout], not a SubcomposeLayout: the portrait tablet sizes the pill's row with
 * `IntrinsicSize.Max`, and a SubcomposeLayout cannot answer intrinsic measurements (it threw).
 * So every "+N" the row could need is composed up front, and only the one that fits is placed.
 *
 * Each slot is handed its item, never an index into [items]: when a day with fewer chips
 * replaces one with more, the old slots past the new end are recomposed once, with the updated
 * [chip], before the layout drops them, and an index would read past the new list (the crash
 * paging the dial from a day with two all-day items to one with one).
 */
@Composable
private fun <T> ChipLines(
    items: List<T>,
    extra: Int,
    maxLines: Int,
    chip: @Composable (T) -> Unit,
    more: @Composable (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    // Hidden counts run from [extra] (every chip shows) to items.size - 1 + extra (only the first).
    val mostHidden = (items.size - 1 + extra).coerceAtLeast(0)
    Layout(
        contents = listOf(
            { for (item in items) chip(item) },
            { for (n in 1..mostHidden) more(n) },
        ),
        modifier = modifier,
    ) { (chipMeasurables, moreMeasurables), constraints ->
        val gap = 12.dp.roundToPx()
        val lineGap = 2.dp.roundToPx()
        val loose = constraints.copy(minWidth = 0, minHeight = 0)
        val placeables = chipMeasurables.map { it.measure(loose) }
        val morePlaceables = moreMeasurables.map { it.measure(loose) }
        val moreWidth = { n: Int -> if (n <= 0) 0 else morePlaceables[n - 1].width }
        // Unbounded (an intrinsic-width query): everything on one line.
        val available = if (constraints.hasBoundedWidth) constraints.maxWidth else Int.MAX_VALUE
        val shown = ChipFit.shown(placeables.map { it.width }, extra, available, gap, maxLines, moreWidth)
        val hidden = items.size - shown + extra
        val pieces = placeables.take(shown) + listOfNotNull(morePlaceables.getOrNull(hidden - 1))
        val lines = ChipFit.lines(pieces.map { it.width }, available, gap, maxLines)
        var from = 0
        val lineHeights = lines.map { n -> pieces.subList(from, from + n).maxOf { it.height }.also { from += n } }
        val height = lineHeights.sum() + lineGap * (lines.size - 1).coerceAtLeast(0)
        val width = if (constraints.hasBoundedWidth) constraints.maxWidth else pieces.sumOf { it.width } + gap * (pieces.size - 1).coerceAtLeast(0)
        layout(width.coerceAtLeast(constraints.minWidth), height.coerceIn(constraints.minHeight, constraints.maxHeight)) {
            var i = 0
            var y = 0
            lines.forEachIndexed { line, n ->
                var x = 0
                repeat(n) {
                    val p = pieces[i++]
                    p.place(x, y + (lineHeights[line] - p.height) / 2)
                    x += p.width + gap
                }
                y += lineHeights[line] + lineGap
            }
        }
    }
}

/** How chips wrap, and how many fit in a capped number of lines. Pure, for [ChipLines]. */
object ChipFit {
    /**
     * Pieces of [widths] laid greedily into lines of [available] with [gap] between them, as
     * the count on each line. A piece wider than a line has one to itself; past [maxLines] the
     * rest stay on the last line.
     */
    fun lines(widths: List<Int>, available: Int, gap: Int, maxLines: Int = Int.MAX_VALUE): List<Int> {
        val lines = mutableListOf<Int>()
        var x = 0
        for (w in widths) {
            if (lines.isEmpty() || (x + gap + w > available && lines.size < maxLines)) {
                lines += 1
                x = w
            } else {
                lines[lines.lastIndex] = lines.last() + 1
                x += gap + w
            }
        }
        return lines
    }

    /**
     * The count of leading chips (of [widths]) that fit in [maxLines] lines of [available],
     * leaving room for "+N" whenever anything is hidden ([moreWidth] of the hidden count, 0 for
     * none). At least one when there are any chips.
     */
    fun shown(widths: List<Int>, extra: Int, available: Int, gap: Int, maxLines: Int, moreWidth: (Int) -> Int): Int {
        if (widths.isEmpty()) return 0
        for (k in widths.size downTo 1) {
            val hidden = widths.size - k + extra
            val pieces = if (hidden > 0) widths.take(k) + moreWidth(hidden) else widths.take(k)
            if (lines(pieces, available, gap).size <= maxLines) return k
        }
        return 1
    }
}

/** The phone pill's one-line rows: [ChipFit.shown] with one line. */
object OneLineFit {
    fun shown(widths: List<Int>, extra: Int, available: Int, gap: Int, moreWidth: (Int) -> Int): Int =
        ChipFit.shown(widths, extra, available, gap, maxLines = 1, moreWidth = moreWidth)
}
