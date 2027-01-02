package dev.gaidi.dynamicisland.ui

import android.content.res.Configuration
import android.os.SystemClock
import androidx.compose.ui.unit.IntOffset
import androidx.compose.foundation.layout.absoluteOffset
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.animation.scaleOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.gaidi.dynamicisland.geometry.CameraHole
import dev.gaidi.dynamicisland.geometry.IslandGeometry
import dev.gaidi.dynamicisland.model.ActivityKind
import dev.gaidi.dynamicisland.model.CallActivity
import dev.gaidi.dynamicisland.model.CallState
import dev.gaidi.dynamicisland.model.ChargingActivity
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
    OpenShade,
    MediaPlayPause,
    MediaNext,
    MediaPrevious,
    CallAnswer,
    CallEnd,
    Dismiss,
    TimerCancel,
    TimerToggle,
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
    val stiffness: Float = 520f,
    val damping: Float = 0.8f,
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
    onSeek: (Long) -> Unit = {},
) {
    // The service hides the window when the phone turns; this makes sure nothing is drawn either,
    // because the window's own report can lag a rotation by a frame or two.
    if (LocalConfiguration.current.orientation == Configuration.ORIENTATION_LANDSCAPE) return
    // Nothing is live, so nothing is drawn. An idle black pill is what stayed on the screen after a
    // notification was dismissed, and the phone's own camera hole already looks like an island.
    if (activity == null) return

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
    // The shape is exactly as tall as the window the service opened for it, so the panel can never
    // spill out of the black capsule the way it did when the two sizes were decided separately.
    val panelHeight = IslandGeometry.panelWindowHeightDp(activity?.kind ?: ActivityKind.Notification).dp

    var clocks by remember { mutableStateOf(Clocks(System.currentTimeMillis(), SystemClock.elapsedRealtime())) }
    LaunchedEffect(activity?.id, second?.id, expanded) {
        while (activity != null) {
            clocks = Clocks(System.currentTimeMillis(), SystemClock.elapsedRealtime())
            delay(if (expanded) 200 else 500)
        }
    }

    val haptics = LocalHapticFeedback.current
    val isExpanded by rememberUpdatedState(expanded)
    val shapeSpring = spring<Dp>(dampingRatio = pill.damping, stiffness = pill.stiffness)
    val shapeWidth = animateDpAsState(
        targetValue = if (expanded) expandedWidth else if (activity == null) idleWidth else activeWidth,
        animationSpec = shapeSpring,
        label = "width",
    )
    val shapeHeight = animateDpAsState(
        targetValue = if (expanded) panelHeight else height,
        animationSpec = shapeSpring,
        label = "height",
    )
    val radius = animateDpAsState(
        if (expanded) IslandGeometry.HIG_EXPANDED_RADIUS_DP.dp else height / 2,
        label = "radius",
    )

    // The springs are read while laying out and drawing, never while composing: the island then
    // re-lays itself out per frame instead of re-composing every panel, label and glyph with it.
    // Same motion, a fraction of the work — the trick the reference islands use.
    val shift = animateDpAsState(
        targetValue = if (expanded || pill.auto) 0.dp else pill.xOffsetDp.dp,
        animationSpec = shapeSpring,
        label = "shift",
    )
    // The bubble outlives its activity for as long as it takes to shrink away.
    var bubble by remember { mutableStateOf<IslandActivity?>(null) }
    if (second != null) bubble = second

    Box(
        modifier = modifier
            .fillMaxWidth()
            // The empty sides: a pull down still opens the shade, a tap closes an open panel.
            .pointerInput(Unit) {
                var pulled = 0f
                detectVerticalDragGestures(
                    onDragStart = { pulled = 0f },
                    onDragEnd = { if (!isExpanded && pulled > 20f) onAction(IslandAction.OpenShade) },
                    onVerticalDrag = { _, amount -> pulled += amount },
                )
            }
            .pointerInput(Unit) {
                detectTapGestures(onTap = { if (isExpanded) onAction(IslandAction.ToggleExpanded) })
            },
        contentAlignment = Alignment.TopCenter,
    ) {
    Box(
        modifier = Modifier
            // Centring comes from the window's own constraints, never from a remembered screen width:
            // a stale number is what put the capsule against the right edge of the screen.
            .wrapContentWidth(Alignment.CenterHorizontally)
            .absoluteOffset { IntOffset(shift.value.roundToPx(), 0) }
            .layout { measurable, _ ->
                val width = shapeWidth.value.roundToPx()
                val height = shapeHeight.value.roundToPx()
                val placeable = measurable.measure(Constraints.fixed(width, height))
                layout(width, height) { placeable.place(0, 0) }
            }
            .graphicsLayer {
                shape = RoundedCornerShape(radius.value)
                clip = true
            }
            .background(IslandBlack)
            .combinedClickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                // A tap opens the panel; a long press opens the app behind it. Tapping the island and
                // landing in the music app — as a tap used to do — is not what an island should do.
                // As on iOS: a tap opens the app, a long press opens the island.
                onClick = { onAction(IslandAction.Open) },
                onLongClick = {
                    if (activity != null) {
                        haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                        onAction(IslandAction.ToggleExpanded)
                    }
                },
            )
            // Keyed on Unit on purpose: a detector rebuilt when the island opens is cancelled in the
            // middle of the drag, and the pointer stream is lost — the island then looks frozen.
            .pointerInput(Unit) {
                var dragged = 0f
                detectVerticalDragGestures(
                    onDragStart = { dragged = 0f },
                    onDragEnd = { if (isExpanded && dragged < -20f) onAction(IslandAction.ToggleExpanded) },
                    onVerticalDrag = { _, amount -> dragged += amount },
                )
            },
    ) {
        AnimatedContent(
            targetState = expanded to activity,
            // Keyed by identity: a new song position must not restart the animation.
            contentKey = { it.first to it.second?.id },
            transitionSpec = {
                (fadeIn(tween(180, delayMillis = 40)) + scaleIn(tween(220, delayMillis = 40), initialScale = 0.85f))
                    .togetherWith(fadeOut(tween(80)) + scaleOut(tween(120), targetScale = 0.85f))
                    .using(SizeTransform(clip = false))
            },
            contentAlignment = Alignment.Center,
            label = "island",
        ) { (open, shown) ->
            when {
                shown == null -> Unit
                open -> ExpandedIsland(shown, clocks, expandedWidth, height, onAction, onSeek)
                else -> CompactIsland(shown, clocks)
            }
        }
    }
        // A second activity is its own small circle beside the capsule, which stays on the camera.
        AnimatedVisibility(
            visible = !expanded && second != null,
            enter = fadeIn() + scaleIn(),
            exit = fadeOut() + scaleOut(),
            modifier = Modifier.absoluteOffset {
                IntOffset((shift.value + shapeWidth.value / 2 + 6.dp + height / 2).roundToPx(), 0)
            },
        ) {
            Box(
                modifier = Modifier
                    .size(height)
                    .clip(CircleShape)
                    .background(IslandBlack)
                    .clickable { onAction(IslandAction.OpenSecond) },
                contentAlignment = Alignment.Center,
            ) { bubble?.let { Leading(it, clocks) } }
        }
    }
}

@Composable
private fun Leading(activity: IslandActivity, clocks: Clocks) {
    when (activity) {
        is MediaActivity -> Artwork(activity.artwork, size = 22.dp, corner = 7.dp)
        is CallActivity -> PhoneGlyph(Modifier.size(16.dp), color = IslandGreen)
        is CountdownActivity -> MiniRing(
            progress = TimeFormat.progress(
                activity.endsAtElapsedMs - activity.leftAt(clocks.elapsed),
                activity.startedAtElapsedMs,
                activity.endsAtElapsedMs,
            ),
            color = IslandOrange,
            modifier = Modifier.size(18.dp),
        )
        is StopwatchActivity -> Dot(IslandOrange)
        is NotificationActivity -> Artwork(activity.artwork, size = 22.dp, corner = 6.dp)
        is WeatherActivity -> Text(activity.glyph, color = WeatherBlue, fontSize = 13.sp)
        is ChargingActivity -> BoltGlyph(Modifier.size(width = 11.dp, height = 15.dp), color = IslandGreen)
    }
}

/** One indicator at each end, and the camera's room left empty between them. */
@Composable
private fun CompactIsland(activity: IslandActivity, clocks: Clocks) {
    Row(
        // The capsule already has the size the spring asked for; repeating it here would read the
        // spring back in composition and bring per-frame recomposition straight back.
        modifier = Modifier.fillMaxSize().padding(horizontal = 8.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Leading(activity, clocks)
        val reading = when (activity) {
            is CallActivity -> activity.startedAtEpochMs?.let { TimeFormat.duration(clocks.wall - it) }.orEmpty()
            is CountdownActivity -> TimeFormat.countdown(activity.leftAt(clocks.elapsed))
            is StopwatchActivity -> TimeFormat.duration(activity.spentAt(clocks.elapsed))
            is WeatherActivity -> "${activity.temperatureC}°"
            is ChargingActivity -> "${activity.level}%"
            else -> null
        }
        if (activity is MediaActivity) {
            Equalizer(
                playing = activity.isPlaying,
                modifier = Modifier.size(width = 16.dp, height = 13.dp),
                color = accentOf(activity),
            )
        } else if (reading != null) {
            Text(
                text = reading,
                color = when (activity) {
                    is CallActivity, is ChargingActivity -> IslandGreen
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
    onSeek: (Long) -> Unit,
) {
    // Apple's own inset is 20 pt, and the camera keeps its room at the top. The panel fills the shape
    // it was given, so nothing is left hanging in an empty black band — the layout Apple ships has no
    // drag handle either, so that is gone: a swipe up or a tap closes the island.
    Column(
        modifier = Modifier
            .width(width)
            .fillMaxHeight()
            .padding(
                start = IslandGeometry.HIG_EXPANDED_PADDING_DP.dp,
                end = IslandGeometry.HIG_EXPANDED_PADDING_DP.dp,
                top = cameraRoom + 6.dp,
                bottom = IslandGeometry.HIG_EXPANDED_PADDING_DP.dp,
            ),
        verticalArrangement = Arrangement.SpaceBetween,
    ) {
        when (activity) {
            is MediaActivity -> MediaPanel(activity, clocks.elapsed, onAction, onSeek)
            is CallActivity -> CallPanel(activity, clocks.wall, onAction)
            is CountdownActivity -> TimerPanel(activity, clocks.elapsed, onAction)
            is StopwatchActivity -> StopwatchPanel(activity, clocks.elapsed, onAction)
            is NotificationActivity -> NotificationPanel(activity, onAction)
            is WeatherActivity -> WeatherPanel(activity)
            is ChargingActivity -> Unit
        }
    }
}

@Composable
private fun Dot(color: Color) {
    Box(Modifier.size(8.dp).clip(RoundedCornerShape(4.dp)).background(color))
}
