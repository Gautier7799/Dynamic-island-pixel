package dev.gaidi.dynamicisland.ui

import android.graphics.Bitmap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.runtime.setValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.remember
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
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
import androidx.compose.ui.res.stringResource
import dev.gaidi.dynamicisland.R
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
import kotlinx.coroutines.delay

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
internal fun MediaPanel(
    media: MediaActivity,
    nowElapsed: Long,
    onAction: (IslandAction) -> Unit,
    onSeek: (Long) -> Unit,
) {
    // Two bands, the way Apple arranges a media live activity: the artwork, the title and the
    // transport at the top, the scrubber on its own at the bottom.
    Column(
        modifier = Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.SpaceBetween,
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            // The cover and the title are one door: tapping either opens the app that is playing, as
            // it does on iOS. The transport buttons beside them stay in the island.
            Row(
                modifier = Modifier.weight(1f).clickable { onAction(IslandAction.Open) },
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Artwork(media.artwork, size = 44.dp, corner = 10.dp)
                Column {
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
        if (media.durationMs > 0) Scrubber(media, nowElapsed, onSeek)
    }
}

/** The track's progress, which a tap or a sideways drag moves. */
@Composable
private fun Scrubber(media: MediaActivity, nowElapsed: Long, onSeek: (Long) -> Unit) {
    var scrub by remember { mutableStateOf<Float?>(null) }
    var dragging by remember { mutableStateOf(false) }
    val duration by rememberUpdatedState(media.durationMs)
    val seek by rememberUpdatedState(onSeek)
    // The chosen point is held briefly, until the player reports where it went.
    LaunchedEffect(scrub, dragging) {
        if (!dragging && scrub != null) {
            delay(1000)
            scrub = null
        }
    }
    val position = scrub?.let { (it * media.durationMs).toLong() } ?: media.positionAt(nowElapsed)
    Column {
        Box(
            Modifier
                .fillMaxWidth()
                .height(16.dp)
                .pointerInput(Unit) {
                    detectTapGestures { offset ->
                        val at = (offset.x / size.width).coerceIn(0f, 1f)
                        scrub = at
                        seek((at * duration).toLong())
                    }
                }
                .pointerInput(Unit) {
                    detectHorizontalDragGestures(
                        onDragStart = {
                            dragging = true
                            scrub = (it.x / size.width).coerceIn(0f, 1f)
                        },
                        onDragEnd = {
                            dragging = false
                            scrub?.let { at -> seek((at * duration).toLong()) }
                        },
                        onDragCancel = {
                            dragging = false
                            scrub = null
                        },
                        onHorizontalDrag = { change, _ -> scrub = (change.position.x / size.width).coerceIn(0f, 1f) },
                    )
                },
            contentAlignment = Alignment.Center,
        ) {
            Box(
                Modifier
                    .fillMaxWidth()
                    .height(if (dragging) 7.dp else 3.dp)
                    .clip(RoundedCornerShape(4.dp))
                    .background(Color(0xFF2C2C2E)),
            ) {
                Box(
                    Modifier
                        .fillMaxWidth((position.toFloat() / media.durationMs).coerceIn(0.001f, 1f))
                        .fillMaxHeight()
                        .background(accentOf(media)),
                )
            }
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(TimeFormat.duration(position), color = IslandDim, fontSize = 10.sp)
            Text("-" + TimeFormat.duration(media.durationMs - position), color = IslandDim, fontSize = 10.sp)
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
                    CallState.Incoming -> stringResource(R.string.incoming_call)
                    CallState.Dialing -> stringResource(R.string.calling)
                    CallState.Held -> stringResource(R.string.on_hold)
                    CallState.Active -> call.startedAtEpochMs?.let { TimeFormat.duration(nowWall - it) } ?: stringResource(R.string.in_call)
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
                    IslandButton(IslandRed, size = 48.dp, onClick = { onAction(IslandAction.CallEnd) }) {
                        PhoneGlyph(Modifier.size(22.dp), hangingUp = true)
                    }
                    IslandButton(IslandGreen, size = 48.dp, onClick = { onAction(IslandAction.CallAnswer) }) {
                        PhoneGlyph(Modifier.size(22.dp))
                    }
                }
            } else {
                IslandButton(IslandRed, size = 48.dp, onClick = { onAction(IslandAction.CallEnd) }) {
                    PhoneGlyph(Modifier.size(22.dp), hangingUp = true)
                }
            }
        }
    }
}

@Composable
internal fun TimerPanel(timer: CountdownActivity, nowElapsed: Long, onAction: (IslandAction) -> Unit) {
    val left = timer.leftAt(nowElapsed)
    val progress = TimeFormat.progress(timer.endsAtElapsedMs - left, timer.startedAtElapsedMs, timer.endsAtElapsedMs)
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
            Text(timer.label.ifBlank { stringResource(R.string.timer) }, color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(TimeFormat.countdown(left), color = IslandOrange, fontSize = 13.sp)
        }
        IslandButton(Color(0xFF1C1C1E), onClick = { onAction(IslandAction.TimerToggle) }) {
            if (timer.paused) PlayGlyph(Modifier.size(11.dp)) else PauseGlyph(Modifier.size(11.dp))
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
            Text(watch.label.ifBlank { stringResource(R.string.stopwatch) }, color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
            Text(TimeFormat.duration(watch.spentAt(nowElapsed)), color = IslandDim, fontSize = 13.sp)
        }
        IslandButton(Color(0xFF1C1C1E), onClick = { onAction(IslandAction.TimerToggle) }) {
            if (watch.paused) PlayGlyph(Modifier.size(11.dp)) else PauseGlyph(Modifier.size(11.dp))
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
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IslandButton(Color(0xFF1C1C1E), size = 30.dp, onClick = { onAction(IslandAction.Dismiss) }) {
                CloseGlyph(Modifier.size(12.dp))
            }
            Text(
                text = stringResource(R.string.tap_to_open, notification.appLabel),
                color = IslandDim,
                fontSize = 11.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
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
        Artwork(
            notification.artwork,
            size = 40.dp,
            corner = 12.dp,
            onClick = { onAction(IslandAction.Open) },
        )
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
