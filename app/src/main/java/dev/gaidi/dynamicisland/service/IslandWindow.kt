package dev.gaidi.dynamicisland.service

import android.graphics.RectF
import android.view.WindowManager
import dev.gaidi.dynamicisland.geometry.CameraHole
import kotlin.math.abs

/**
 * The real shape of the camera hole. boundingRects on a Pixel starts at the very top of the screen
 * and covers the whole status bar strip, so the cutout's path is read first.
 */
fun readCameraHole(windows: WindowManager, density: Float): CameraHole? {
    val metrics = windows.maximumWindowMetrics
    val cutout = metrics.windowInsets.displayCutout ?: return null
    val rect = cutout.boundingRectTop
    if (rect.isEmpty) return null
    // A cutout beside the centre is not the camera of an island-shaped phone; building a pill there
    // would look like a stray black box on the edge of the screen.
    val tolerance = CUTOUT_CENTER_TOLERANCE_DP * density
    if (abs(rect.exactCenterX() - metrics.bounds.width() / 2f) > tolerance) return null
    val path = RectF()
    cutout.cutoutPath?.computeBounds(path, true)
    if (!path.isEmpty && path.width() <= rect.width() * 1.5f && path.top < rect.bottom) {
        val visible = path.width() * CUTOUT_VISIBLE_RATIO
        return CameraHole(path.centerX() - visible / 2f, path.top, visible, path.height())
    }
    // No usable path: take the visible part of the reported strip, which is narrower than the
    // rectangle the system reports for the cutout.
    val visibleWidth = rect.width() * CUTOUT_VISIBLE_RATIO
    val size = minOf(visibleWidth, rect.height().toFloat())
    return CameraHole(rect.exactCenterX() - size / 2f, rect.bottom - size, size, size)
}

/** The camera hole is only the island's anchor when its centre is this close (dp) to the screen centre. */
private const val CUTOUT_CENTER_TOLERANCE_DP = 10f
/** The part of the reported cutout rectangle that is actually seen. */
private const val CUTOUT_VISIBLE_RATIO = 0.78f
