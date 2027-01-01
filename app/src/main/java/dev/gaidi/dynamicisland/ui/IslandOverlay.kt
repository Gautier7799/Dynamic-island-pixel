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

/** The clock the island draws with: wall clock for calls, elapsed time for timers and music. */
private data class Clocks(val wall: Long, val elapsed: Long)

/**
 * The island itself: one shape that changes size, never a second window. The compact pill and the
 * open panel are the same composable, so the phone resizes the overlay as the shape animates and
 * no part of the screen is covered by an invisible window.
 *
 * [topInsetPx] places the pill over the camera hole the phone reports; the pill is black, so the
 * hole disappears inside it, the way iOS hides its sensor housing.
 */
@Composable
fun IslandOverlay(
    activity: IslandActivity,
    expanded: Boolean,
    topInsetPx: Float,
    onAction: (IslandAction) -> Unit,
    modifier: Modifier = Modifier,
) {
    val topInset = with(LocalDensity.current) { topInsetPx.toDp() }
    var clocks by remember { mutableStateOf(Clocks(System.currentTimeMillis(), SystemClock.elapsedRealtime())) }

    LaunchedEffect(activity.id, expanded) {
        while (true) {
            clocks = Clocks(System.currentTimeMillis(), SystemClock.elapsedRealtime())
            delay(if (expanded) 200 else 1000)
        }
    }

    val shape = RoundedCornerShape(if (expanded) 30.dp else 40.dp)

    Box(
        modifier = modifier
            .padding(top = topInset)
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
            if (state.first) ExpandedIsland(state.second, clocks, onAction) else CompactIsland(state.second, clocks, onAction)
        }
    }
}

@Composable
private fun CompactIsland(activity: IslandActivity, clocks: Clocks, onAction: (IslandAction) -> Unit) {
    Row(
        modifier = Modifier
            .height(37.dp)
            .clickable { onAction(IslandAction.ToggleExpanded) }
            .padding(horizontal = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        when (activity) {
            is MediaActivity -> {
                Artwork(activity.artwork, size = 22.dp, corner = 8.dp)
                Spacer(Modifier.width(8.dp))
                Text(
                    text = activity.title,
                    color = Color.White,
                    fontSize = 11.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.width(110.dp),
                )
                Spacer(Modifier.width(8.dp))
                Equalizer(playing = activity.isPlaying, modifier = Modifier.size(width = 16.dp, height = 14.dp))
            }

            is CallActivity -> {
                Dot(if (activity.state == CallState.Incoming) IslandGreen else IslandBlue)
                Spacer(Modifier.width(8.dp))
                Text(
                    text = activity.label,
                    color = Color.White,
                    fontSize = 11.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.width(120.dp),
                )
                activity.startedAtEpochMs?.let {
                    Spacer(Modifier.width(8.dp))
                    Text(TimeFormat.duration(clocks.wall - it), color = IslandDim, fontSize = 11.sp)
                }
            }

            is CountdownActivity -> {
                Text(
                    text = TimeFormat.countdown((activity.endsAtElapsedMs - clocks.elapsed).coerceAtLeast(0)),
                    color = IslandOrange,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                )
                Spacer(Modifier.width(10.dp))
                Text(activity.label, color = IslandDim, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }

            is StopwatchActivity -> {
                Dot(IslandGreen)
                Spacer(Modifier.width(8.dp))
                Text(
                    text = TimeFormat.duration((clocks.elapsed - activity.startedAtElapsedMs).coerceAtLeast(0)),
                    color = Color.White,
                    fontSize = 12.sp,
                )
                Spacer(Modifier.width(10.dp))
                Text(activity.label, color = IslandDim, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }

            is NotificationActivity -> {
                Dot(IslandBlue)
                Spacer(Modifier.width(8.dp))
                Text(activity.appLabel, color = Color.White, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Spacer(Modifier.width(6.dp))
                Text(
                    text = activity.current?.title.orEmpty(),
                    color = IslandDim,
                    fontSize = 11.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.width(110.dp),
                )
            }
        }
    }
}

@Composable
private fun ExpandedIsland(activity: IslandActivity, clocks: Clocks, onAction: (IslandAction) -> Unit) {
    Column(
        modifier = Modifier
            .width(340.dp)
            .padding(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 6.dp),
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
