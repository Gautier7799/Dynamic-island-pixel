package dev.gaidi.dynamicisland

import dev.gaidi.dynamicisland.model.CallActivity
import dev.gaidi.dynamicisland.model.MediaActivity
import dev.gaidi.dynamicisland.model.NotificationActivity
import dev.gaidi.dynamicisland.model.NotificationItem
import dev.gaidi.dynamicisland.ui.initials
import org.junit.Assert.assertEquals
import org.junit.Test

class ActivityModelTest {

    private val playing = MediaActivity(
        id = "m", packageName = "p", appLabel = "Music", title = "Song", artist = "Artist",
        isPlaying = true, positionMs = 10_000, durationMs = 100_000, speed = 1f, positionAtElapsedMs = 5_000,
    )

    @Test
    fun aPlayingTrackMovesOnWithoutANewReport() {
        assertEquals(20_000, playing.positionAt(15_000))
        assertEquals(0.2f, playing.progressAt(15_000), 0.001f)
    }

    @Test
    fun aPausedTrackStaysWhereItWas() {
        val paused = playing.copy(isPlaying = false)
        assertEquals(10_000, paused.positionAt(99_000))
    }

    @Test
    fun aTrackNeverRunsPastItsEnd() {
        assertEquals(100_000, playing.positionAt(500_000))
        assertEquals(1f, playing.progressAt(500_000), 0.001f)
    }

    @Test
    fun aCallWithoutANameFallsBackToItsNumberThenToUnknown() {
        assertEquals("+49 171 000001", CallActivity(id = "c", number = "+49 171 000001").label)
        assertEquals("Ahmed", CallActivity(id = "c", name = "Ahmed", number = "+49 171").label)
        assertEquals("Unknown caller", CallActivity(id = "c").label)
    }

    @Test
    fun aNotificationGroupCountsWhatIsBehindIt() {
        val group = NotificationActivity(
            id = "n", packageName = "p", appLabel = "Chats",
            items = listOf(NotificationItem("a", "One", "", 3), NotificationItem("b", "Two", "", 2)),
        )
        assertEquals("One", group.current?.title)
        assertEquals(1, group.more)
    }

    @Test
    fun anEmptyNotificationGroupHasNoCurrentItem() {
        val empty = NotificationActivity(id = "n", packageName = "p", appLabel = "Chats", items = emptyList())
        assertEquals(null, empty.current)
        assertEquals(0, empty.more)
    }

    @Test
    fun aCallersCircleShowsTheirInitials() {
        assertEquals("A", initials("Ahmed"))
        assertEquals("AH", initials("Ahmed Hassan"))
        assertEquals("?", initials("   "))
    }
}
