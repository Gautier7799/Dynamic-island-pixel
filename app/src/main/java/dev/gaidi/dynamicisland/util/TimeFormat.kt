package dev.gaidi.dynamicisland.util

/**
 * The numbers the island puts on a clock, kept apart from Android so they can be tested.
 *
 * Two roundings, because they answer different questions: a call or a stopwatch counts *up*, so it
 * shows whole seconds that have already passed (floor); a countdown counts *down*, so it shows the
 * second it is still inside (ceil) and only reads 0:00 once the time is gone.
 */
object TimeFormat {

    /** "0:07", "12:05", "1:02:03": time already spent, to the second. */
    fun duration(millis: Long): String = format(millis.coerceAtLeast(0) / 1000)

    /** The same shape for time left, rounding up so a timer never reads 0:00 while it still runs. */
    fun countdown(millisLeft: Long): String = format((millisLeft.coerceAtLeast(0) + 999) / 1000)

    /** 0..1 of a countdown that has run from [startedAt] to [endsAt]. */
    fun progress(now: Long, startedAt: Long, endsAt: Long): Float {
        val span = endsAt - startedAt
        if (span <= 0) return 1f
        return ((now - startedAt).toFloat() / span).coerceIn(0f, 1f)
    }

    fun remaining(now: Long, endsAt: Long): Long = (endsAt - now).coerceAtLeast(0)

    private fun format(totalSeconds: Long): String {
        val hours = totalSeconds / 3600
        val minutes = (totalSeconds % 3600) / 60
        val seconds = totalSeconds % 60
        return if (hours > 0) "$hours:${two(minutes)}:${two(seconds)}" else "$minutes:${two(seconds)}"
    }

    private fun two(value: Long): String = if (value < 10) "0$value" else value.toString()
}
