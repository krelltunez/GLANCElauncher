package app.glance.lifedial

import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.Color
import java.time.LocalDate

/** A stretch of the user's life. A null [end] is ongoing; a set one is its last day, and can be ahead. */
@Immutable
data class LifeDialChapter(val id: String, val title: String, val start: LocalDate, val end: LocalDate?, val color: Color)

/**
 * A moment on the ring. [wholeMonth] is one dated by its month alone, which the ring draws across
 * the month. [dateText] and [distance] are what the hub says of it once touched, in the host's
 * words: "November 29, 2026", "19 days ago".
 */
@Immutable
data class LifeDialMilestone(
    val id: String,
    val title: String,
    val date: LocalDate,
    val wholeMonth: Boolean,
    val color: Color,
    val dateText: String = "",
    val distance: String = "",
)

/** What the middle of the dial says, in the host's words; a null line is left out. */
@Immutable
data class LifeDialHub(
    /** "52 YEARS OLD". */
    val age: String?,
    /** Today, under the year: "December 20". */
    val date: String? = null,
    /** The chapter the user is in, and how long it has run. */
    val chapterId: String? = null,
    val chapterTitle: String? = null,
    val chapterLength: String? = null,
    /** "74 days left in the year". */
    val footer: String? = null,
    /** Under a touched milestone, which a tap on the hub opens: "Open in lifeGLANCE". */
    val openLabel: String? = null,
)

/**
 * Everything the Life Dial draws. The year is [today]'s; chapters and milestones that do not touch
 * it are ignored, so the host may pass all it has. A milestone dated by its year alone has no
 * place on the ring, and the host leaves it out.
 */
@Immutable
data class LifeDialState(
    val today: LocalDate,
    val chapters: List<LifeDialChapter> = emptyList(),
    val milestones: List<LifeDialMilestone> = emptyList(),
    val hub: LifeDialHub = LifeDialHub(null),
)
