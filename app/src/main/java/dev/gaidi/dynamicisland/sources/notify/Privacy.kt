package dev.gaidi.dynamicisland.sources.notify

/**
 * What the island is allowed to put on the screen for a notification.
 *
 * Two rules, both the user's: with "hide content" on, only the app's name shows; a notification the
 * phone itself marks secret (lock-screen private) never shows its text, whatever the setting says.
 */
object Privacy {

    data class Shown(val title: String, val text: String)

    fun shown(
        title: CharSequence?,
        text: CharSequence?,
        appLabel: String,
        hideContent: Boolean,
        secret: Boolean,
    ): Shown {
        if (hideContent || secret) return Shown(appLabel, "Notification")
        val cleanTitle = title?.toString()?.trim().orEmpty()
        val cleanText = text?.toString()?.trim().orEmpty()
        return Shown(cleanTitle.ifEmpty { appLabel }, cleanText)
    }

    /** Apps whose notifications are the phone's own noise rather than something to show. */
    fun ignored(packageName: String): Boolean = packageName == "android" ||
        packageName == "com.android.systemui"
}
