package dev.gaidi.dynamicisland.settings

import android.content.Context
import dev.gaidi.dynamicisland.model.IslandSettings
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** The user's choices, stored plainly and read as a flow so the island follows a change at once. */
class Prefs(context: Context) {

    private val prefs = context.applicationContext.getSharedPreferences(NAME, Context.MODE_PRIVATE)

    private val _settings = MutableStateFlow(read())
    val settings: StateFlow<IslandSettings> = _settings.asStateFlow()

    fun read(): IslandSettings = IslandSettings(
        call = prefs.getBoolean(KEY_CALL, true),
        timer = prefs.getBoolean(KEY_TIMER, true),
        media = prefs.getBoolean(KEY_MEDIA, true),
        notification = prefs.getBoolean(KEY_NOTIFICATION, true),
        weather = prefs.getBoolean(KEY_WEATHER, false),
        hideNotificationContent = prefs.getBoolean(KEY_PRIVATE, false),
        autoSize = prefs.getBoolean(KEY_AUTO, true),
        pillWidthDp = prefs.getInt(KEY_WIDTH, 96).coerceIn(70, 190),
        pillHeightDp = prefs.getInt(KEY_HEIGHT, 38).coerceIn(28, 64),
        topGapDp = prefs.getInt(KEY_TOP_GAP, 4).coerceIn(0, 48),
        xOffsetDp = prefs.getInt(KEY_X_OFFSET, 0).coerceIn(-60, 60),
        motionSpeed = prefs.getInt(KEY_SPEED, 1).coerceIn(0, 2),
        bounce = prefs.getInt(KEY_BOUNCE, 1).coerceIn(0, 2),
        bannerSeconds = prefs.getInt(KEY_BANNER, 5).coerceIn(3, 10),
        mutedApps = prefs.getStringSet(KEY_MUTED, emptySet())?.toSet() ?: emptySet(),
    )

    fun update(change: (IslandSettings) -> IslandSettings) {
        val next = change(_settings.value)
        prefs.edit()
            .putBoolean(KEY_CALL, next.call)
            .putBoolean(KEY_TIMER, next.timer)
            .putBoolean(KEY_MEDIA, next.media)
            .putBoolean(KEY_NOTIFICATION, next.notification)
            .putBoolean(KEY_WEATHER, next.weather)
            .putBoolean(KEY_PRIVATE, next.hideNotificationContent)
            .putBoolean(KEY_AUTO, next.autoSize)
            .putInt(KEY_WIDTH, next.pillWidthDp)
            .putInt(KEY_HEIGHT, next.pillHeightDp)
            .putInt(KEY_TOP_GAP, next.topGapDp)
            .putInt(KEY_X_OFFSET, next.xOffsetDp)
            .putInt(KEY_SPEED, next.motionSpeed)
            .putInt(KEY_BOUNCE, next.bounce)
            .putInt(KEY_BANNER, next.bannerSeconds)
            .putStringSet(KEY_MUTED, next.mutedApps)
            .apply()
        _settings.value = next
    }

    var enabled: Boolean
        get() = prefs.getBoolean(KEY_ENABLED, true)
        set(value) = prefs.edit().putBoolean(KEY_ENABLED, value).apply()

    companion object {
        private const val NAME = "island"
        private const val KEY_CALL = "call"
        private const val KEY_TIMER = "timer"
        private const val KEY_MEDIA = "media"
        private const val KEY_NOTIFICATION = "notification"
        private const val KEY_WEATHER = "weather"
        private const val KEY_PRIVATE = "private"
        private const val KEY_AUTO = "pill-auto"
        private const val KEY_WIDTH = "pill-width"
        private const val KEY_HEIGHT = "pill-height"
        private const val KEY_TOP_GAP = "pill-top-gap"
        private const val KEY_X_OFFSET = "pill-x-offset"
        private const val KEY_SPEED = "motion-speed"
        private const val KEY_BOUNCE = "motion-bounce"
        private const val KEY_BANNER = "banner-seconds"
        private const val KEY_MUTED = "muted-apps"
        private const val KEY_ENABLED = "enabled"

        @Volatile
        private var instance: Prefs? = null

        fun of(context: Context): Prefs = instance ?: synchronized(this) {
            instance ?: Prefs(context).also { instance = it }
        }
    }
}
