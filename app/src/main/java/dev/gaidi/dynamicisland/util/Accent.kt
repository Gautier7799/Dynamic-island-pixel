package dev.gaidi.dynamicisland.util

import android.graphics.Bitmap
import android.graphics.Color

/**
 * The colour a picture carries, lifted so it reads on black.
 *
 * A cover or an app icon is sampled coarsely and filtered to the pixels that have hue: an average of
 * everything would come out grey, which is exactly what an island should not wear.
 */
object Accent {

    /** No picture, or one with no hue worth wearing. */
    const val NONE = -1

    fun of(source: Bitmap?, fallback: Int = NONE): Int {
        // A hardware bitmap or a recycled one throws when read, and an icon is not worth a crash.
        val bitmap = runCatching {
            when {
                source == null || source.isRecycled -> null
                source.config == Bitmap.Config.HARDWARE -> source.copy(Bitmap.Config.ARGB_8888, false)
                else -> source
            }
        }.getOrNull() ?: return fallback
        if (bitmap.width < 2 || bitmap.height < 2) return fallback
        val step = maxOf(1, minOf(bitmap.width, bitmap.height) / 16)
        var red = 0L
        var green = 0L
        var blue = 0L
        var count = 0
        var y = 0
        while (y < bitmap.height) {
            var x = 0
            while (x < bitmap.width) {
                val pixel = bitmap.getPixel(x, y)
                val r = (pixel shr 16) and 0xFF
                val g = (pixel shr 8) and 0xFF
                val b = pixel and 0xFF
                if (maxOf(r, g, b) - minOf(r, g, b) > 24 && maxOf(r, g, b) > 40) {
                    red += r
                    green += g
                    blue += b
                    count++
                }
                x += step
            }
            y += step
        }
        if (count == 0) return fallback
        val hsv = FloatArray(3)
        Color.colorToHSV(Color.rgb((red / count).toInt(), (green / count).toInt(), (blue / count).toInt()), hsv)
        hsv[1] = (hsv[1] * 1.15f).coerceAtMost(1f)
        hsv[2] = hsv[2].coerceAtLeast(0.85f)
        return runCatching { Color.HSVToColor(hsv) }.getOrDefault(fallback)
    }
}
