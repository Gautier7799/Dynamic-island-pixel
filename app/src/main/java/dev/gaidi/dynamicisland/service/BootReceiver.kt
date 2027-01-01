package dev.gaidi.dynamicisland.service

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.provider.Settings
import dev.gaidi.dynamicisland.settings.Prefs

/** The island comes back after a restart, if the user asked for that and the overlay is still allowed. */
class BootReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != Intent.ACTION_BOOT_COMPLETED) return
        if (!Prefs.of(context).runOnBoot) return
        if (!Settings.canDrawOverlays(context)) return
        runCatching { context.startForegroundService(Intent(context, IslandService::class.java)) }
    }
}
