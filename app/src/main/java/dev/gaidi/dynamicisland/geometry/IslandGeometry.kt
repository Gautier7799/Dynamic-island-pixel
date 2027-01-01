package dev.gaidi.dynamicisland.geometry

/**
 * Where the island sits on the screen, in pixels, and how round its corners are.
 *
 * Every number comes from the phone's own display cutout: the island is drawn to hug the camera
 * hole, never at a position guessed from another phone's screen. [IslandGeometry] is pure so the
 * arithmetic can be checked on the JVM (app/src/test).
 */
data class IslandBounds(
    val left: Float,
    val top: Float,
    val width: Float,
    val height: Float,
    val cornerRadius: Float,
) {
    val right: Float get() = left + width
    val bottom: Float get() = top + height
    val centerX: Float get() = left + width / 2f

    fun contains(x: Float, y: Float): Boolean = x in left..right && y in top..bottom
}

/** The camera hole, in pixels from the top-left of the display. */
data class CameraHole(val left: Float, val top: Float, val width: Float, val height: Float) {
    val centerX: Float get() = left + width / 2f
    val bottom: Float get() = top + height
}

object IslandGeometry {

    /**
     * The resting pill, in dp: a small shape around the sensor, the way iOS draws its island.
     *
     * Android's status bar carries more to the left and right than iOS does, so the pill is kept
     * narrower than a strict copy of Apple's 32% of the screen: 96 dp on a Pixel 8 (about 23%) still
     * reads as an island and never reaches the clock or the signal icons.
     */
    const val COMPACT_MIN_WIDTH_DP = 96f
    const val COMPACT_HEIGHT_DP = 34f
    const val HOLE_PADDING_DP = 4f
    const val EXPANDED_MAX_WIDTH_DP = 380f
    const val SCREEN_MARGIN_DP = 8f

    /**
     * The resting island: a pill that covers the camera hole and grows to a readable minimum width.
     *
     * With no cutout reported (a phone without a hole, or an insets pass before layout) the pill is
     * centred on the screen at the top, so the island still has a home.
     */
    fun compact(
        hole: CameraHole?,
        screenWidthPx: Float,
        density: Float,
        scale: Float = 1f,
    ): IslandBounds {
        val height = heightAround(hole, density) * scale
        val width = widthAround(hole, density, screenWidthPx) * scale
        val top = if (hole != null) (hole.top - dp(HOLE_PADDING_DP, density) * scale).coerceAtLeast(0f) else 0f
        val left = ((screenWidthPx - width) / 2f).coerceAtLeast(0f)
        return IslandBounds(left, top, width, height, height / 2f)
    }

    /** The island with a panel open: as wide as the screen allows, as tall as [contentHeightPx] asks. */
    fun expanded(
        hole: CameraHole?,
        screenWidthPx: Float,
        density: Float,
        contentHeightPx: Float,
        scale: Float = 1f,
    ): IslandBounds {
        val margin = dp(SCREEN_MARGIN_DP, density)
        val maxWidth = screenWidthPx - 2 * margin
        val wanted = dp(EXPANDED_MAX_WIDTH_DP, density) * scale
        val width = minOf(wanted, maxWidth).coerceAtLeast(minOf(maxWidth, dp(COMPACT_MIN_WIDTH_DP, density)))
        val compactHeight = heightAround(hole, density) * scale
        val height = (contentHeightPx + compactHeight).coerceAtLeast(compactHeight)
        val top = if (hole != null) (hole.top - dp(HOLE_PADDING_DP, density) * scale).coerceAtLeast(0f) else 0f
        val left = ((screenWidthPx - width) / 2f).coerceAtLeast(0f)
        // The corner radius grows with the shape but never past a circle's, so the pill always reads as one shape.
        val radius = minOf(height / 2f, dp(36f, density) * scale)
        return IslandBounds(left, top, width, height, radius)
    }

    /** The pill must hide the hole with a little air around it, and never be thinner than the hole. */
    private fun heightAround(hole: CameraHole?, density: Float): Float {
        val pad = dp(HOLE_PADDING_DP, density)
        val around = if (hole != null) hole.height + 2 * pad else 0f
        return maxOf(dp(COMPACT_HEIGHT_DP, density), around)
    }

    private fun widthAround(hole: CameraHole?, density: Float, screenWidthPx: Float): Float {
        val pad = dp(HOLE_PADDING_DP, density)
        val around = if (hole != null) hole.width + 12 * pad else 0f
        val wanted = maxOf(dp(COMPACT_MIN_WIDTH_DP, density), around)
        // On a narrow screen the pill still fits, with the margins the expanded shape uses.
        val room = screenWidthPx - 2 * dp(SCREEN_MARGIN_DP, density)
        return if (room > 0f) minOf(wanted, room) else wanted
    }

    fun dp(value: Float, density: Float): Float = value * density
}
