package dev.gaidi.dynamicisland.ui

import android.graphics.Bitmap
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.runtime.getValue
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.gaidi.dynamicisland.model.CallActivity
import dev.gaidi.dynamicisland.model.CallState
import dev.gaidi.dynamicisland.model.CountdownActivity
import dev.gaidi.dynamicisland.model.MediaActivity
import dev.gaidi.dynamicisland.model.NotificationActivity
import dev.gaidi.dynamicisland.model.WeatherActivity
import dev.gaidi.dynamicisland.model.StopwatchActivity
import dev.gaidi.dynamicisland.util.TimeFormat

/** Album art, app icons and the fallback square the island draws when a picture is missing. */
@Composable
internal fun Artwork(artwork: Any?, size: Dp, corner: Dp, onClick: (() -> Unit)? = null) {
    val shape = RoundedCornerShape(corner)
    val bitmap = artwork as? Bitmap
    val modifier = Modifier.size(size).clip(shape).then(
        if (onClick == null) Modifier else Modifier.clickable { onClick() },
    )
    if (bitmap != null) {
        Image(
            bitmap = bitmap.asImageBitmap(),
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = modifier,
        )
    } else {
        Box(modifier.background(Color(0xFF2C2C2E)))
    }
}

/** The song's own colour, or white when the cover has no hue worth wearing. */
internal fun accentOf(media: MediaActivity): Color =
    if (media.accent == MediaActivity.NONE) Color.White else Color(media.accent)

/** Three bars: moving while the track plays, still when it is paused. */
@Composable
internal fun Equalizer(playing: Boolean, modifier: Modifier = Modifier, color: Color = Color.White) {
    val moving by rememberInfiniteTransition(label = "bars").animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(1200, easing = LinearEasing)),
        label = "phase",
    )
    Canvas(modifier) { equalizer(color, if (playing) moving else 0.2f) }
}

/** The small arc the resting pill shows for a running countdown. */
@Composable
internal fun MiniRing(progress: Float, color: Color, modifier: Modifier = Modifier) {
    Canvas(modifier) {
        val stroke = 2.dp.toPx()
        drawArc(
            color = Color(0xFF3A3A3C),
            startAngle = -90f,
            sweepAngle = 360f,
            useCenter = false,
            style = Stroke(width = stroke, cap = StrokeCap.Round),
        )
        drawArc(
            color = color,
            startAngle = -90f,
            sweepAngle = 360f * (1f - progress.coerceIn(0f, 1f)),
            useCenter = false,
            style = Stroke(width = stroke, cap = StrokeCap.Round),
        )
    }
}

/** A round control: the island's answer to a button. */
@Composable
internal fun IslandButton(
    background: Color,
    size: Dp = 34.dp,
    onClick: () -> Unit,
    content: @Composable () -> Unit,
) {
    Box(
        modifier = Modifier
            .size(size)
            .clip(RoundedCornerShape(size / 2))
            .background(background)
            .clickable { onClick() },
        contentAlignment = Alignment.Center,
    ) { content() }
}

@Composable
internal fun MediaPanel(media: MediaActivity, nowElapsed: Long, onAction: (IslandAction) -> Unit) {
    // Two bands, the way Apple arranges a media live activity: the artwork, the title and the
    // transport at the top, the scrubber on its own at the bottom.
    Column(
        modifier = Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.SpaceBetween,
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            // Tapping the cover or the title opens the app that is playing, as it does on iOS; the
            // transport buttons beside them stay in the island.
            Artwork(media.artwork, size = 44.dp, corner = 10.dp, onClick = { onAction(IslandAction.Open) })
            Column(Modifier.weight(1f).clickable { onAction(IslandAction.Open) }) {
                Text(
                    text = media.title,
                    color = Color.White,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = media.artist.ifBlank { media.appLabel },
                    color = IslandDim,
                    fontSize = 12.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IslandButton(Color(0xFF1C1C1E), onClick = { onAction(IslandAction.MediaPrevious) }) {
                    SkipGlyph(Modifier.size(12.dp), forward = false)
                }
                IslandButton(Color(0xFF1C1C1E), onClick = { onAction(IslandAction.MediaPlayPause) }) {
                    if (media.isPlaying) PauseGlyph(Modifier.size(11.dp)) else PlayGlyph(Modifier.size(11.dp))
                }
                IslandButton(Color(0xFF1C1C1E), onClick = { onAction(IslandAction.MediaNext) }) {
                    SkipGlyph(Modifier.size(12.dp), forward = true)
                }
            }
        }
        if (media.durationMs > 0) {
            Column {
                Box(
                    Modifier
                        .fillMaxWidth()
                        .height(3.dp)
                        .clip(RoundedCornerShape(2.dp))
                        .background(Color(0xFF2C2C2E)),
                ) {
                    Box(
                        Modifier
                            .fillMaxWidth(media.progressAt(nowElapsed).coerceIn(0.001f, 1f))
                            .height(3.dp)
                            .background(accentOf(media)),
                    )
                }
                Spacer(Modifier.height(4.dp))
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text(TimeFormat.duration(media.positionAt(nowElapsed)), color = IslandDim, fontSize = 10.sp)
                    Text(
                        "-" + TimeFormat.duration(media.durationMs - media.positionAt(nowElapsed)),
                        color = IslandDim,
                        fontSize = 10.sp,
                    )
                }
            }
        }
    }
}

@Composable
internal fun CallPanel(call: CallActivity, nowWall: Long, onAction: (IslandAction) -> Unit) {
    Column(
        modifier = Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.SpaceBetween,
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            Box(
                Modifier.size(52.dp).clip(RoundedCornerShape(26.dp)).background(Color(0xFF2C2C2E)),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = initials(call.label),
                    color = Color.White,
                    fontSize = 18.sp,
                    fontWeight = FontWeight.SemiBold,
                )
            }
            Column {
                Text(
                    call.label,
                    color = Color.White,
                    fontSize = 17.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                val status = when (call.state) {
                    CallState.Incoming -> "Incoming call"
                    CallState.Dialing -> "Calling…"
                    CallState.Held -> "On hold"
                    CallState.Active -> call.startedAtEpochMs?.let { TimeFormat.duration(nowWall - it) } ?: "In call"
                }
                Text(status, color = IslandDim, fontSize = 13.sp)
            }
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (call.state == CallState.Incoming) {
                Row(horizontalArrangement = Arrangement.spacedBy(56.dp)) {
                    IslandButton(IslandRed, size = 52.dp, onClick = { onAction(IslandAction.CallEnd) }) {
                        PhoneGlyph(Modifier.size(22.dp), hangingUp = true)
                    }
                    IslandButton(IslandGreen, size = 52.dp, onClick = { onAction(IslandAction.CallAnswer) }) {
                        PhoneGlyph(Modifier.size(22.dp))
                    }
                }
            } else {
                IslandButton(IslandRed, size = 52.dp, onClick = { onAction(IslandAction.CallEnd) }) {
                    PhoneGlyph(Modifier.size(22.dp), hangingUp = true)
                }
            }
        }
    }
}

@Composable
internal fun TimerPanel(timer: CountdownActivity, nowElapsed: Long, onAction: (IslandAction) -> Unit) {
    val left = (timer.endsAtElapsedMs - nowElapsed).coerceAtLeast(0)
    val progress = TimeFormat.progress(nowElapsed, timer.startedAtElapsedMs, timer.endsAtElapsedMs)
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Box(Modifier.size(40.dp), contentAlignment = Alignment.Center) {
            Canvas(Modifier.size(40.dp)) {
                val stroke = 4.dp.toPx()
                drawArc(
                    color = Color(0xFF2C2C2E),
                    startAngle = -90f,
                    sweepAngle = 360f,
                    useCenter = false,
                    style = Stroke(width = stroke, cap = StrokeCap.Round),
                )
                drawArc(
                    color = IslandOrange,
                    startAngle = -90f,
                    sweepAngle = 360f * (1f - progress),
                    useCenter = false,
                    style = Stroke(width = stroke, cap = StrokeCap.Round),
                )
            }
        }
        Column(Modifier.weight(1f)) {
            Text(timer.label.ifBlank { "Timer" }, color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(TimeFormat.countdown(left), color = IslandOrange, fontSize = 13.sp)
        }
        IslandButton(Color(0xFF1C1C1E), onClick = { onAction(IslandAction.TimerCancel) }) {
            CloseGlyph(Modifier.size(13.dp))
        }
    }
}

@Composable
internal fun StopwatchPanel(watch: StopwatchActivity, nowElapsed: Long, onAction: (IslandAction) -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Box(Modifier.size(10.dp).clip(RoundedCornerShape(5.dp)).background(IslandGreen))
        Column(Modifier.weight(1f)) {
            Text(watch.label.ifBlank { "Stopwatch" }, color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
            Text(TimeFormat.duration((nowElapsed - watch.startedAtElapsedMs).coerceAtLeast(0)), color = IslandDim, fontSize = 13.sp)
        }
        IslandButton(Color(0xFF1C1C1E), onClick = { onAction(IslandAction.TimerCancel) }) {
            CloseGlyph(Modifier.size(13.dp))
        }
    }
}

@Composable
internal fun NotificationPanel(notification: NotificationActivity, onAction: (IslandAction) -> Unit) {
    Column(modifier = Modifier.fillMaxSize(), verticalArrangement = Arrangement.SpaceBetween) {
        Row(verticalAlignment = Alignment.Top, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            NotificationIcon(notification, onAction)
            Column(Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = notification.appLabel,
                        color = IslandDim,
                        fontSize = 11.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false),
                    )
                    if (notification.more > 0) {
                        Spacer(Modifier.width(6.dp))
                        Text("+${notification.more}", color = IslandDim, fontSize = 11.sp)
                    }
                }
                Text(
                    text = notification.current?.title.orEmpty(),
                    color = Color.White,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = notification.current?.text.orEmpty(),
                    color = IslandDim,
                    fontSize = 13.sp,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        if (notification.charging) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(
                    Modifier
                        .weight(1f)
                        .height(4.dp)
                        .clip(RoundedCornerShape(2.dp))
                        .background(IslandDim.copy(alpha = 0.35f)),
                ) {
                    Box(
                        Modifier
                            .fillMaxWidth((notification.level.coerceIn(0, 100) / 100f).coerceAtLeast(0.02f))
                            .fillMaxHeight()
                            .background(notificationColour(notification)),
                    )
                }
                Text(
                    text = "${notification.level}%",
                    color = notificationColour(notification),
                    fontSize = 11.sp,
                )
            }
        } else {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IslandButton(Color(0xFF1C1C1E), size = 34.dp, onClick = { onAction(IslandAction.Dismiss) }) {
                    CloseGlyph(Modifier.size(12.dp))
                }
                Text(
                    text = "Tap to open in ${notification.appLabel}",
                    color = IslandDim,
                    fontSize = 11.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

/** The light blue Apple uses for weather, kept next to the panel that draws it. */
internal val WeatherBlue = Color(0xFF7FC3FF)

@Composable
fun WeatherPanel(activity: WeatherActivity) {
    Row(
        modifier = Modifier.fillMaxSize(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                text = "${activity.temperatureC}°",
                color = Color.White,
                fontSize = 40.sp,
                fontWeight = FontWeight.Light,
            )
            Text(text = activity.label, color = WeatherBlue, fontSize = 13.sp)
        }
        Text(text = activity.glyph, fontSize = 40.sp, color = WeatherBlue)
    }
}

/** The colour an app's notifications wear: its icon's own, or the island blue when it has none. */
internal fun notificationColour(notification: NotificationActivity): Color =
    if (notification.accent == NotificationActivity.NONE) IslandBlue else Color(notification.accent)

@Composable
private fun NotificationIcon(notification: NotificationActivity, onAction: (IslandAction) -> Unit) {
    val accent = notificationColour(notification)
    Box(
        modifier = Modifier
            .size(40.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(accent.copy(alpha = 0.22f)),
        contentAlignment = Alignment.Center,
    ) {
        if (notification.charging) {
            BoltGlyph(Modifier.size(width = 16.dp, height = 22.dp), color = accent)
        } else {
            Artwork(
                notification.artwork,
                size = 40.dp,
                corner = 12.dp,
                onClick = { onAction(IslandAction.Open) },
            )
        }
    }
}

/** One or two letters for a caller's avatar. */
internal fun initials(label: String): String = label
    .trim()
    .split(' ', '.', '-')
    .filter { it.isNotBlank() }
    .take(2)
    .joinToString("") { it.take(1).uppercase() }
    .ifBlank { "?" }
