package dev.gaidi.dynamicisland

import dev.gaidi.dynamicisland.geometry.CameraHole
import dev.gaidi.dynamicisland.geometry.IslandGeometry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class IslandGeometryTest {

    private val density = 2.625f // Pixel 8: 420 dpi
    private val screenWidth = 1080f
    // Pixel 8's punch hole, near enough: a small centred circle at the top of the display.
    private val hole = CameraHole(left = 512f, top = 30f, width = 56f, height = 56f)

    @Test
    fun compactPillCoversTheCameraHole() {
        val island = IslandGeometry.compact(hole, screenWidth, density, topGapDp = 0f)
        assertTrue("left edge ${island.left} must be left of the hole", island.left < hole.left)
        assertTrue("right edge ${island.right} must be right of the hole", island.right > hole.left + hole.width)
        assertTrue("top ${island.top} must be above the hole", island.top <= hole.top)
        assertTrue("bottom ${island.bottom} must be below the hole", island.bottom >= hole.bottom)
    }

    @Test
    fun compactPillIsCentredOnTheHole() {
        val island = IslandGeometry.compact(hole, screenWidth, density)
        assertEquals(hole.centerX, island.centerX, 0.5f)
        assertEquals(screenWidth / 2f, island.centerX, 0.5f)
    }

    @Test
    fun compactPillHasTheIOSProportions() {
        val island = IslandGeometry.compact(hole, screenWidth, density)
        assertEquals(IslandGeometry.COMPACT_HEIGHT_DP * density, island.height, 0.5f)
        assertEquals(island.height / 2f, island.cornerRadius, 0.01f)
        assertTrue("the pill is wider than it is tall", island.width > island.height * 2)
    }

    @Test
    fun expandedIsWiderAndRespectsTheScreenMargins() {
        val expanded = IslandGeometry.expanded(hole, screenWidth, density, contentHeightPx = 180f)
        val compact = IslandGeometry.compact(hole, screenWidth, density)
        assertTrue("expanded ${expanded.width} > compact ${compact.width}", expanded.width > compact.width)
        assertTrue("expanded ${expanded.height} > compact ${compact.height}", expanded.height > compact.height)
        assertTrue(expanded.left >= IslandGeometry.dp(IslandGeometry.SCREEN_MARGIN_DP, density) - 0.5f)
        assertTrue(expanded.right <= screenWidth - IslandGeometry.dp(IslandGeometry.SCREEN_MARGIN_DP, density) + 0.5f)
        assertEquals(expanded.centerX, screenWidth / 2f, 0.5f)
    }

    @Test
    fun aNarrowScreenStillGetsAPillThatFits() {
        val narrow = IslandGeometry.compact(hole, screenWidthPx = 120f, density = density)
        assertTrue(narrow.width <= 120f)
        assertTrue(narrow.left >= 0f)
    }

    @Test
    fun noCutoutStillLeavesACentredPill() {
        val island = IslandGeometry.compact(hole = null, screenWidthPx = screenWidth, density = density)
        assertEquals(screenWidth / 2f, island.centerX, 0.5f)
        assertEquals(IslandGeometry.dp(IslandGeometry.DEFAULT_TOP_GAP_DP, density), island.top, 0.5f)
    }

    @Test
    fun landscapeUsesTheSameRulesOnTheWiderScreen() {
        val landscapeWidth = 2400f
        val island = IslandGeometry.compact(hole, landscapeWidth, density)
        assertEquals(landscapeWidth / 2f, island.centerX, 0.5f)
        val expanded = IslandGeometry.expanded(hole, landscapeWidth, density, contentHeightPx = 140f)
        assertEquals(IslandGeometry.EXPANDED_MAX_WIDTH_DP * density, expanded.width, 1f)
    }

    @Test
    fun theAutomaticCapsuleIsBuiltFromTheHole() {
        val island = IslandGeometry.compact(hole, screenWidth, density, auto = true)
        assertEquals(hole.centerX, island.centerX, 0.5f)
        assertTrue("width ${island.width} must clear the hole", island.width > hole.width)
        assertTrue("top ${island.top} must not sit below the hole", island.top <= hole.top)
        assertTrue("bottom ${island.bottom} must reach past the hole", island.bottom >= hole.bottom)
        assertTrue("automatic must stay compact", island.width < screenWidth * 0.45f)
    }

    @Test
    fun theAutomaticCapsuleIgnoresTheHandSliders() {
        val automatic = IslandGeometry.compact(hole, screenWidth, density, auto = true)
        val sliders = IslandGeometry.compact(
            hole, screenWidth, density,
            widthDp = 190f, heightDp = 64f, topGapDp = 40f, xOffsetDp = 50f,
            auto = true,
        )
        assertEquals(automatic.width, sliders.width, 0.01f)
        assertEquals(automatic.height, sliders.height, 0.01f)
        assertEquals(automatic.top, sliders.top, 0.01f)
        assertEquals(automatic.left, sliders.left, 0.01f)
    }

    @Test
    fun theRestingPillLeavesTheStatusBarItsRoom() {
        // The bug this pins: a pill sized by its text ran under the clock and the signal icons.
        val island = IslandGeometry.compact(hole, screenWidth, density)
        assertTrue("pill ${island.width} must stop well short of the edges", island.width < screenWidth * 0.45f)
        assertTrue("pill ${island.height} must be a strip, not a banner", island.height < screenWidth * 0.12f)
    }

    @Test
    fun theUserCanMakeTheCapsuleWiderOrTaller() {
        val normal = IslandGeometry.compact(hole, screenWidth, density)
        val big = IslandGeometry.compact(hole, screenWidth, density, widthDp = 150f, heightDp = 52f)
        assertTrue(big.width > normal.width)
        assertTrue(big.height > normal.height)
        assertEquals(normal.centerX, big.centerX, 0.5f)
        assertEquals(big.height / 2f, big.cornerRadius, 0.01f)
    }

    @Test
    fun aCapsuleTooSmallForTheHoleIsGrownToHideIt() {
        val tiny = IslandGeometry.compact(hole, screenWidth, density, widthDp = 40f, heightDp = 20f)
        assertTrue("width ${tiny.width} must still cover the hole", tiny.width > hole.width)
        assertTrue("height ${tiny.height} must still cover the hole", tiny.height >= hole.height)
    }

    @Test
    fun aLowerPillStillKeepsTheHoleInsideIt() {
        val lifted = IslandGeometry.compact(hole, screenWidth, density, topGapDp = 12f)
        assertTrue("bottom ${lifted.bottom} must reach past the hole", lifted.bottom >= hole.bottom)
    }

    @Test
    fun theTopGapLiftsTheCapsuleOffTheTopEdge() {
        val glued = IslandGeometry.compact(hole, screenWidth, density, topGapDp = 0f)
        val lifted = IslandGeometry.compact(hole, screenWidth, density, topGapDp = 12f)
        assertEquals(IslandGeometry.dp(12f, density), lifted.top - glued.top, 0.5f)
        assertTrue(lifted.top > 0f)
    }

    @Test
    fun theSidewaysShiftMovesTheCapsuleButNeverOffTheScreen() {
        val moved = IslandGeometry.compact(hole, screenWidth, density, xOffsetDp = 20f)
        val normal = IslandGeometry.compact(hole, screenWidth, density)
        assertEquals(IslandGeometry.dp(20f, density), moved.left - normal.left, 0.5f)

        val far = IslandGeometry.compact(hole, screenWidth, density, xOffsetDp = 400f)
        assertTrue(far.left >= 0f)
        assertTrue(far.right <= screenWidth + 0.5f)
    }
}
