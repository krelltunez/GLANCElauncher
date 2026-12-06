package app.glance.launcher.ui.search

/** The row of suggested apps search opens with. Pure. */
object SuggestedApps {
    /** A phone's row, and a tablet's in portrait: four across, as the drawer's recent row. */
    const val NARROW = 4
    /** A tablet in landscape has room for twice that. */
    const val WIDE = 8
    /** From this window width the row is the wide one: past any tablet's portrait, short of its landscape. */
    const val WIDE_FROM_DP = 960

    /** How many apps the one row holds in a window [widthDp] wide. */
    fun count(widthDp: Int): Int = if (widthDp >= WIDE_FROM_DP) WIDE else NARROW
}
