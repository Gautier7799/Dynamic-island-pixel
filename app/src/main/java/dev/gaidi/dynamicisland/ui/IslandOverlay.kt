package dev.gaidi.dynamicisland.ui

import android.os.SystemClock
import androidx.compose.animation.Crossfade
import androidx.compose.animation.animateContentSize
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
import androidx.compose.foundation.layout.offset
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
import androidx.compose.ui.text.style.TextOverflow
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
import dev.gaidi.dynamicisland.util.TimeFormat
import kotlinx.coroutines.delay

/** What a touch on the island asks the phone to do. */
enum class IslandAction {
    ToggleExpanded,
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
 * The island: one shape with a size the phone's own camera hole decides.
 *
 * The resting pill is taken from [IslandGeometry] — a little wider and taller than the hole, centred
 * on it — and its content never changes it. That is the whole point of the shape: on a Pixel 8 the
 * pill is about a third of the screen wide, so the status bar's clock and signal icons keep the room
 * they need beside it, which is the space Apple's island sits in. Only the open panel follows its
 * content, and both are the same composable, so the window resizes with the shape instead of a
 * second, invisible window covering the screen.
 */
@Composable
fun IslandOverlay(
    activity: IslandActivity,
    expanded: Boolean,
    hole: CameraHole?,
    screenWidthPx: Float,
    topInsetPx: Float,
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
        hole, screenWidthPx, density,
        contentHeightPx = 0f,
        widthDp = pill.widthDp,
        heightDp = pill.heightDp,
        topGapDp = pill.topGapDp,
        xOffsetDp = pill.xOffsetDp,
        auto = pill.auto,
    )

    val compactWidth = (compact.width / density).dp
    val compactHeight = (compact.height / density).dp
    val expandedWidth = (wide.width / density).dp
    // With a hole the pill sits on it and hides it, plus the gap the user chose; without one it
    // starts under the status bar.
    val top = ((if (hole != null) compact.top else topInsetPx + compact.top) / density).dp
    val shift = pill.xOffsetDp.dp

    var clocks by remember { mutableStateOf(Clocks(System.currentTimeMillis(), SystemClock.elapsedRealtime())) }
    LaunchedEffect(activity.id, expanded) {
        while (true) {
            clocks = Clocks(System.currentTimeMillis(), SystemClock.elapsedRealtime())
            delay(if (expanded) 200 else 1000)
        }
    }

    val shape = RoundedCornerShape(if (expanded) 28.dp else compactHeight / 2)

    Box(
        modifier = modifier
            .offset(x = shift)
            .padding(top = top)
            .animateContentSize(animationSpec = tween(320))
            .clip(shape)
            .background(IslandBlack)
            .pointerInput(expanded) {
                // A pull down closes the panel: the gesture iOS uses to put the island back.
                var dragged = 0f
                detectVerticalDragGestures(
                    onDragEnd = {
                        if (expanded && dragged > 40f) onAction(IslandAction.ToggleExpanded)
                        dragged = 0f
                    },
                    onVerticalDrag = { _, amount -> dragged += amount },
                )
            },
    ) {
        Crossfade(targetState = expanded to activity, animationSpec = tween(220), label = "island") { state ->
            if (state.first) {
                ExpandedIsland(state.second, clocks, expandedWidth, onAction)
            } else {
                val holeWidth = ((hole?.width ?: 0f) / density).dp
                CompactIsland(state.second, clocks, compactWidth, compactHeight, holeWidth, onAction)
            }
        }
    }
}

/**
 * The resting pill: one small icon on the left of the sensor, one small reading on the right.
 *
 * The group is centred with the camera hole's width between its halves, so the sensor keeps the
 * middle of the shape and nothing is drawn over it. Both halves have a fixed slot, so a long app
 * name can never stretch the pill — the shape is a fixed size and the content fits inside it or is
 * cut. That is what iOS does: the island is an indicator, not a caption.
 */
@Composable
private fun CompactIsland(
    activity: IslandActivity,
    clocks: Clocks,
    width: androidx.compose.ui.unit.Dp,
    height: androidx.compose.ui.unit.Dp,
    holeWidth: androidx.compose.ui.unit.Dp,
    onAction: (IslandAction) -> Unit,
) {
    val slot = 22.dp
    Row(
        modifier = Modifier
            .width(width)
            .height(height)
            .clickable { onAction(IslandAction.ToggleExpanded) },
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(slot), contentAlignment = Alignment.Center) {
            when (activity) {
                is MediaActivity -> Artwork(activity.artwork, size = 16.dp, corner = 6.dp)
                is CallActivity -> PhoneGlyph(
                    modifier = Modifier.size(13.dp),
                    color = if (activity.state == CallState.Incoming) IslandGreen else IslandBlue,
                )
                is CountdownActivity -> MiniRing(
                    progress = TimeFormat.progress(clocks.elapsed, activity.startedAtElapsedMs, activity.endsAtElapsedMs),
                    color = IslandOrange,
                    modifier = Modifier.size(16.dp),
                )
                is StopwatchActivity -> Dot(IslandGreen)
                is NotificationActivity -> Artwork(activity.artwork, size = 16.dp, corner = 5.dp)
            }
        }
        Spacer(Modifier.width((holeWidth - 4.dp).coerceAtLeast(6.dp)))
        Box(Modifier.size(slot), contentAlignment = Alignment.Center) {
            when (activity) {
                is MediaActivity -> Equalizer(
                    playing = activity.isPlaying,
                    modifier = Modifier.size(width = 14.dp, height = 11.dp),
                )
                is CallActivity -> Text(
                    text = activity.startedAtEpochMs?.let { TimeFormat.duration(clocks.wall - it) } ?: "",
                    color = Color.White,
                    fontSize = 10.sp,
                    maxLines = 1,
                )
                is CountdownActivity -> Text(
                    text = TimeFormat.countdown((activity.endsAtElapsedMs - clocks.elapsed).coerceAtLeast(0)),
                    color = IslandOrange,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                )
                is StopwatchActivity -> Text(
                    text = TimeFormat.duration((clocks.elapsed - activity.startedAtElapsedMs).coerceAtLeast(0)),
                    color = Color.White,
                    fontSize = 10.sp,
                    maxLines = 1,
                )
                is NotificationActivity -> Unit
            }
        }
    }
}

@Composable
private fun ExpandedIsland(
    activity: IslandActivity,
    clocks: Clocks,
    width: androidx.compose.ui.unit.Dp,
    onAction: (IslandAction) -> Unit,
) {
    Column(
        modifier = Modifier
            .width(width)
            .padding(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 6.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        when (activity) {
            is MediaActivity -> MediaPanel(activity, clocks.elapsed, onAction)
            is CallActivity -> CallPanel(activity, clocks.wall, onAction)
            is CountdownActivity -> TimerPanel(activity, clocks.elapsed, onAction)
            is StopwatchActivity -> StopwatchPanel(activity, clocks.elapsed, onAction)
            is NotificationActivity -> NotificationPanel(activity, onAction)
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
