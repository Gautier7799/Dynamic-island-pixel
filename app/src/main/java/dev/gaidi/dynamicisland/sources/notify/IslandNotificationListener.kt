package dev.gaidi.dynamicisland.sources.notify

import android.app.Notification
import android.graphics.Bitmap
import androidx.core.graphics.drawable.toBitmap
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import dev.gaidi.dynamicisland.model.NotificationActivity
import dev.gaidi.dynamicisland.model.NotificationItem
import dev.gaidi.dynamicisland.service.IslandStateBus
import dev.gaidi.dynamicisland.settings.Prefs

/**
 * The phone's notifications, as the island shows them.
 *
 * Only what the user chose to see: an app's own grouping summaries are skipped (the island shows one
 * card per app, with a count), ongoing and silent foreground noise is skipped, and text is redacted
 * when the user asked for that or when the phone marks the notification private.
 */
class IslandNotificationListener : NotificationListenerService() {

    private val groups = LinkedHashMap<String, MutableList<NotificationItem>>()

    override fun onListenerConnected() {
        activeNotifications.orEmpty().forEach { record(it) }
        publish()
    }

    override fun onNotificationPosted(sbn: StatusBarNotification) {
        record(sbn)
        publish()
    }

    override fun onNotificationRemoved(sbn: StatusBarNotification) {
        val item = groups[sbn.packageName] ?: return
        item.removeAll { it.key == sbn.key }
        if (item.isEmpty()) groups.remove(sbn.packageName)
        publish()
    }

    override fun onListenerDisconnected() {
        groups.clear()
        IslandStateBus.withdraw(prefix(DEFAULT))
    }

    private fun record(sbn: StatusBarNotification) {
        val notification = sbn.notification ?: return
        if (Privacy.ignored(sbn.packageName)) return
        if (sbn.isOngoing) return
        if (notification.flags and Notification.FLAG_GROUP_SUMMARY != 0) return
        if (notification.priority <= Notification.PRIORITY_LOW && !sbn.isClearable) return
        val extras = notification.extras
        val hide = Prefs.of(this).read().hideNotificationContent
        val secret = notification.visibility == Notification.VISIBILITY_SECRET
        val shown = Privacy.shown(
            extras.getCharSequence(Notification.EXTRA_TITLE)
                ?: extras.getCharSequence(Notification.EXTRA_TITLE_BIG),
            extras.getCharSequence(Notification.EXTRA_TEXT)
                ?: extras.getCharSequence(Notification.EXTRA_BIG_TEXT),
            appLabel(sbn.packageName),
            hide,
            secret,
        )
        val list = groups.getOrPut(sbn.packageName) { mutableListOf() }
        list.removeAll { it.key == sbn.key }
        list.add(0, NotificationItem(sbn.key, shown.title, shown.text, sbn.postTime))
        while (list.size > MAX_PER_APP) list.removeAt(list.size - 1)
    }

    private fun publish() {
        val hide = Prefs.of(this).read().hideNotificationContent
        if (groups.isEmpty()) {
            IslandStateBus.withdraw(prefix(DEFAULT))
            return
        }
        // The newest notification, from whichever app spoke last, is the one the island shows.
        val newest = groups.entries
            .filter { it.value.isNotEmpty() }
            .maxByOrNull { it.value.first().whenMs } ?: return
        IslandStateBus.withdraw(prefix(DEFAULT))
        IslandStateBus.publish(
            NotificationActivity(
                id = prefix(newest.key),
                packageName = newest.key,
                appLabel = if (hide) newest.key else appLabel(newest.key),
                items = newest.value.toList(),
                artwork = appIcon(newest.key),
                index = 0,
            ),
        )
    }

    private fun appLabel(packageName: String): String = runCatching {
        val info = packageManager.getApplicationInfo(packageName, 0)
        packageManager.getApplicationLabel(info).toString()
    }.getOrDefault(packageName)

    /** The app's own icon, so the island's compact pill shows a picture rather than a bare dot. */
    private fun appIcon(packageName: String): Bitmap? = runCatching {
        packageManager.getApplicationIcon(packageName).toBitmap(ICON_PX, ICON_PX)
    }.getOrNull()

    fun cancelCurrent(packageName: String) {
        val items = groups[packageName].orEmpty()
        val key = items.firstOrNull()?.key ?: return
        runCatching { cancelNotification(key) }
    }

    private fun prefix(packageName: String) = "notify:$packageName"

    companion object {
        const val DEFAULT = "default"
        private const val MAX_PER_APP = 8
        private const val ICON_PX = 96
    }
}
