package dev.gaidi.dynamicisland

import dev.gaidi.dynamicisland.model.ActivityKind
import dev.gaidi.dynamicisland.model.CallActivity
import dev.gaidi.dynamicisland.model.CallState
import dev.gaidi.dynamicisland.model.CountdownActivity
import dev.gaidi.dynamicisland.model.IslandResolver
import dev.gaidi.dynamicisland.model.IslandSettings
import dev.gaidi.dynamicisland.model.MediaActivity
import dev.gaidi.dynamicisland.model.NotificationActivity
import dev.gaidi.dynamicisland.model.NotificationItem
import dev.gaidi.dynamicisland.model.WeatherActivity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class IslandResolverTest {

    private val call = CallActivity(id = "call", state = CallState.Incoming)
    private val timer = CountdownActivity(id = "t", label = "Tea", endsAtElapsedMs = 60_000, startedAtElapsedMs = 0)
    private val media = MediaActivity(
        id = "m", packageName = "p", appLabel = "Music", title = "Song", artist = "Artist", isPlaying = true,
    )
    private val notification = NotificationActivity(
        id = "n", packageName = "p", appLabel = "Chat",
        items = listOf(NotificationItem("k", "Hi", "There", 1)),
    )
    private val weather = WeatherActivity(temperatureC = 21, code = 1)
    private val on = IslandSettings()

    @Test
    fun aCallTakesTheIslandFromEverything() {
        assertEquals(call, IslandResolver.resolve(listOf(notification, media, timer, call), on))
    }

    @Test
    fun aTimerBeatsMusicAndANotification() {
        assertEquals(timer, IslandResolver.resolve(listOf(notification, media, timer), on))
    }

    @Test
    fun musicBeatsANotification() {
        assertEquals(media, IslandResolver.resolve(listOf(notification, media), on))
    }

    @Test
    fun aLoneNotificationIsShown() {
        assertEquals(notification, IslandResolver.resolve(listOf(notification), on))
    }

    @Test
    fun nothingAtAllWhenNothingIsHappening() {
        assertNull(IslandResolver.resolve(emptyList(), on))
    }

    @Test
    fun aKindTheUserTurnedOffIsNeverShown() {
        val onlyCalls = IslandSettings(call = true, timer = false, media = false, notification = false)
        assertNull(IslandResolver.resolve(listOf(notification, media, timer), onlyCalls))
        assertEquals(call, IslandResolver.resolve(listOf(notification, call), onlyCalls))
    }

    @Test
    fun thePriorityOrderItself() {
        assertEquals(
            listOf(
                ActivityKind.Call,
                ActivityKind.Timer,
                ActivityKind.Media,
                ActivityKind.Notification,
                ActivityKind.Charging,
                ActivityKind.Weather,
            ),
            ActivityKind.entries,
        )
    }

    @Test
    fun musicWithoutATitleIsNotWorthTheIsland() {
        val silent = media.copy(title = "  ")
        assertEquals(notification, IslandResolver.resolve(listOf(notification, silent), on))
    }

    @Test
    fun anEmptyNotificationGroupIsSkipped() {
        val empty = notification.copy(items = emptyList())
        assertEquals(media, IslandResolver.resolve(listOf(empty, media), on))
    }

    @Test
    fun aPausedCountdownLeavesTheIslandToMusic() {
        val paused = timer.copy(paused = true)
        assertEquals(media, IslandResolver.resolve(listOf(paused, media), on))
    }

    @Test
    fun aPausedCountdownAloneStaysToBeResumed() {
        val paused = timer.copy(paused = true)
        assertEquals(paused, IslandResolver.resolve(listOf(paused), on))
    }

    @Test
    fun theWeatherIsTheLastThingToTakeTheIsland() {
        val shown = on.copy(weather = true)
        val everything = listOf(weather, notification, media, timer, call)
        assertEquals(ActivityKind.Call, IslandResolver.resolve(everything, shown)?.kind)
        assertEquals(ActivityKind.Weather, IslandResolver.resolve(listOf(weather), shown)?.kind)
        val withoutCall = listOf(weather, notification, media, timer)
        assertEquals(ActivityKind.Timer, IslandResolver.resolve(withoutCall, shown)?.kind)
        val quiet = listOf(weather, notification)
        assertEquals(ActivityKind.Notification, IslandResolver.resolve(quiet, shown)?.kind)
    }

    @Test
    fun theWeatherIsOffUnlessTheUserAsksForIt() {
        val shown = on.copy(weather = true)
        assertEquals(ActivityKind.Weather, IslandResolver.resolve(listOf(weather), shown)?.kind)
        assertNull(IslandResolver.resolve(listOf(weather), on.copy(weather = false)))
    }

    @Test
    fun theWeatherGlyphFollowsTheWeatherCode() {
        assertEquals("☀", weather.copy(code = 0).glyph)
        assertEquals("☂", weather.copy(code = 63).glyph)
        assertEquals("❄", weather.copy(code = 75).glyph)
        assertEquals("⚡", weather.copy(code = 96).glyph)
        assertEquals("Partly cloudy", weather.label)
    }
}
