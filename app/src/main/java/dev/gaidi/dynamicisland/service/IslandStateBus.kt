package dev.gaidi.dynamicisland.service

import dev.gaidi.dynamicisland.model.IslandActivity
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

/**
 * The one place the sources put what they see and the overlay reads it.
 *
 * A single process, so the media, call, notification and timer sources need no binding to the
 * service: they publish here and go back to sleep, which keeps the battery cost to the listeners
 * Android already runs.
 */
object IslandStateBus {

    private val _activities = MutableStateFlow<Map<String, IslandActivity>>(emptyMap())
    val activities: StateFlow<Map<String, IslandActivity>> = _activities.asStateFlow()

    fun publish(activity: IslandActivity) {
        _activities.update { it + (activity.id to activity) }
    }

    fun withdraw(id: String) {
        _activities.update { it - id }
    }

    fun withdrawKind(prefix: String) {
        _activities.update { map -> map.filterKeys { !it.startsWith(prefix) } }
    }

    fun clear() {
        _activities.value = emptyMap()
    }
}
