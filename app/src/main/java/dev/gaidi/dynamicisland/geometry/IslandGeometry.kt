package dev.gaidi.dynamicisland.geometry

import dev.gaidi.dynamicisland.model.ActivityKind

/**
 * Where the island sits on the screen, in pixels, and how round its corners are.
 *
 * Every number comes from the phone's own display cutout plus the size the user chose: the island is
 * drawn to hug the camera hole, never at a position guessed from another phone's screen.
 * [IslandGeometry] is pure so the arithmetic can be checked on the JVM (app/src/test).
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

    /** The resting pill as it is drawn before the user changes anything, in dp. */
    const val COMPACT_MIN_WIDTH_DP = 96f
    const val COMPACT_HEIGHT_DP = 38f

    /** The air kept around the hole, and the gap that keeps the pill off the top edge of the screen. */
    const val HOLE_PADDING_DP = 3f
    const val DEFAULT_TOP_GAP_DP = 4f

    /**
     * The automatic capsule, built from the phone's own sensor rather than from Apple's numbers.
     *
     * A Pixel 8 has a small round punch hole, not the wide bar iOS hides, so the shape is the hole
     * plus one indicator's worth of room on each side ([AUTO_SIDE_AIR_DP]) and a hair above and
     * below it: compact by construction, it cannot look stretched on this screen.
     */
    const val AUTO_SIDE_AIR_DP = 26f
    const val AUTO_TOP_AIR_DP = 3f
    const val AUTO_MIN_HEIGHT_DP = 30f

    /**
     * The sizes Apple publishes for Live Activities on a 393 x 852 pt screen: 52.33 pt of compact
     * content on each side of the sensor, 36.67 pt tall; minimal 36.67-45 pt wide; expanded 371 pt
     * wide, between 84 and 160 pt tall. Points on an iPhone are taken as dp here, and the sensor is
     * this phone's own, so the width is the hole plus twice the published side.
     */
    const val HIG_SIDE_DP = 52.33f
    const val HIG_COMPACT_HEIGHT_DP = 36.67f
    const val HIG_MINIMAL_WIDTH_DP = 36.67f
    const val HIG_MINIMAL_MAX_WIDTH_DP = 45f
    const val HIG_EXPANDED_MIN_HEIGHT_DP = 84f
    const val HIG_EXPANDED_MAX_HEIGHT_DP = 160f

    /** Apple insets the expanded content by 20 pt, and its corners are drawn to read concentrically. */
    const val HIG_EXPANDED_PADDING_DP = 20f
    const val HIG_EXPANDED_RADIUS_DP = 44f

    /** Apple's expanded width, which is also the widest the panel is ever drawn. */
    const val EXPANDED_MAX_WIDTH_DP = 371f

    /**
     * How tall the window is before the panel has reported its own height. Apple caps an expanded
     * live activity at 160 pt, and the shape is fitted to the measured content inside that range.
     */
    fun panelWindowHeightDp(kind: ActivityKind): Float = when (kind) {
        ActivityKind.Call -> HIG_EXPANDED_MAX_HEIGHT_DP
        ActivityKind.Timer -> 124f
        ActivityKind.Media -> HIG_EXPANDED_MAX_HEIGHT_DP
        ActivityKind.Notification -> HIG_EXPANDED_MAX_HEIGHT_DP
        ActivityKind.Charging -> 0f
        ActivityKind.Weather -> 120f
    }

    /** The height the shape itself takes, once the panel has been measured. */
    fun expandedHeightDp(measuredDp: Float): Float = measuredDp.coerceIn(
        HIG_EXPANDED_MIN_HEIGHT_DP,
        HIG_EXPANDED_MAX_HEIGHT_DP,
    )

    /** Apple's compact island translated to this phone: the hole plus the published side twice. */
    fun iosCompactWidthDp(hole: CameraHole?, density: Float): Float =
        if (hole == null) COMPACT_MIN_WIDTH_DP + 2 * HIG_SIDE_DP else hole.width / density + 2 * HIG_SIDE_DP
    const val SCREEN_MARGIN_DP = 8f

    /** The size the settings screen offers, so the sliders and the drawing agree on the limits. */
    const val MIN_WIDTH_DP = 70f
    const val MAX_WIDTH_DP = 190f
    const val MIN_HEIGHT_DP = 28f
    const val MAX_HEIGHT_DP = 64f
    const val MIN_TOP_GAP_DP = 0f
    const val MAX_TOP_GAP_DP = 48f
    const val MIN_X_OFFSET_DP = -60f
    const val MAX_X_OFFSET_DP = 60f

    /**
     * The resting island: the user's width and height, but never smaller than the camera hole it has
     * to hide, centred on the hole (or on the screen when no cutout is reported), held [topGapDp]
     * away from the top edge and moved [xOffsetDp] sideways.
     */
    fun compact(
        hole: CameraHole?,
        screenWidthPx: Float,
        density: Float,
        widthDp: Float = COMPACT_MIN_WIDTH_DP,
        heightDp: Float = COMPACT_HEIGHT_DP,
        topGapDp: Float = DEFAULT_TOP_GAP_DP,
        xOffsetDp: Float = 0f,
        auto: Boolean = false,
    ): IslandBounds {
        val room = screenWidthPx - 2 * dp(SCREEN_MARGIN_DP, density)
        if (auto && hole != null) {
            val air = dp(AUTO_TOP_AIR_DP, density)
            val wanted = hole.width + 2 * dp(AUTO_SIDE_AIR_DP, density)
            val width = if (room > 0f) minOf(wanted, room) else wanted
            val height = maxOf(hole.height + 2 * air, dp(AUTO_MIN_HEIGHT_DP, density))
            val top = (hole.top - air).coerceAtLeast(0f)
            return IslandBounds((screenWidthPx - width) / 2f, top, width, height, height / 2f)
        }
        val pad = dp(HOLE_PADDING_DP, density)
        val wanted = maxOf(dp(widthDp, density), if (hole != null) hole.width + 8 * pad else 0f)
        val width = if (room > 0f) minOf(wanted, room) else wanted
        val top = if (hole != null) (hole.top - pad).coerceAtLeast(0f) + dp(topGapDp, density) else dp(topGapDp, density)
        // However far down the user moves the pill, it still grows enough to keep the hole inside it.
        val overHole = if (hole != null) (hole.bottom + pad - top).coerceAtLeast(0f) else 0f
        val height = maxOf(dp(heightDp, density), overHole)
        val centred = (screenWidthPx - width) / 2f + dp(xOffsetDp, density)
        val left = centred.coerceIn(0f, (screenWidthPx - width).coerceAtLeast(0f))
        return IslandBounds(left, top, width, height, height / 2f)
    }

    /** The island with a panel open: as wide as the screen allows, as tall as [contentHeightPx] asks. */
    fun expanded(
        hole: CameraHole?,
        screenWidthPx: Float,
        density: Float,
        contentHeightPx: Float,
        widthDp: Float = COMPACT_MIN_WIDTH_DP,
        heightDp: Float = COMPACT_HEIGHT_DP,
        topGapDp: Float = DEFAULT_TOP_GAP_DP,
        xOffsetDp: Float = 0f,
        auto: Boolean = false,
    ): IslandBounds {
        val compact = compact(hole, screenWidthPx, density, widthDp, heightDp, topGapDp, xOffsetDp, auto)
        val margin = dp(SCREEN_MARGIN_DP, density)
        val maxWidth = screenWidthPx - 2 * margin
        val wanted = dp(EXPANDED_MAX_WIDTH_DP, density)
        val width = minOf(wanted, maxWidth).coerceAtLeast(minOf(maxWidth, compact.width))
        val height = (contentHeightPx + compact.height).coerceAtLeast(compact.height)
        val centred = (screenWidthPx - width) / 2f
        val left = centred.coerceIn(0f, (screenWidthPx - width).coerceAtLeast(0f))
        val radius = minOf(height / 2f, dp(36f, density))
        return IslandBounds(left, compact.top, width, height, radius)
    }

    fun dp(value: Float, density: Float): Float = value * density
}
