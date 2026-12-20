package app.glance.lifedial

import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.Color
import java.time.LocalDate

/**
 * A stretch of the user's life. A null [end] is ongoing; a set one is its last day, and can be
 * ahead. The rest is what the hub says in the chapter's own view, in the host's words: "AGES 46 TO
 * 52", "Since November 2020", "6 years 1 month".
 */
@Immutable
data class LifeDialChapter(
    val id: String,
    val title: String,
    val start: LocalDate,
    val end: LocalDate?,
    val color: Color,
    val ages: String? = null,
    val dates: String = "",
    val length: String = "",
)

/** How much of a milestone's date is meant. */
enum class LifeDialPrecision { DAY, MONTH, YEAR }

/**
 * A moment on the ring. One dated by its month alone is drawn across the month, and one by its year
 * across the year, on a ring long enough to have years. [dateText] and [distance] are what the hub says of it once touched, in the host's
 * words: "November 29, 2026", "19 days ago".
 */
@Immutable
data class LifeDialMilestone(
    val id: String,
    val title: String,
    val date: LocalDate,
    val precision: LifeDialPrecision,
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
    /** Under a touched milestone, or a chapter in its own view, which a tap on the hub opens: "Open in lifeGLANCE". */
    val openLabel: String? = null,
)

/**
 * Everything the Life Dial draws. The year is [today]'s. The host passes all the chapters and
 * milestones it has: those that do not touch the ring in view are left off it.
 */
@Immutable
data class LifeDialState(
    val today: LocalDate,
    val chapters: List<LifeDialChapter> = emptyList(),
    val milestones: List<LifeDialMilestone> = emptyList(),
    val hub: LifeDialHub = LifeDialHub(null),
)
