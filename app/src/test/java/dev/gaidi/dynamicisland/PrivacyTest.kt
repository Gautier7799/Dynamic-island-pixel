package dev.gaidi.dynamicisland

import dev.gaidi.dynamicisland.sources.notify.Privacy
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PrivacyTest {

    @Test
    fun theNormalCaseShowsWhatTheAppWrote() {
        val shown = Privacy.shown("Ahmed", "See you at 8", "Chats", hideContent = false, secret = false)
        assertEquals("Ahmed", shown.title)
        assertEquals("See you at 8", shown.text)
    }

    @Test
    fun hidingContentLeavesOnlyTheAppName() {
        val shown = Privacy.shown("Ahmed", "See you at 8", "Chats", hideContent = true, secret = false)
        assertEquals("Chats", shown.title)
        assertEquals("Notification", shown.text)
    }

    @Test
    fun aPrivateNotificationIsRedactedWhateverTheSetting() {
        val shown = Privacy.shown("Bank", "Balance 1200", "Bank", hideContent = false, secret = true)
        assertEquals("Bank", shown.title)
        assertEquals("Notification", shown.text)
    }

    @Test
    fun anEmptyTitleFallsBackToTheAppName() {
        val shown = Privacy.shown("", "Something happened", "Mail", hideContent = false, secret = false)
        assertEquals("Mail", shown.title)
        assertEquals("Something happened", shown.text)
    }

    @Test
    fun thePhoneItsOwnNoiseIsIgnored() {
        assertTrue(Privacy.ignored("android"))
        assertTrue(Privacy.ignored("com.android.systemui"))
        assertFalse(Privacy.ignored("com.whatsapp"))
    }
}
