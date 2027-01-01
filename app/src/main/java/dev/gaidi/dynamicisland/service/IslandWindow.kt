package dev.gaidi.dynamicisland.service

import android.graphics.RectF
import android.view.WindowManager
import dev.gaidi.dynamicisland.geometry.CameraHole

/**
 * The real shape of the camera hole. boundingRects on a Pixel starts at the very top of the screen
 * and covers the whole status bar strip, so the cutout's path is read first.
 */
fun readCameraHole(windows: WindowManager): CameraHole? {
    val cutout = windows.maximumWindowMetrics.windowInsets.displayCutout ?: return null
    val rect = cutout.boundingRectTop
    if (rect.isEmpty) return null
    val path = RectF()
    cutout.cutoutPath?.computeBounds(path, true)
    if (!path.isEmpty && path.width() <= rect.width() * 1.5f && path.top < rect.bottom) {
        return CameraHole(path.left, path.top, path.width(), path.height())
    }
    // No usable path: take a circle at the bottom of the reported strip.
    val size = minOf(rect.width(), rect.height()).toFloat()
    return CameraHole(rect.exactCenterX() - size / 2f, rect.bottom - size, size, size)
}
