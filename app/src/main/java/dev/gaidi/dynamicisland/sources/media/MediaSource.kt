package dev.gaidi.dynamicisland.sources.media

import android.content.ComponentName
import android.content.Context
import android.graphics.Bitmap
import android.media.MediaMetadata
import android.media.session.MediaController
import android.media.session.MediaSessionManager
import android.media.session.PlaybackState
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.util.Log
import dev.gaidi.dynamicisland.model.MediaActivity
import dev.gaidi.dynamicisland.service.IslandStateBus
import dev.gaidi.dynamicisland.sources.notify.IslandNotificationListener

/**
 * Music from every app, read through the sessions Android already runs.
 *
 * A session is read through MediaController, which is also how the island's buttons work: the app
 * never talks to a music app directly and needs no permission of its own beyond the listener the
 * user grants. The session that is playing wins; with nothing playing, the last one that played
 * still shows, so a pause does not make the island vanish mid-song.
 */
class MediaSource(private val context: Context) {

    private val handler = Handler(Looper.getMainLooper())
    private var controller: MediaController? = null
    private var lastSession: MediaController? = null
    private var sessionListener: MediaSessionManager.OnActiveSessionsChangedListener? = null
    private val callback = object : MediaController.Callback() {
        override fun onMetadataChanged(metadata: MediaMetadata?) = publish()
        override fun onPlaybackStateChanged(state: PlaybackState?) = publish()
        override fun onSessionDestroyed() {
            controller = null
            publish()
        }
    }

    private val tick = object : Runnable {
        override fun run() {
            publish()
            handler.postDelayed(this, TICK_MS)
        }
    }

    fun start() {
        val manager = context.getSystemService(MediaSessionManager::class.java) ?: return
        val listener = ComponentName(context, IslandNotificationListener::class.java)
        val changed = MediaSessionManager.OnActiveSessionsChangedListener { sessions ->
            bind(manager, sessions)
        }
        sessionListener = changed
        val registered = runCatching {
            manager.addOnActiveSessionsChangedListener(changed, listener, handler)
            bind(manager, manager.getActiveSessions(listener))
        }
        if (registered.isFailure) {
            Log.i(TAG, "no media sessions yet: the notification access is not granted")
        }
        handler.postDelayed(tick, TICK_MS)
    }

    fun stop() {
        handler.removeCallbacksAndMessages(null)
        controller?.unregisterCallback(callback)
        controller = null
        sessionListener?.let {
            runCatching { context.getSystemService(MediaSessionManager::class.java)?.removeOnActiveSessionsChangedListener(it) }
        }
        sessionListener = null
    }

    private fun bind(manager: MediaSessionManager, sessions: List<MediaController>?) {
        val playing = sessions?.firstOrNull { it.playbackState?.state == PlaybackState.STATE_PLAYING }
        val pick = playing ?: sessions?.firstOrNull() ?: lastSession
        if (pick?.sessionToken != controller?.sessionToken) {
            controller?.unregisterCallback(callback)
            controller = pick
            controller?.registerCallback(callback, handler)
        }
        publish()
    }

    private fun publish() {
        val c = controller
        if (c == null) {
            lastSession?.let { if (it.playbackState?.state != PlaybackState.STATE_PLAYING) IslandStateBus.withdraw(ID) }
            return
        }
        val state = c.playbackState
        val metadata = c.metadata ?: run {
            IslandStateBus.withdraw(ID)
            return
        }
        val title = metadata.getString(MediaMetadata.METADATA_KEY_TITLE).orEmpty()
        if (title.isBlank()) {
            IslandStateBus.withdraw(ID)
            return
        }
        val playing = state?.state == PlaybackState.STATE_PLAYING
        if (playing) lastSession = c
        IslandStateBus.publish(
            MediaActivity(
                id = ID,
                packageName = c.packageName,
                appLabel = labelOf(c.packageName),
                title = title,
                artist = metadata.getString(MediaMetadata.METADATA_KEY_ARTIST)
                    ?: metadata.getString(MediaMetadata.METADATA_KEY_ALBUM_ARTIST).orEmpty(),
                album = metadata.getString(MediaMetadata.METADATA_KEY_ALBUM),
                artwork = pickArtwork(metadata),
                isPlaying = playing,
                positionMs = state?.position ?: 0L,
                durationMs = metadata.getLong(MediaMetadata.METADATA_KEY_DURATION),
                speed = state?.playbackSpeed?.takeIf { it > 0f } ?: 1f,
                positionAtElapsedMs = SystemClock.elapsedRealtime(),
            ),
        )
    }

    private fun pickArtwork(metadata: MediaMetadata): Bitmap? =
        metadata.getBitmap(MediaMetadata.METADATA_KEY_ALBUM_ART)
            ?: metadata.getBitmap(MediaMetadata.METADATA_KEY_ART)
            ?: metadata.getBitmap(MediaMetadata.METADATA_KEY_DISPLAY_ICON)

    private fun labelOf(packageName: String): String = runCatching {
        val info = context.packageManager.getApplicationInfo(packageName, 0)
        context.packageManager.getApplicationLabel(info).toString()
    }.getOrDefault(packageName)

    fun playPause() {
        val state = controller?.playbackState?.state
        if (state == PlaybackState.STATE_PLAYING) controller?.transportControls?.pause()
        else controller?.transportControls?.play()
    }

    fun next() {
        controller?.transportControls?.skipToNext()
    }

    fun previous() {
        controller?.transportControls?.skipToPrevious()
    }

    companion object {
        const val ID = "media"
        private const val TAG = "IslandMedia"
        private const val TICK_MS = 1000L
    }
}
