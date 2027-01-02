package dev.gaidi.dynamicisland.model

/**
 * What the island can show. The declaration order *is* the priority order: a call takes the island
 * from a timer, a timer from music, music from a notification. iOS behaves the same way, and the
 * order is checked by IslandResolverTest so it cannot drift by accident.
 */
enum class ActivityKind { Call, Timer, Media, Notification, Charging, Weather }

/** One thing the island can display, however it arrived. */
sealed interface IslandActivity {
    val kind: ActivityKind

    /** Stable identity, so the same call or song does not restart the island's animation. */
    val id: String
}

enum class CallState { Incoming, Dialing, Active, Held }

data class CallActivity(
    override val id: String,
    val number: String? = null,
    val name: String? = null,
    val state: CallState = CallState.Incoming,
    /** Wall-clock start of the call, or null while it has not been answered. */
    val startedAtEpochMs: Long? = null,
) : IslandActivity {
    override val kind: ActivityKind get() = ActivityKind.Call

    val label: String
        get() = name?.takeIf { it.isNotBlank() } ?: number?.takeIf { it.isNotBlank() } ?: "Unknown caller"
}

data class CountdownActivity(
    override val id: String,
    val label: String,
    val endsAtElapsedMs: Long,
    val startedAtElapsedMs: Long,
    val paused: Boolean = false,
    /** What was left when it was paused. */
    val heldMs: Long = 0,
) : IslandActivity {
    override val kind: ActivityKind get() = ActivityKind.Timer

    fun leftAt(nowElapsedMs: Long): Long = if (paused) heldMs else (endsAtElapsedMs - nowElapsedMs).coerceAtLeast(0)
}

data class StopwatchActivity(
    override val id: String,
    val label: String,
    val startedAtElapsedMs: Long,
    val paused: Boolean = false,
    /** What had passed when it was paused. */
    val heldMs: Long = 0,
) : IslandActivity {
    override val kind: ActivityKind get() = ActivityKind.Timer

    fun spentAt(nowElapsedMs: Long): Long = if (paused) heldMs else (nowElapsedMs - startedAtElapsedMs).coerceAtLeast(0)
}

data class MediaActivity(
    override val id: String,
    val packageName: String,
    val appLabel: String,
    val title: String,
    val artist: String,
    val album: String? = null,
    /** A Bitmap on the device; the model keeps it untyped so it stays testable on the JVM. */
    val artwork: Any? = null,
    val isPlaying: Boolean = false,
    val positionMs: Long = 0,
    val durationMs: Long = 0,
    val speed: Float = 1f,
    val positionAtElapsedMs: Long = 0,
    /** The artwork's own colour, so the island wears the song rather than a fixed palette. */
    val accent: Int = NONE,
) : IslandActivity {
    companion object {
        /** No colour to wear: the island falls back to white. */
        const val NONE = -1
    }
    override val kind: ActivityKind get() = ActivityKind.Media

    /** Where playback has reached, allowing for the time since the session last reported a position. */
    fun positionAt(nowElapsedMs: Long): Long {
        if (!isPlaying || speed <= 0f) return positionMs
        val ahead = ((nowElapsedMs - positionAtElapsedMs).coerceAtLeast(0) * speed).toLong()
        val reached = positionMs + ahead
        return if (durationMs > 0) reached.coerceAtMost(durationMs) else reached
    }

    fun progressAt(nowElapsedMs: Long): Float {
        if (durationMs <= 0) return 0f
        return (positionAt(nowElapsedMs).toFloat() / durationMs).coerceIn(0f, 1f)
    }
}

data class NotificationItem(
    val key: String,
    val title: String,
    val text: String,
    val whenMs: Long,
)

data class NotificationActivity(
    override val id: String,
    val packageName: String,
    val appLabel: String,
    val items: List<NotificationItem>,
    val artwork: Any? = null,
    val index: Int = 0,
    /** The app's own colour, taken from its icon, so every message looks like the app it came from. */
    val accent: Int = NONE,
) : IslandActivity {
    override val kind: ActivityKind get() = ActivityKind.Notification

    companion object {
        const val NONE = -1
    }

    val current: NotificationItem? get() = items.getOrNull(index.coerceIn(0, (items.size - 1).coerceAtLeast(0)))

    val more: Int get() = (items.size - 1).coerceAtLeast(0)
}

/**
 * The charger, shown inside the capsule as iOS shows it: a bolt and the level, never a panel. It sits
 * below everything the user just did and above the weather.
 */
data class ChargingActivity(
    val level: Int,
    override val id: String = ID,
) : IslandActivity {
    override val kind: ActivityKind get() = ActivityKind.Charging

    companion object {
        const val ID = "charging"
    }
}

/**
 * The weather beside the camera, for people who want it there rather than in a widget. It sits last
 * in the priority order: anything the user just did takes the island from it.
 */
data class WeatherActivity(
    val temperatureC: Int,
    /** WMO weather code, as both Android weather providers and Open-Meteo report it. */
    val code: Int,
    override val id: String = "weather",
) : IslandActivity {
    override val kind: ActivityKind get() = ActivityKind.Weather

    val glyph: String
        get() = when (code) {
            0 -> "☀"
            1, 2 -> "⛅"
            3 -> "☁"
            45, 48 -> "≡"
            in 51..67, in 80..82 -> "☂"
            in 71..77, 85, 86 -> "❄"
            in 95..99 -> "⚡"
            else -> "☀"
        }

    val label: String
        get() = when (code) {
            0 -> "Clear"
            1, 2 -> "Partly cloudy"
            3 -> "Cloudy"
            45, 48 -> "Fog"
            in 51..57 -> "Drizzle"
            in 61..67 -> "Rain"
            in 80..82 -> "Showers"
            in 71..77 -> "Snow"
            85, 86 -> "Snow showers"
            in 95..99 -> "Thunderstorm"
            else -> "Weather"
        }
}

/** Which kinds the user has turned on. */
data class IslandSettings(
    val call: Boolean = true,
    val timer: Boolean = true,
    val media: Boolean = true,
    val notification: Boolean = true,
    val weather: Boolean = false,
    val hideNotificationContent: Boolean = false,
    /** True: the capsule is measured from the camera hole. False: the four numbers below are used. */
    val autoSize: Boolean = true,

    /** The resting capsule, in dp: width, height, distance from the top edge, sideways shift. */
    val pillWidthDp: Int = 96,
    val pillHeightDp: Int = 38,
    val topGapDp: Int = 4,
    val xOffsetDp: Int = 0,

    /** 0 calm, 1 as iOS, 2 quick. */
    val motionSpeed: Int = 1,
    /** 0 none, 1 as iOS, 2 lively. */
    val bounce: Int = 1,
    /** How long a banner stays. */
    val bannerSeconds: Int = 5,
    /** Apps whose notifications never reach the island. */
    val mutedApps: Set<String> = emptySet(),
) {
    val stiffness: Float get() = when (motionSpeed) { 0 -> 260f; 2 -> 800f; else -> 520f }
    val damping: Float get() = when (bounce) { 0 -> 1f; 2 -> 0.62f; else -> 0.8f }

    fun enabled(kind: ActivityKind): Boolean = when (kind) {
        ActivityKind.Call -> call
        ActivityKind.Timer -> timer
        ActivityKind.Media -> media
        ActivityKind.Notification -> notification
        ActivityKind.Charging -> true
        ActivityKind.Weather -> weather
    }
}

object IslandResolver {

    /** The one thing the island shows now: the highest priority that is worth showing, else null. */
    fun resolve(activities: List<IslandActivity>, settings: IslandSettings): IslandActivity? {
        var best: IslandActivity? = null
        for (activity in activities) {
            if (!settings.enabled(activity.kind)) continue
            if (!worthShowing(activity)) continue
            if (best == null || rank(activity) < rank(best)) best = activity
        }
        return best
    }

    /** Priority, lowest first. A paused clock stays on the island but gives way to music. */
    fun rank(activity: IslandActivity): Float {
        val paused = (activity is CountdownActivity && activity.paused) ||
            (activity is StopwatchActivity && activity.paused)
        return if (paused) ActivityKind.Media.ordinal + 0.5f else activity.kind.ordinal.toFloat()
    }

    /**
     * Music that is stopped has no business on the island; music that is paused still does, for a
     * while, which the caller decides by dropping the activity. A call, a timer and a notification
     * are worth showing for as long as they exist.
     */
    fun worthShowing(activity: IslandActivity): Boolean = when (activity) {
        is MediaActivity -> activity.title.isNotBlank()
        is NotificationActivity -> activity.items.isNotEmpty()
        else -> true
    }
}
