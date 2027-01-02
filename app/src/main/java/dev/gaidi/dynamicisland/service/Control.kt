package dev.gaidi.dynamicisland.service

import android.util.Log
import dev.gaidi.dynamicisland.model.IslandActivity
import dev.gaidi.dynamicisland.model.CallActivity
import dev.gaidi.dynamicisland.model.ChargingActivity
import dev.gaidi.dynamicisland.model.CountdownActivity
import dev.gaidi.dynamicisland.model.MediaActivity
import dev.gaidi.dynamicisland.model.NotificationActivity
import dev.gaidi.dynamicisland.model.StopwatchActivity
import dev.gaidi.dynamicisland.sources.activity.LiveActivityEngine
import dev.gaidi.dynamicisland.sources.call.CallSource
import dev.gaidi.dynamicisland.sources.media.MediaSource
import dev.gaidi.dynamicisland.ui.IslandAction

/**
 * What a tap on the island does, kept in one place so the UI knows nothing of Android's services.
 *
 * Every call is guarded: a permission taken away, or a music app that has gone, must leave the
 * island usable rather than crash the process that draws it.
 */
object Control {

    private var media: MediaSource? = null
    private var calls: CallSource? = null

    fun attach(media: MediaSource?, calls: CallSource?) {
        this.media = media
        this.calls = calls
    }

    fun perform(action: IslandAction, activity: IslandActivity?, onDone: () -> Unit) {
        val worked = runCatching {
            when (action) {
                IslandAction.MediaPlayPause -> media?.playPause().let { true }
                IslandAction.MediaNext -> media?.next().let { true }
                IslandAction.MediaPrevious -> media?.previous().let { true }
                IslandAction.CallAnswer -> calls?.answer() ?: false
                IslandAction.CallEnd -> calls?.end() ?: false
                IslandAction.Dismiss -> dismiss(activity)
                IslandAction.TimerCancel -> cancel(activity)
                IslandAction.TimerToggle -> activity?.let {
                    LiveActivityEngine.togglePause(it.id.removePrefix(LiveActivityEngine.ID_PREFIX))
                    true
                } ?: false
                IslandAction.ToggleExpanded, IslandAction.Open, IslandAction.OpenSecond, IslandAction.OpenShade -> true
            }
        }.onFailure { Log.i(TAG, "action $action failed: ${it.message}") }.getOrDefault(false)
        // Music controls leave the panel open, as on iOS.
        val closes = action == IslandAction.Dismiss || action == IslandAction.TimerCancel || action == IslandAction.CallEnd
        if (worked && closes) onDone()
    }

    private fun dismiss(activity: IslandActivity?): Boolean = when (activity) {
        null -> false
        // A running timer or stopwatch is not a notification: closing its card has to stop it,
        // otherwise the cross closes the panel and the clock keeps running behind it.
        is CountdownActivity, is StopwatchActivity -> cancel(activity)
        is CallActivity -> false
        else -> {
            IslandStateBus.withdraw(activity.id)
            true
        }
    }

    private fun cancel(activity: IslandActivity?): Boolean {
        val id = activity?.id ?: return false
        LiveActivityEngine.cancel(id.removePrefix(LiveActivityEngine.ID_PREFIX))
        IslandStateBus.withdraw(id)
        return true
    }

    private const val TAG = "IslandControl"
}
