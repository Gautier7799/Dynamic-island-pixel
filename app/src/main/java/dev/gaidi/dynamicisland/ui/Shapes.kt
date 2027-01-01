package dev.gaidi.dynamicisland.ui

import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.DrawScope

/**
 * The island's own glyphs, drawn rather than shipped as assets: they stay sharp at every size and
 * the app carries no picture files it does not need.
 */
@Composable
fun PlayGlyph(modifier: Modifier = Modifier, color: Color = Color.White) =
    Canvas(modifier) {
        val path = Path().apply {
            moveTo(size.width * 0.2f, size.height * 0.1f)
            lineTo(size.width * 0.9f, size.height * 0.5f)
            lineTo(size.width * 0.2f, size.height * 0.9f)
            close()
        }
        drawPath(path, color)
    }

@Composable
fun PauseGlyph(modifier: Modifier = Modifier, color: Color = Color.White) =
    Canvas(modifier) {
        val barWidth = size.width * 0.24f
        drawRect(color, Offset(size.width * 0.18f, size.height * 0.12f), Size(barWidth, size.height * 0.76f))
        drawRect(color, Offset(size.width * 0.58f, size.height * 0.12f), Size(barWidth, size.height * 0.76f))
    }

@Composable
fun SkipGlyph(modifier: Modifier = Modifier, forward: Boolean, color: Color = Color.White) =
    Canvas(modifier) {
        val path = Path().apply {
            if (forward) {
                moveTo(0f, size.height * 0.1f)
                lineTo(size.width * 0.75f, size.height * 0.5f)
                lineTo(0f, size.height * 0.9f)
            } else {
                moveTo(size.width, size.height * 0.1f)
                lineTo(size.width * 0.25f, size.height * 0.5f)
                lineTo(size.width, size.height * 0.9f)
            }
            close()
        }
        drawPath(path, color)
        val barX = if (forward) size.width * 0.82f else size.width * 0.06f
        drawRect(color, Offset(barX, size.height * 0.1f), Size(size.width * 0.12f, size.height * 0.8f))
    }

@Composable
fun PhoneGlyph(modifier: Modifier = Modifier, color: Color = Color.White, hangingUp: Boolean = false) =
    Canvas(modifier) {
        val stroke = Stroke(width = size.minDimension * 0.13f)
        val w = size.width
        val h = size.height
        if (hangingUp) {
            drawLine(color, Offset(w * 0.12f, h * 0.85f), Offset(w * 0.88f, h * 0.15f), stroke.width)
            drawLine(color, Offset(w * 0.12f, h * 0.15f), Offset(w * 0.88f, h * 0.85f), stroke.width)
        } else {
            // A handset: a wide, shallow arc with two flared ends.
            val path = Path().apply {
                moveTo(w * 0.1f, h * 0.55f)
                cubicTo(w * 0.3f, h * 0.15f, w * 0.7f, h * 0.15f, w * 0.9f, h * 0.55f)
                lineTo(w * 0.74f, h * 0.72f)
                cubicTo(w * 0.62f, h * 0.55f, w * 0.38f, h * 0.55f, w * 0.26f, h * 0.72f)
                close()
            }
            drawPath(path, color)
        }
    }

@Composable
fun CloseGlyph(modifier: Modifier = Modifier, color: Color = Color.White) =
    Canvas(modifier) {
        val stroke = size.minDimension * 0.14f
        drawLine(color, Offset(0.15f * size.width, 0.15f * size.height), Offset(0.85f * size.width, 0.85f * size.height), stroke)
        drawLine(color, Offset(0.85f * size.width, 0.15f * size.height), Offset(0.15f * size.width, 0.85f * size.height), stroke)
    }

/** The three bars of a playing track, at a height that follows the beat of the caller's clock. */
fun DrawScope.equalizer(color: Color, heightFraction: Float, bars: Int = 3) {
    val gap = size.width / (bars * 2f + 1f)
    val barWidth = gap
    for (i in 0 until bars) {
        val phase = (heightFraction * 6f + i * 2.1f) % 3f
        val level = 0.25f + 0.75f * (if (phase < 1.5f) phase / 1.5f else (3f - phase) / 1.5f)
        val barHeight = size.height * level
        drawRect(
            color = color,
            topLeft = Offset(gap + i * 2f * gap, size.height - barHeight),
            size = Size(barWidth, barHeight),
        )
    }
}

/** The charging bolt, drawn so it can wear the phone's own green. */
@Composable
fun BoltGlyph(modifier: Modifier = Modifier, color: Color = Color.White) = Canvas(modifier) {
    val w = size.width
    val h = size.height
    val path = Path().apply {
        moveTo(w * 0.55f, 0f)
        lineTo(w * 0.12f, h * 0.58f)
        lineTo(w * 0.45f, h * 0.58f)
        lineTo(w * 0.38f, h)
        lineTo(w * 0.88f, h * 0.4f)
        lineTo(w * 0.55f, h * 0.4f)
        close()
    }
    drawPath(path, color)
}
