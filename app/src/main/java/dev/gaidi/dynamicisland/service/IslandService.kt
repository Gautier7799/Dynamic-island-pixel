package dev.gaidi.dynamicisland.service

import android.app.Notification
import android.app.PendingIntent
import android.content.Intent
import android.content.res.Configuration
import android.graphics.PixelFormat
import android.provider.Settings
import android.view.Gravity
import android.view.WindowInsets
import android.view.WindowManager
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.unit.dp
import androidx.lifecycle.LifecycleService
import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.ViewModelStoreOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.setViewTreeLifecycleOwner
import androidx.lifecycle.setViewTreeViewModelStoreOwner
import androidx.savedstate.SavedStateRegistry
import androidx.savedstate.SavedStateRegistryController
import androidx.savedstate.SavedStateRegistryOwner
import androidx.savedstate.setViewTreeSavedStateRegistryOwner
import dev.gaidi.dynamicisland.IslandApp
import dev.gaidi.dynamicisland.R
import dev.gaidi.dynamicisland.geometry.CameraHole
import dev.gaidi.dynamicisland.model.IslandActivity
import dev.gaidi.dynamicisland.model.IslandResolver
import dev.gaidi.dynamicisland.settings.Prefs
import dev.gaidi.dynamicisland.settings.SettingsActivity
import dev.gaidi.dynamicisland.sources.activity.LiveActivityEngine
import dev.gaidi.dynamicisland.sources.call.CallSource
import dev.gaidi.dynamicisland.sources.media.MediaSource
import dev.gaidi.dynamicisland.ui.IslandAction
import dev.gaidi.dynamicisland.ui.IslandOverlay
import dev.gaidi.dynamicisland.ui.PillSpec
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch

/**
 * The window the island lives in.
 *
 * One overlay, sized by its content: the phone lays the window out again as the Compose shape
 * animates, so the island never covers more of the screen than it draws on. The shape's own size
 * comes from the display cutout, which is measured here and handed to the UI as pixels, so a turn of
 * the phone moves the pill rather than stretching it.
 */
class IslandService : LifecycleService(), SavedStateRegistryOwner, ViewModelStoreOwner {

    private lateinit var windowManager: WindowManager
    private val savedState = SavedStateRegistryController.create(this)
    private val store = ViewModelStore()

    private var window: ComposeView? = null
    private var activity by mutableStateOf<IslandActivity?>(null)
    private var expanded by mutableStateOf(false)
    private var hole by mutableStateOf<CameraHole?>(null)
    private var screenWidthPx by mutableStateOf(0f)
    private var topInsetPx by mutableStateOf(0f)

    private val prefs by lazy { Prefs.of(this) }
    private val media by lazy { MediaSource(this) }
    private val calls by lazy { CallSource(this) }

    override val savedStateRegistry: SavedStateRegistry get() = savedState.savedStateRegistry
    override val viewModelStore: ViewModelStore get() = store

    override fun onCreate() {
        super.onCreate()
        savedState.performRestore(null)
        windowManager = getSystemService(WindowManager::class.java)
        startForeground(NOTIFICATION_ID, notification())
        Control.attach(media, calls)
        media.start()
        calls.start()
        LiveActivityEngine.start(this)
        observe()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        super.onStartCommand(intent, flags, startId)
        when (intent?.action) {
            ACTION_STOP -> stopSelf()
            ACTION_REFRESH -> measure()
        }
        return START_STICKY
    }

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        // A turn of the phone moves the hole, so the pill is placed again rather than stretched.
        measure()
    }

    override fun onDestroy() {
        window?.let { runCatching { windowManager.removeView(it) } }
        window = null
        media.stop()
        calls.stop()
        Control.attach(null, null)
        super.onDestroy()
    }

    private fun observe() {
        lifecycleScope.launch {
            combine(IslandStateBus.activities, Prefs.of(this@IslandService).settings) { activities, settings ->
                IslandResolver.resolve(activities.values.toList(), settings)
            }.collect { resolved ->
                if (resolved?.id != activity?.id) expanded = false
                activity = resolved
                if (window == null) attachWindow()
            }
        }
    }

    private fun attachWindow() {
        if (!Settings.canDrawOverlays(this)) return
        val compose = ComposeView(this).apply {
            setViewTreeLifecycleOwner(this@IslandService)
            setViewTreeSavedStateRegistryOwner(this@IslandService)
            setViewTreeViewModelStoreOwner(this@IslandService)
        }
        val layout = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
            PixelFormat.TRANSLUCENT,
        ).apply {
            gravity = Gravity.TOP or Gravity.CENTER_HORIZONTAL
            layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS
        }
        if (runCatching { windowManager.addView(compose, layout) }.isFailure) return
        window = compose
        measure()
        attachContent(compose)
    }

    private fun attachContent(compose: ComposeView) {
        compose.setContent {
            val shown = activity
            // Collected, not read: dragging a slider in the settings reshapes the island at once.
            val settings by prefs.settings.collectAsStateWithLifecycle()
            val pill = PillSpec(
                auto = settings.autoSize,
                widthDp = settings.pillWidthDp.toFloat(),
                heightDp = settings.pillHeightDp.toFloat(),
                topGapDp = settings.topGapDp.toFloat(),
                xOffsetDp = settings.xOffsetDp.toFloat(),
            )
            if (shown == null) {
                // Nothing to show: a zero-sized window, so nothing on the screen can be touched.
                Spacer(Modifier.size(0.dp))
            } else {
                IslandOverlay(
                    activity = shown,
                    expanded = expanded,
                    hole = hole,
                    screenWidthPx = screenWidthPx,
                    topInsetPx = topInsetPx,
                    pill = pill,
                    onAction = ::onAction,
                )
            }
        }
    }

    /** The camera hole and the room around it, in pixels, as the phone reports them now. */
    private fun measure() {
        val metrics = windowManager.currentWindowMetrics
        screenWidthPx = metrics.bounds.width().toFloat()
        hole = metrics.windowInsets.displayCutout?.boundingRects?.firstOrNull()?.let {
            CameraHole(it.left.toFloat(), it.top.toFloat(), it.width().toFloat(), it.height().toFloat())
        }
        topInsetPx = metrics.windowInsets.getInsets(WindowInsets.Type.statusBars()).top.toFloat()
    }

    private fun onAction(action: IslandAction) {
        if (action == IslandAction.ToggleExpanded) {
            expanded = !expanded
            return
        }
        Control.perform(action, activity) { expanded = false }
    }

    private fun notification(): Notification {
        val open = PendingIntent.getActivity(
            this,
            0,
            Intent(this, SettingsActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE,
        )
        return Notification.Builder(this, IslandApp.CHANNEL_SERVICE)
            .setSmallIcon(R.drawable.ic_launcher)
            .setContentTitle(getString(R.string.app_name))
            .setContentText(getString(R.string.channel_service_desc))
            .setOngoing(true)
            .setContentIntent(open)
            .build()
    }

    companion object {
        private const val NOTIFICATION_ID = 42
        const val ACTION_STOP = "dev.gaidi.dynamicisland.STOP"
        const val ACTION_REFRESH = "dev.gaidi.dynamicisland.REFRESH"
    }
}
