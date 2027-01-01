package dev.gaidi.dynamicisland.ui

import android.os.SystemClock
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.unit.Dp
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.gaidi.dynamicisland.geometry.CameraHole
import dev.gaidi.dynamicisland.geometry.IslandGeometry
import dev.gaidi.dynamicisland.model.CallActivity
import dev.gaidi.dynamicisland.model.CallState
import dev.gaidi.dynamicisland.model.CountdownActivity
import dev.gaidi.dynamicisland.model.IslandActivity
import dev.gaidi.dynamicisland.model.MediaActivity
import dev.gaidi.dynamicisland.model.NotificationActivity
import dev.gaidi.dynamicisland.model.StopwatchActivity
import dev.gaidi.dynamicisland.model.WeatherActivity
import dev.gaidi.dynamicisland.util.TimeFormat
import kotlinx.coroutines.delay

/** What a touch on the island asks the phone to do. */
enum class IslandAction {
    ToggleExpanded,
    Open,
    OpenSecond,
    MediaPlayPause,
    MediaNext,
    MediaPrevious,
    CallAnswer,
    CallEnd,
    Dismiss,
    TimerCancel,
}

internal val IslandBlack = Color(0xFF000000)
internal val IslandDim = Color(0xFF8E8E93)
internal val IslandGreen = Color(0xFF30D158)
internal val IslandBlue = Color(0xFF0A84FF)
internal val IslandRed = Color(0xFFFF453A)
internal val IslandOrange = Color(0xFFFF9F0A)

/** The capsule as the user set it, in dp. */
data class PillSpec(
    val auto: Boolean = true,
    val widthDp: Float = IslandGeometry.COMPACT_MIN_WIDTH_DP,
    val heightDp: Float = IslandGeometry.COMPACT_HEIGHT_DP,
    val topGapDp: Float = IslandGeometry.DEFAULT_TOP_GAP_DP,
    val xOffsetDp: Float = 0f,
)

/** The clock the island draws with: wall clock for calls, elapsed time for timers and music. */
private data class Clocks(val wall: Long, val elapsed: Long)

/**
 * The island: a black capsule on the camera hole that springs open into a panel. With nothing to
 * show it stays as an empty capsule. A tap opens the app, a long press opens the panel, a swipe up
 * closes it, and a second live activity sits beside it as a small bubble.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun IslandOverlay(
    activity: IslandActivity?,
    second: IslandActivity?,
    expanded: Boolean,
    hole: CameraHole?,
    screenWidthPx: Float,
    pill: PillSpec,
    onAction: (IslandAction) -> Unit,
    modifier: Modifier = Modifier,
) {
    val density = LocalDensity.current.density
    val compact = IslandGeometry.compact(
        hole, screenWidthPx, density,
        widthDp = pill.widthDp,
        heightDp = pill.heightDp,
        topGapDp = pill.topGapDp,
        xOffsetDp = pill.xOffsetDp,
        auto = pill.auto,
    )
    val wide = IslandGeometry.expanded(
        hole, screenWidthPx, density, 0f,
        pill.widthDp, pill.heightDp, pill.topGapDp, pill.xOffsetDp, pill.auto,
    )
    val height = (compact.height / density).dp
    val idleWidth = (compact.width / density).dp
    val activeWidth = idleWidth + 28.dp
    val expandedWidth = (wide.width / density).dp

    var clocks by remember { mutableStateOf(Clocks(System.currentTimeMillis(), SystemClock.elapsedRealtime())) }
    LaunchedEffect(activity?.id, second?.id, expanded) {
        while (activity != null) {
            clocks = Clocks(System.currentTimeMillis(), SystemClock.elapsedRealtime())
            delay(if (expanded) 200 else 500)
        }
    }

    val haptics = LocalHapticFeedback.current
    val radius by animateDpAsState(if (expanded) 40.dp else height / 2, label = "radius")

    Row(modifier, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        Box(
            modifier = Modifier
                .clip(RoundedCornerShape(radius))
                .background(IslandBlack)
                .combinedClickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = { if (!expanded) onAction(IslandAction.Open) },
                    onLongClick = {
                        if (!expanded && activity != null) {
                            haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                            onAction(IslandAction.ToggleExpanded)
                        }
                    },
                )
                .pointerInput(expanded) {
                    var dragged = 0f
                    detectVerticalDragGestures(
                        onDragStart = { dragged = 0f },
                        onDragEnd = { if (expanded && dragged < -20f) onAction(IslandAction.ToggleExpanded) },
                        onVerticalDrag = { _, amount -> dragged += amount },
                    )
                },
        ) {
            AnimatedContent(
                targetState = expanded to activity,
                // Keyed by identity: a new song position must not restart the animation.
                contentKey = { it.first to it.second?.id },
                transitionSpec = {
                    fadeIn(tween(220, delayMillis = 60)) togetherWith fadeOut(tween(90)) using
                        SizeTransform { _, _ -> spring(dampingRatio = 0.72f, stiffness = 380f) }
                },
                contentAlignment = Alignment.TopCenter,
                label = "island",
            ) { (open, shown) ->
                when {
                    shown == null -> Box(Modifier.size(idleWidth, height))
                    open -> ExpandedIsland(shown, clocks, expandedWidth, height, onAction)
                    else -> CompactIsland(shown, clocks, activeWidth, height)
                }
            }
        }
        if (second != null) {
            Box(
                Modifier
                    .size(height)
                    .clip(CircleShape)
                    .background(IslandBlack)
                    .clickable { onAction(IslandAction.OpenSecond) },
                contentAlignment = Alignment.Center,
            ) { Leading(second, clocks) }
        }
    }
}

@Composable
private fun Leading(activity: IslandActivity, clocks: Clocks) {
    when (activity) {
        is MediaActivity -> Artwork(activity.artwork, size = 22.dp, corner = 7.dp)
        is CallActivity -> PhoneGlyph(Modifier.size(16.dp), color = IslandGreen)
        is CountdownActivity -> MiniRing(
            progress = TimeFormat.progress(clocks.elapsed, activity.startedAtElapsedMs, activity.endsAtElapsedMs),
            color = IslandOrange,
            modifier = Modifier.size(18.dp),
        )
        is StopwatchActivity -> Dot(IslandOrange)
        is NotificationActivity -> Artwork(activity.artwork, size = 22.dp, corner = 6.dp)
        is WeatherActivity -> Text(activity.glyph, color = WeatherBlue, fontSize = 13.sp)
    }
}

/** One indicator at each end, and the camera's room left empty between them. */
@Composable
private fun CompactIsland(activity: IslandActivity, clocks: Clocks, width: Dp, height: Dp) {
    Row(
        modifier = Modifier.width(width).height(height).padding(horizontal = 8.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Leading(activity, clocks)
        val reading = when (activity) {
            is CallActivity -> activity.startedAtEpochMs?.let { TimeFormat.duration(clocks.wall - it) }.orEmpty()
            is CountdownActivity -> TimeFormat.countdown((activity.endsAtElapsedMs - clocks.elapsed).coerceAtLeast(0))
            is StopwatchActivity -> TimeFormat.duration((clocks.elapsed - activity.startedAtElapsedMs).coerceAtLeast(0))
            is WeatherActivity -> "${activity.temperatureC}°"
            else -> null
        }
        if (activity is MediaActivity) {
            Equalizer(playing = activity.isPlaying, modifier = Modifier.size(width = 16.dp, height = 13.dp))
        } else if (reading != null) {
            Text(
                text = reading,
                color = when (activity) {
                    is CallActivity -> IslandGreen
                    is WeatherActivity -> WeatherBlue
                    else -> IslandOrange
                },
                fontSize = 11.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
            )
        }
    }
}

@Composable
private fun ExpandedIsland(
    activity: IslandActivity,
    clocks: Clocks,
    width: Dp,
    cameraRoom: Dp,
    onAction: (IslandAction) -> Unit,
) {
    Column(
        modifier = Modifier
            .width(width)
            .padding(start = 16.dp, end = 16.dp, top = cameraRoom, bottom = 6.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        when (activity) {
            is MediaActivity -> MediaPanel(activity, clocks.elapsed, onAction)
            is CallActivity -> CallPanel(activity, clocks.wall, onAction)
            is CountdownActivity -> TimerPanel(activity, clocks.elapsed, onAction)
            is StopwatchActivity -> StopwatchPanel(activity, clocks.elapsed, onAction)
            is NotificationActivity -> NotificationPanel(activity, onAction)
            is WeatherActivity -> WeatherPanel(activity)
        }
        CollapseHandle { onAction(IslandAction.ToggleExpanded) }
    }
}

@Composable
private fun CollapseHandle(onCollapse: () -> Unit) {
    Box(Modifier.fillMaxWidth().height(14.dp), contentAlignment = Alignment.Center) {
        Box(
            Modifier
                .size(width = 40.dp, height = 4.dp)
                .clip(RoundedCornerShape(2.dp))
                .background(Color(0xFF3A3A3C))
                .clickable { onCollapse() },
        )
    }
}

@Composable
private fun Dot(color: Color) {
    Box(Modifier.size(8.dp).clip(RoundedCornerShape(4.dp)).background(color))
}
