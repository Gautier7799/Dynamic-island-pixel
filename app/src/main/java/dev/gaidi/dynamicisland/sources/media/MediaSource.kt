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
    private val callback = object : MediaController.Callback() {
        override fun onMetadataChanged(metadata: MediaMetadata?) = publish()
        override fun onPlaybackStateChanged(state: PlaybackState?) = publish()
        override fun onSessionDestroyed() {
            controller = null
            publish()
        }
    }

    private var pausedSince = 0L

    private val tick = object : Runnable {
        override fun run() {
            refresh()
            handler.postDelayed(this, TICK_MS)
        }
    }

    fun start() {
        pausedSince = 0L
        handler.post(tick)
    }

    fun stop() {
        handler.removeCallbacksAndMessages(null)
        controller?.unregisterCallback(callback)
        controller = null
        IslandStateBus.withdraw(ID)
    }

    /** Asked every tick, so access granted later and a switch between players are both picked up. */
    private fun refresh() {
        val manager = context.getSystemService(MediaSessionManager::class.java) ?: return
        val listener = ComponentName(context, IslandNotificationListener::class.java)
        val sessions = runCatching { manager.getActiveSessions(listener) }.getOrDefault(emptyList())
        val pick = sessions.firstOrNull { it.playbackState?.state == PlaybackState.STATE_PLAYING }
            ?: sessions.firstOrNull { it.sessionToken == controller?.sessionToken }
            ?: sessions.firstOrNull()
        if (pick?.sessionToken != controller?.sessionToken) {
            controller?.unregisterCallback(callback)
            controller = pick
            controller?.registerCallback(callback, handler)
            pausedSince = 0L
        }
        publish()
    }

    private fun publish() {
        val c = controller
        if (c == null) {
            IslandStateBus.withdraw(ID)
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
        val now = SystemClock.elapsedRealtime()
        if (playing) pausedSince = 0L else if (pausedSince == 0L) pausedSince = now
        if (!playing && now - pausedSince > PAUSE_LIMIT_MS) {
            IslandStateBus.withdraw(ID)
            return
        }
        val artwork = pickArtwork(metadata)
        IslandStateBus.publish(
            MediaActivity(
                id = ID,
                packageName = c.packageName,
                appLabel = labelOf(c.packageName),
                title = title,
                artist = metadata.getString(MediaMetadata.METADATA_KEY_ARTIST)
                    ?: metadata.getString(MediaMetadata.METADATA_KEY_ALBUM_ARTIST).orEmpty(),
                album = metadata.getString(MediaMetadata.METADATA_KEY_ALBUM),
                artwork = artwork,
                accent = accentOf(artwork),
                isPlaying = playing,
                positionMs = state?.position ?: 0L,
                durationMs = metadata.getLong(MediaMetadata.METADATA_KEY_DURATION),
                speed = state?.playbackSpeed?.takeIf { it > 0f } ?: 1f,
                positionAtElapsedMs = SystemClock.elapsedRealtime(),
            ),
        )
    }

    /**
     * The artwork's dominant colour, lifted so it reads on black. Sampled coarsely and filtered to the
     * pixels that carry hue, which is what makes a cover look like it belongs to the song.
     */
    private fun accentOf(bitmap: Bitmap?): Int {
        if (bitmap == null || bitmap.width < 2 || bitmap.height < 2) return MediaActivity.NONE
        val step = maxOf(1, minOf(bitmap.width, bitmap.height) / 16)
        var red = 0L
        var green = 0L
        var blue = 0L
        var count = 0
        var y = 0
        while (y < bitmap.height) {
            var x = 0
            while (x < bitmap.width) {
                val pixel = bitmap.getPixel(x, y)
                val r = (pixel shr 16) and 0xFF
                val g = (pixel shr 8) and 0xFF
                val b = pixel and 0xFF
                if (maxOf(r, g, b) - minOf(r, g, b) > 24 && maxOf(r, g, b) > 40) {
                    red += r
                    green += g
                    blue += b
                    count++
                }
                x += step
            }
            y += step
        }
        if (count == 0) return MediaActivity.NONE
        val hsv = FloatArray(3)
        android.graphics.Color.colorToHSV(
            android.graphics.Color.rgb((red / count).toInt(), (green / count).toInt(), (blue / count).toInt()),
            hsv,
        )
        hsv[1] = (hsv[1] * 1.15f).coerceAtMost(1f)
        hsv[2] = hsv[2].coerceAtLeast(0.85f)
        return android.graphics.Color.HSVToColor(hsv)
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
        private const val TICK_MS = 1000L
        private const val PAUSE_LIMIT_MS = 60_000L
    }
}
