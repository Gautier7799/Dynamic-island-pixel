package dev.gaidi.dynamicisland

import android.app.Application
import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Intent
import android.os.Build
import android.provider.Settings
import dev.gaidi.dynamicisland.service.IslandService
import dev.gaidi.dynamicisland.settings.Prefs

class IslandApp : Application() {

    override fun onCreate() {
        super.onCreate()
        Prefs.of(this)
        createChannel()
        if (Settings.canDrawOverlays(this)) startIsland()
    }

    private fun createChannel() {
        val manager = getSystemService(NotificationManager::class.java) ?: return
        val channel = NotificationChannel(
            CHANNEL_SERVICE,
            getString(R.string.channel_service),
            NotificationManager.IMPORTANCE_MIN,
        ).apply {
            description = getString(R.string.channel_service_desc)
            setShowBadge(false)
        }
        manager.createNotificationChannel(channel)
    }

    private fun startIsland() {
        val intent = Intent(this, IslandService::class.java)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) startForegroundService(intent) else startService(intent)
    }

    companion object {
        const val CHANNEL_SERVICE = "island-service"
    }
}
