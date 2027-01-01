package dev.gaidi.dynamicisland.model

/**
 * What the island can show. The declaration order *is* the priority order: a call takes the island
 * from a timer, a timer from music, music from a notification. iOS behaves the same way, and the
 * order is checked by IslandResolverTest so it cannot drift by accident.
 */
enum class ActivityKind { Call, Timer, Media, Notification }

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
) : IslandActivity {
    override val kind: ActivityKind get() = ActivityKind.Timer
}

data class StopwatchActivity(
    override val id: String,
    val label: String,
    val startedAtElapsedMs: Long,
) : IslandActivity {
    override val kind: ActivityKind get() = ActivityKind.Timer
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
) : IslandActivity {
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
) : IslandActivity {
    override val kind: ActivityKind get() = ActivityKind.Notification

    val current: NotificationItem? get() = items.getOrNull(index.coerceIn(0, (items.size - 1).coerceAtLeast(0)))

    val more: Int get() = (items.size - 1).coerceAtLeast(0)
}

/** Which kinds the user has turned on. */
data class IslandSettings(
    val call: Boolean = true,
    val timer: Boolean = true,
    val media: Boolean = true,
    val notification: Boolean = true,
    val hideNotificationContent: Boolean = false,
    /** True: the capsule is measured from the camera hole. False: the four numbers below are used. */
    val autoSize: Boolean = true,

    /** The resting capsule, in dp: width, height, distance from the top edge, sideways shift. */
    val pillWidthDp: Int = 96,
    val pillHeightDp: Int = 38,
    val topGapDp: Int = 4,
    val xOffsetDp: Int = 0,
) {
    fun enabled(kind: ActivityKind): Boolean = when (kind) {
        ActivityKind.Call -> call
        ActivityKind.Timer -> timer
        ActivityKind.Media -> media
        ActivityKind.Notification -> notification
    }
}

object IslandResolver {

    /** The one thing the island shows now: the highest priority that is worth showing, else null. */
    fun resolve(activities: List<IslandActivity>, settings: IslandSettings): IslandActivity? {
        var best: IslandActivity? = null
        for (activity in activities) {
            if (!settings.enabled(activity.kind)) continue
            if (!worthShowing(activity)) continue
            if (best == null || activity.kind.ordinal < best.kind.ordinal) best = activity
        }
        return best
    }

    /**
     * Music that is stopped has no business on the island; music that is paused still does, for a
     * while, which the caller decides by dropping the activity. A call, a timer and a notification
     * are worth showing for as long as they exist.
     */
    fun worthShowing(activity: IslandActivity): Boolean = when (activity) {
        is MediaActivity -> activity.title.isNotBlank()
        is NotificationActivity -> activity.items.isNotEmpty()
        is CountdownActivity -> !activity.paused
        else -> true
    }
}
