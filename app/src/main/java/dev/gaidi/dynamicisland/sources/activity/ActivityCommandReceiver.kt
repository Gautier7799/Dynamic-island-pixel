package dev.gaidi.dynamicisland.sources.activity

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import dev.gaidi.dynamicisland.service.IslandService

/**
 * The way another app, or a shortcut, starts a live activity: an intent rather than a binding, so
 * the sender needs nothing of this app's internals.
 */
class ActivityCommandReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        when (intent.action) {
            ACTION_START_TIMER -> {
                val seconds = intent.getLongExtra(EXTRA_SECONDS, 300).coerceIn(3, 24 * 3600)
                val id = intent.getStringExtra(EXTRA_ID) ?: LiveActivityEngine.COUNTDOWN_ID
                LiveActivityEngine.addCountdown(id, intent.getStringExtra(EXTRA_LABEL) ?: "Timer", seconds * 1000)
            }
            ACTION_START_STOPWATCH -> {
                val id = intent.getStringExtra(EXTRA_ID) ?: LiveActivityEngine.STOPWATCH_ID
                LiveActivityEngine.addStopwatch(id, intent.getStringExtra(EXTRA_LABEL) ?: "Stopwatch")
            }
            ACTION_CANCEL -> LiveActivityEngine.cancel(intent.getStringExtra(EXTRA_ID) ?: LiveActivityEngine.COUNTDOWN_ID)
        }
        startService(context)
    }

    private fun startService(context: Context) {
        runCatching { context.startForegroundService(Intent(context, IslandService::class.java)) }
    }

    companion object {
        const val ACTION_START_TIMER = "dev.gaidi.dynamicisland.action.START_TIMER"
        const val ACTION_START_STOPWATCH = "dev.gaidi.dynamicisland.action.START_STOPWATCH"
        const val ACTION_CANCEL = "dev.gaidi.dynamicisland.action.CANCEL_ACTIVITY"
        const val EXTRA_SECONDS = "seconds"
        const val EXTRA_LABEL = "label"
        const val EXTRA_ID = "id"
    }
}
