package dev.gaidi.dynamicisland.sources.activity

import android.os.Handler
import android.os.Looper
import dev.gaidi.dynamicisland.model.CountdownActivity
import dev.gaidi.dynamicisland.model.IslandActivity
import dev.gaidi.dynamicisland.model.NotificationActivity
import dev.gaidi.dynamicisland.model.NotificationItem
import dev.gaidi.dynamicisland.model.StopwatchActivity
import dev.gaidi.dynamicisland.service.IslandStateBus

/**
 * The live activities: timers and stopwatches now, more kinds later.
 *
 * The engine owns only the clock, not the drawing: a kind publishes an [IslandActivity] on the bus
 * and the island renders it. A new kind is a new data class in the model and a branch in the UI;
 * nothing here needs to know about it.
 */
object LiveActivityEngine {

    private val handler = Handler(Looper.getMainLooper())
    private var running = false

    /** Words for the finished-timer banner, handed over by the service in the phone's language. */
    var doneText = "Time is up"
    var timerName = "Timer"

    private data class Countdown(
        val label: String,
        val totalMs: Long,
        var endsAt: Long,
        var startedAt: Long,
        var paused: Boolean = false,
        var remainingWhenPaused: Long = 0,
    )

    private data class Stopwatch(val label: String, var startedAt: Long, var paused: Boolean = false, var held: Long = 0)

    private val countdowns = mutableMapOf<String, Countdown>()
    private val stopwatches = mutableMapOf<String, Stopwatch>()

    fun start() {
        if (running) return
        running = true
        handler.post(tick)
    }

    fun stopAll() {
        countdowns.clear()
        stopwatches.clear()
        IslandStateBus.withdrawKind(ID_PREFIX)
        running = false
        handler.removeCallbacksAndMessages(null)
    }

    fun addCountdown(id: String, label: String, durationMs: Long) {
        val now = android.os.SystemClock.elapsedRealtime()
        countdowns[id] = Countdown(label, durationMs, now + durationMs, now)
        publishAll()
    }

    fun addStopwatch(id: String, label: String) {
        stopwatches[id] = Stopwatch(label, android.os.SystemClock.elapsedRealtime())
        publishAll()
    }

    fun togglePause(id: String) {
        val now = android.os.SystemClock.elapsedRealtime()
        countdowns[id]?.let { c ->
            if (c.paused) {
                c.endsAt = now + c.remainingWhenPaused
                c.startedAt = now - (c.totalMs - c.remainingWhenPaused)
                c.paused = false
            } else {
                c.remainingWhenPaused = (c.endsAt - now).coerceAtLeast(0)
                c.paused = true
            }
        }
        stopwatches[id]?.let { s ->
            if (s.paused) {
                s.startedAt = now - s.held
                s.paused = false
            } else {
                s.held = now - s.startedAt
                s.paused = true
            }
        }
        publishAll()
    }

    fun cancel(id: String) {
        countdowns.remove(id)
        stopwatches.remove(id)
        IslandStateBus.withdraw("$ID_PREFIX$id")
    }

    /** The ids the tests and the settings screen use: a countdown and a stopwatch, one each. */
    const val COUNTDOWN_ID = "countdown"
    const val STOPWATCH_ID = "stopwatch"
    const val ID_PREFIX = "timer:"

    private val tick = object : Runnable {
        override fun run() {
            publishAll()
            handler.postDelayed(this, 500)
        }
    }

    private fun publishAll() {
        val now = android.os.SystemClock.elapsedRealtime()
        val finished = countdowns.filterValues { !it.paused && it.endsAt <= now }.keys
        for (id in finished.toList()) {
            val label = countdowns.remove(id)?.label ?: continue
            IslandStateBus.withdraw("$ID_PREFIX$id")
            val item = NotificationItem("done:$id", label.ifBlank { timerName }, doneText, System.currentTimeMillis())
            IslandStateBus.publish(
                NotificationActivity(id = "notify:done", packageName = "timer", appLabel = timerName, items = listOf(item)),
            )
        }
        for ((id, c) in countdowns) {
            IslandStateBus.publish(
                CountdownActivity(
                    id = "$ID_PREFIX$id",
                    label = c.label,
                    endsAtElapsedMs = c.endsAt,
                    startedAtElapsedMs = c.startedAt,
                    paused = c.paused,
                    heldMs = c.remainingWhenPaused,
                ),
            )
        }
        for ((id, s) in stopwatches) {
            IslandStateBus.publish(
                StopwatchActivity(
                    id = "$ID_PREFIX$id",
                    label = s.label,
                    startedAtElapsedMs = s.startedAt,
                    paused = s.paused,
                    heldMs = s.held,
                ),
            )
        }
    }

    /** Every activity the engine is running, for the settings screen and for tests. */
    fun snapshot(): List<IslandActivity> = countdowns.map { (id, c) ->
        CountdownActivity("$ID_PREFIX$id", c.label, c.endsAt, c.startedAt, c.paused, c.remainingWhenPaused)
    } + stopwatches.map { (id, s) ->
        StopwatchActivity("$ID_PREFIX$id", s.label, s.startedAt, s.paused, s.held)
    }
}
