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
        hideNotificationContent = prefs.getBoolean(KEY_PRIVATE, false),
        sizePercent = prefs.getInt(KEY_SIZE, 100).coerceIn(70, 120),
    )

    fun update(change: (IslandSettings) -> IslandSettings) {
        val next = change(_settings.value)
        prefs.edit()
            .putBoolean(KEY_CALL, next.call)
            .putBoolean(KEY_TIMER, next.timer)
            .putBoolean(KEY_MEDIA, next.media)
            .putBoolean(KEY_NOTIFICATION, next.notification)
            .putBoolean(KEY_PRIVATE, next.hideNotificationContent)
            .putInt(KEY_SIZE, next.sizePercent)
            .apply()
        _settings.value = next
    }

    var runOnBoot: Boolean
        get() = prefs.getBoolean(KEY_BOOT, true)
        set(value) = prefs.edit().putBoolean(KEY_BOOT, value).apply()

    companion object {
        private const val NAME = "island"
        private const val KEY_CALL = "call"
        private const val KEY_TIMER = "timer"
        private const val KEY_MEDIA = "media"
        private const val KEY_NOTIFICATION = "notification"
        private const val KEY_PRIVATE = "private"
        private const val KEY_SIZE = "size"
        private const val KEY_BOOT = "boot"

        @Volatile
        private var instance: Prefs? = null

        fun of(context: Context): Prefs = instance ?: synchronized(this) {
            instance ?: Prefs(context).also { instance = it }
        }
    }
}
