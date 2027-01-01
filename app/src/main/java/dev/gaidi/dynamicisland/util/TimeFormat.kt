package dev.gaidi.dynamicisland.util

/** The numbers the island puts on a timer, kept apart from Android so they can be tested. */
object TimeFormat {

    /** "0:07", "12:05", "1:02:03": what a call duration or a countdown shows. */
    fun duration(millis: Long): String {
        val total = (millis.coerceAtLeast(0) + 999) / 1000 // a countdown shows 0:01 while a second is left
        val hours = total / 3600
        val minutes = (total % 3600) / 60
        val seconds = total % 60
        return if (hours > 0) "$hours:${two(minutes)}:${two(seconds)}" else "$minutes:${two(seconds)}"
    }

    /** A countdown's clock: exactly the time left, rounded down so it reaches 0:00 when it ends. */
    fun countdown(millisLeft: Long): String = duration((millisLeft.coerceAtLeast(0) / 1000 - 1).coerceAtLeast(0) * 1000)

    /** 0..1 of a countdown that has run from [startedAt] to [endsAt]. */
    fun progress(now: Long, startedAt: Long, endsAt: Long): Float {
        val span = endsAt - startedAt
        if (span <= 0) return 1f
        return ((now - startedAt).toFloat() / span).coerceIn(0f, 1f)
    }

    fun remaining(now: Long, endsAt: Long): Long = (endsAt - now).coerceAtLeast(0)

    private fun two(value: Long): String = if (value < 10) "0$value" else value.toString()
}
