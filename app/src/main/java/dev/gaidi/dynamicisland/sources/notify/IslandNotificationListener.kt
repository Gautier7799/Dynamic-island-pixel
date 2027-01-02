package dev.gaidi.dynamicisland.sources.notify

import android.app.Notification
import android.app.NotificationManager
import android.app.PendingIntent
import android.graphics.Bitmap
import androidx.core.graphics.drawable.toBitmap
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import dev.gaidi.dynamicisland.model.NotificationActivity
import dev.gaidi.dynamicisland.model.NotificationItem
import dev.gaidi.dynamicisland.service.IslandStateBus
import dev.gaidi.dynamicisland.settings.Prefs
import dev.gaidi.dynamicisland.util.Accent

/**
 * The phone's notifications, as the island shows them.
 *
 * Only what the user chose to see: an app's own grouping summaries are skipped (the island shows one
 * card per app, with a count), ongoing and silent foreground noise is skipped, and text is redacted
 * when the user asked for that or when the phone marks the notification private.
 */
class IslandNotificationListener : NotificationListenerService() {

    private val seen = HashMap<String, Int>()

    override fun onNotificationPosted(sbn: StatusBarNotification) {
        val notification = sbn.notification ?: return
        if (Privacy.ignored(sbn.packageName) || sbn.packageName == packageName) return
        // Call notifications are ongoing, so their buttons are read before ongoing ones are skipped.
        if (notification.category == Notification.CATEGORY_CALL) {
            callKey = sbn.key
            callActions.clear()
            rememberCallActions(notification.actions)
        }
        if (sbn.isOngoing) return
        if (notification.flags and Notification.FLAG_GROUP_SUMMARY != 0) return
        val extras = notification.extras
        // Music has its own live activity; its notification is not news.
        if (extras.containsKey(Notification.EXTRA_MEDIA_SESSION)) return
        // Silent channels stay silent here too.
        val ranking = Ranking()
        if (currentRanking.getRanking(sbn.key, ranking) && ranking.importance < NotificationManager.IMPORTANCE_DEFAULT) return

        val title = extras.getCharSequence(Notification.EXTRA_TITLE)
        val text = extras.getCharSequence(Notification.EXTRA_TEXT) ?: extras.getCharSequence(Notification.EXTRA_BIG_TEXT)
        // An update that says nothing new does not drop the banner again.
        val stamp = "$title|$text".hashCode()
        if (seen.put(sbn.key, stamp) == stamp) return

        val label = appLabel(sbn.packageName)
        val icon = appIcon(sbn.packageName)
        val shown = Privacy.shown(
            title, text, label,
            Prefs.of(this).read().hideNotificationContent,
            notification.visibility == Notification.VISIBILITY_SECRET,
        )
        notification.contentIntent?.let { intents[sbn.key] = it }
        IslandStateBus.withdrawKind(PREFIX)
        IslandStateBus.publish(
            NotificationActivity(
                id = PREFIX + sbn.key,
                packageName = sbn.packageName,
                appLabel = label,
                items = listOf(NotificationItem(sbn.key, shown.title, shown.text, sbn.postTime)),
                artwork = icon,
                accent = Accent.of(icon),
            ),
        )
    }

    override fun onNotificationRemoved(sbn: StatusBarNotification) {
        seen.remove(sbn.key)
        if (sbn.key == callKey) {
            callKey = null
            callActions.clear()
        }
        intents.remove(sbn.key)
        IslandStateBus.withdraw(PREFIX + sbn.key)
    }

    override fun onListenerDisconnected() {
        seen.clear()
        intents.clear()
        callActions.clear()
        callKey = null
        IslandStateBus.withdrawKind(PREFIX)
    }

    /**
     * A call notification carries the phone app's own Answer and Decline buttons. Forwarding those
     * intents is the only supported way for a non-dialer to answer: TelecomManager's own answer call
     * is reserved for the default dialer, and asking it anyway is what dropped calls.
     */
    private fun rememberCallActions(actions: Array<Notification.Action>?) {
        actions ?: return
        for (action in actions) {
            val label = action.title?.toString()?.lowercase().orEmpty()
            val intent = action.actionIntent ?: continue
            when {
                label.contains("answer") || label.contains("accept") || label.contains("répond") ||
                    label.contains("accepte") || label.contains("رد") || label.contains("قبول") ->
                    callActions[ANSWER] = intent
                label.contains("decline") || label.contains("reject") || label.contains("hang") ||
                    label.contains("refus") || label.contains("رفض") || label.contains("إنهاء") ->
                    callActions[DECLINE] = intent
            }
        }
    }

    private fun appLabel(packageName: String): String = runCatching {
        val info = packageManager.getApplicationInfo(packageName, 0)
        packageManager.getApplicationLabel(info).toString()
    }.getOrDefault(packageName)

    /** The app's own icon, so the island's compact pill shows a picture rather than a bare dot. */
    private fun appIcon(packageName: String): Bitmap? = runCatching {
        packageManager.getApplicationIcon(packageName).toBitmap(ICON_PX, ICON_PX)
    }.getOrNull()

    companion object {
        /** Where a tap on a banner goes, by notification key. */
        val intents = HashMap<String, PendingIntent>()

        /** The phone app's Answer and Decline buttons, as last seen on a ringing call. */
        val callActions = HashMap<String, PendingIntent>()
        private var callKey: String? = null
        const val ANSWER = "answer"
        const val DECLINE = "decline"
        private const val PREFIX = "notify:"
        private const val ICON_PX = 96
    }
}
