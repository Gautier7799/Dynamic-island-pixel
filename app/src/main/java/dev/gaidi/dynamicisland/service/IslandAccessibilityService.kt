package dev.gaidi.dynamicisland.service

import android.util.Log
import android.accessibilityservice.AccessibilityService
import android.annotation.SuppressLint
import android.app.ActivityOptions
import android.app.KeyguardManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.res.Configuration
import android.graphics.PixelFormat
import android.os.BatteryManager
import android.os.Build
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.view.accessibility.AccessibilityEvent
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.ComposeView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.LifecycleRegistry
import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.ViewModelStoreOwner
import androidx.lifecycle.setViewTreeLifecycleOwner
import androidx.lifecycle.setViewTreeViewModelStoreOwner
import androidx.savedstate.SavedStateRegistry
import androidx.savedstate.SavedStateRegistryController
import androidx.savedstate.SavedStateRegistryOwner
import androidx.savedstate.setViewTreeSavedStateRegistryOwner
import dev.gaidi.dynamicisland.geometry.CameraHole
import dev.gaidi.dynamicisland.geometry.IslandGeometry
import dev.gaidi.dynamicisland.model.ActivityKind
import dev.gaidi.dynamicisland.model.CallActivity
import dev.gaidi.dynamicisland.model.ChargingActivity
import dev.gaidi.dynamicisland.model.CallState
import dev.gaidi.dynamicisland.model.IslandActivity
import dev.gaidi.dynamicisland.model.IslandResolver
import dev.gaidi.dynamicisland.model.IslandSettings
import dev.gaidi.dynamicisland.model.MediaActivity
import dev.gaidi.dynamicisland.model.NotificationActivity
import dev.gaidi.dynamicisland.model.NotificationItem
import dev.gaidi.dynamicisland.settings.Prefs
import dev.gaidi.dynamicisland.sources.activity.LiveActivityEngine
import dev.gaidi.dynamicisland.sources.call.CallSource
import dev.gaidi.dynamicisland.sources.media.MediaSource
import dev.gaidi.dynamicisland.sources.notify.IslandNotificationListener
import dev.gaidi.dynamicisland.sources.weather.WeatherSource
import dev.gaidi.dynamicisland.ui.IslandAction
import dev.gaidi.dynamicisland.ui.IslandOverlay
import dev.gaidi.dynamicisland.ui.PillSpec
import kotlinx.coroutines.Job
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch

/**
 * Hosts the island. An accessibility overlay is the only window an app can put above the status bar
 * and still receive touches; an ordinary app overlay sits under it. No screen content is read.
 */
class IslandAccessibilityService :
    AccessibilityService(), LifecycleOwner, SavedStateRegistryOwner, ViewModelStoreOwner {

    private val registry = LifecycleRegistry(this)
    private val savedState = SavedStateRegistryController.create(this)
    override val lifecycle: Lifecycle get() = registry
    override val savedStateRegistry: SavedStateRegistry get() = savedState.savedStateRegistry
    override val viewModelStore = ViewModelStore()

    private var scope = MainScope()
    private var sizeJob: Job? = null
    private var window: ComposeView? = null
    private lateinit var params: WindowManager.LayoutParams
    private lateinit var wm: WindowManager
    private val media by lazy { MediaSource(this) }
    private val calls by lazy { CallSource(this) }
    private val weather by lazy { WeatherSource(this) }

    private var running by mutableStateOf<List<IslandActivity>>(emptyList())
    private var banner by mutableStateOf<NotificationActivity?>(null)
    private var userExpanded by mutableStateOf(false)
    private var settings by mutableStateOf(IslandSettings())
    private var hole by mutableStateOf<CameraHole?>(null)
    private var screenWidthPx by mutableStateOf(0f)
    private var bannerJob: Job? = null
    private var chargingJob: Job? = null
    private var placing = false
    private var lastBanner: Any? = null

    private val main: IslandActivity?
        get() {
            val first = running.firstOrNull()
            val ringing = first is CallActivity && first.state == CallState.Incoming
            return if (ringing) first else banner ?: first
        }

    private val expanded: Boolean
        get() {
            val shown = main ?: return false
            // The charger is a capsule state, not a panel: iOS never opens the island for it.
            if (shown is ChargingActivity) return false
            return userExpanded || shown is NotificationActivity ||
                (shown is CallActivity && shown.state == CallState.Incoming)
        }

    private val receiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            when (intent.action) {
                Intent.ACTION_POWER_CONNECTED -> showCharging()
                // Unplugging takes the notice with it: a charging island on a phone that is not on a
                // charger would be a lie.
                Intent.ACTION_POWER_DISCONNECTED -> IslandStateBus.withdraw(ChargingActivity.ID)
            }
            place()
        }
    }

    override fun onCreate() {
        super.onCreate()
        savedState.performRestore(null)
        registry.currentState = Lifecycle.State.CREATED
    }

    override fun onServiceConnected() {
        super.onServiceConnected()
        instance = this
        wm = getSystemService(WindowManager::class.java)
        registry.currentState = Lifecycle.State.RESUMED
        registerReceiver(
            receiver,
            IntentFilter().apply {
                addAction(Intent.ACTION_SCREEN_OFF)
                addAction(Intent.ACTION_SCREEN_ON)
                addAction(Intent.ACTION_USER_PRESENT)
                addAction(Intent.ACTION_POWER_CONNECTED)
                addAction(Intent.ACTION_POWER_DISCONNECTED)
            },
        )
        Control.attach(media, calls)
        media.start()
        calls.start()
        LiveActivityEngine.start()
        attachWindow()
        scope.launch {
            combine(IslandStateBus.activities, Prefs.of(this@IslandAccessibilityService).settings) { a, s -> a to s }
                .collect { (activities, next) ->
                    settings = next
                    if (next.weather) weather.start() else weather.stop()
                    val visible = activities.values
                        .filter { next.enabled(it.kind) && IslandResolver.worthShowing(it) }
                        .sortedBy { it.kind.ordinal }
                    if (visible.firstOrNull { it !is NotificationActivity }?.id != running.firstOrNull()?.id) {
                        userExpanded = false
                    }
                    running = visible.filter { it !is NotificationActivity }
                    onBanner(visible.filterIsInstance<NotificationActivity>().firstOrNull())
                    place()
                }
        }
    }

    /** A notification drops down for a few seconds and leaves, as a banner does on iOS. */
    private fun onBanner(next: NotificationActivity?) {
        if (next == null) {
            banner = null
            lastBanner = null
            bannerJob?.cancel()
            return
        }
        val stamp = next.id to next.current
        if (stamp == lastBanner) return
        lastBanner = stamp
        banner = next
        bannerJob?.cancel()
        bannerJob = scope.launch {
            delay(BANNER_MS)
            IslandStateBus.withdraw(next.id)
        }
    }

    /** Plugged in, not "charging": a full or charge-limited battery still has its cable. */
    private fun chargingNow(): Boolean =
        (registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
            ?.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0) ?: 0) != 0

    private fun showCharging() {
        val level = getSystemService(BatteryManager::class.java)
            .getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY)
        IslandStateBus.publish(ChargingActivity(level = level))
        // The bolt follows the cable itself, a few times a minute, instead of trusting one broadcast:
        // a shared banner timer used to be cancelled by the next notification and left the bolt up.
        chargingJob?.cancel()
        chargingJob = scope.launch {
            val deadline = System.currentTimeMillis() + CHARGE_LIMIT_MS
            while (System.currentTimeMillis() < deadline) {
                delay(CHARGE_POLL_MS)
                if (!chargingNow()) {
                    IslandStateBus.withdraw(ChargingActivity.ID)
                    return@launch
                }
            }
            IslandStateBus.withdraw(ChargingActivity.ID)
        }
    }

    /** Called by the settings screen after a permission or the on/off switch changed. */
    fun refresh() {
        calls.stop()
        calls.start()
        if (Prefs.of(this).settings.value.weather) weather.start() else weather.stop()
        weather.refresh()
        place()
    }

    @SuppressLint("ClickableViewAccessibility")
    private fun attachWindow() {
        params = WindowManager.LayoutParams(
            // Full width, the way the reference island works: the shape grows inside the window
            // instead of the window chasing the shape, so a panel can never be cut at an edge.
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or
                WindowManager.LayoutParams.FLAG_WATCH_OUTSIDE_TOUCH or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
            PixelFormat.TRANSLUCENT,
        ).apply {
            gravity = Gravity.TOP or Gravity.CENTER_HORIZONTAL
            layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS
            fitInsetsTypes = 0
            // Without this the system slides the window when its width changes, and the capsule is
            // seen off to one side before it reaches the camera again.
            if (Build.VERSION.SDK_INT >= 34) setCanPlayMoveAnimation(false)
        }
        val view = ComposeView(this)
        view.setViewTreeLifecycleOwner(this)
        view.setViewTreeSavedStateRegistryOwner(this)
        view.setViewTreeViewModelStoreOwner(this)
        view.setOnTouchListener { _, event ->
            if (event.action == MotionEvent.ACTION_OUTSIDE && userExpanded) {
                userExpanded = false
                place()
            }
            false
        }
        view.setContent {
            val shown = main
            IslandOverlay(
                activity = shown,
                second = if (expanded) null else running.firstOrNull { it.id != shown?.id },
                expanded = expanded,
                hole = hole,
                screenWidthPx = screenWidthPx,
                pill = PillSpec(
                    auto = settings.autoSize,
                    widthDp = settings.pillWidthDp.toFloat(),
                    heightDp = settings.pillHeightDp.toFloat(),
                    topGapDp = settings.topGapDp.toFloat(),
                    xOffsetDp = settings.xOffsetDp.toFloat(),
                ),
                onAction = ::onAction,
            )
        }
        window = view
        place()
        runCatching { wm.addView(view, params) }
    }

    /** Puts the window on the camera hole, and hides it where it does not belong. */
    private fun place() {
        val view = window ?: return
        if (placing) return
        placing = true
        try {
            placeWindow(view)
        } finally {
            placing = false
        }
    }

    private fun placeWindow(view: View) {
        // The broadcast is not the only word on the matter: a charger pulled while the service was
        // restarted, or one removed during a doze, would otherwise leave the bolt on the screen.
        if (main is ChargingActivity && !chargingNow()) {
            IslandStateBus.withdraw(ChargingActivity.ID)
            return
        }
        val metrics = wm.maximumWindowMetrics
        screenWidthPx = metrics.bounds.width().toFloat()
        hole = readCameraHole(wm, resources.displayMetrics.density)
        val density = resources.displayMetrics.density
        val bounds = IslandGeometry.compact(
            hole, screenWidthPx, density,
            widthDp = settings.pillWidthDp.toFloat(),
            heightDp = settings.pillHeightDp.toFloat(),
            topGapDp = settings.topGapDp.toFloat(),
            xOffsetDp = settings.xOffsetDp.toFloat(),
            auto = settings.autoSize,
        )
        // A panel gets the full width, centred; only the resting capsule takes the manual offset.
        val wantedX = if (expanded || settings.autoSize) 0 else (settings.xOffsetDp * density).toInt()
        val wantedY = bounds.top.toInt()
        // The phone's own report, not the service's configuration. Aspect ratio, not orientation:
        // a foldable half-open is still portrait, and a phone in landscape is wider than 1.2:1.
        val boundsPx = metrics.bounds
        val portrait = boundsPx.height() >= boundsPx.width() / LANDSCAPE_ASPECT
        // Hidden on the lock screen so that notification text is never shown there.
        val locked = getSystemService(KeyguardManager::class.java).isKeyguardLocked
        val show = Prefs.of(this).enabled && portrait && !locked
        val visibilityChanged = (view.visibility == View.VISIBLE) != show
        view.visibility = if (show) View.VISIBLE else View.GONE
        val positionChanged = params.x != wantedX || params.y != wantedY
        params.x = wantedX
        params.y = wantedY
        val sizeChanged = applySize()
        if (view.isAttachedToWindow && (visibilityChanged || positionChanged || sizeChanged)) {
            runCatching { wm.updateViewLayout(view, params) }
        }
    }

    /**
     * One window resize per state change, never one per animation frame.
     *
     * While a panel is open the window is big enough and fixed, so the shape springs open inside it at
     * the display's own frame rate; a wrapping window that grows every frame makes the system re-lay
     * out a surface each time, which is what made opening the island feel slow. It only shrinks back
     * once the shape has arrived at its resting size.
     *
     * @return true when the window size actually changed and has to be handed to the window manager.
     */
    private fun applySize(): Boolean {
        if (window == null) return false
        val wrapping = WindowManager.LayoutParams.WRAP_CONTENT
        val full = WindowManager.LayoutParams.MATCH_PARENT
        if (main == null) {
            // Never zero-sized (a zero-sized window stops producing frames), and one pixel wide and
            // tall so that it takes no touches from the status bar.
            sizeJob?.cancel()
            return resize(1, 1)
        }
        if (expanded) {
            sizeJob?.cancel()
            val density = resources.displayMetrics.density
            val height = IslandGeometry.panelWindowHeightDp(main?.kind ?: ActivityKind.Notification) * density
            return resize(full, height.toInt())
        }
        // Resting: a fixed width just wider than the capsule, so the status bar beside it stays
        // touchable and the window is not resized on every frame of the spring.
        val resting = restingWidthPx()
        if (params.width == resting && params.height == wrapping) return false
        // Coming from nothing is immediate; closing a panel waits so the shape is not cut off.
        if (params.height == 1 || (params.width != full && params.height == wrapping)) return resize(resting, wrapping)
        // One pending shrink only: a second one could not be cancelled when the panel reopens.
        if (sizeJob?.isActive == true) return false
        sizeJob = scope.launch {
            delay(SHRINK_MS)
            val view = window
            if (resize(restingWidthPx(), wrapping) && view != null && view.isAttachedToWindow) {
                runCatching { wm.updateViewLayout(view, params) }
            }
        }
        return false
    }

    /** The widest the resting capsule gets (two activities), plus room for the spring's overshoot. */
    private fun restingWidthPx(): Int {
        val density = resources.displayMetrics.density
        val capsule = IslandGeometry.compact(
            hole, screenWidthPx, density,
            widthDp = settings.pillWidthDp.toFloat(),
            heightDp = settings.pillHeightDp.toFloat(),
            topGapDp = settings.topGapDp.toFloat(),
            xOffsetDp = settings.xOffsetDp.toFloat(),
            auto = settings.autoSize,
        )
        return (capsule.width + RESTING_EXTRA_DP * density).toInt()
    }

    private fun resize(width: Int, height: Int): Boolean {
        val changed = params.width != width || params.height != height
        params.width = width
        params.height = height
        return changed
    }

    private fun onAction(action: IslandAction) {
        when (action) {
            IslandAction.ToggleExpanded -> {
                userExpanded = !expanded
                banner?.let { IslandStateBus.withdraw(it.id) }
            }
            IslandAction.Open -> open(main)
            IslandAction.OpenSecond -> open(running.getOrNull(1))
            else -> Control.perform(action, main) { userExpanded = false }
        }
        if (action != IslandAction.Open && action != IslandAction.OpenSecond) place()
    }

    /** A tap on a cover or a title goes to the app behind the activity, as on iOS. */
    private fun open(activity: IslandActivity?) {
        runCatching {
            when (activity) {
                is MediaActivity -> {
                    val launch = packageManager.getLaunchIntentForPackage(activity.packageName)
                    if (launch == null) Log.i(TAG, "no launch intent for ${activity.packageName}")
                    launch?.let {
                        it.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED)
                        startActivity(it)
                        Log.i(TAG, "opened ${activity.packageName}")
                    }
                }
                is CallActivity -> {
                    // showInCallScreen() is reserved for the system, so the dialer is asked for its
                    // own screen instead: the user lands in the phone app, as the island does on iOS.
                    val dial = Intent(Intent.ACTION_DIAL)
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    startActivity(dial)
                }
                is NotificationActivity -> {
                    IslandNotificationListener.intents[activity.current?.key]?.let { pending ->
                        if (Build.VERSION.SDK_INT >= 34) {
                            val options = ActivityOptions.makeBasic().setPendingIntentBackgroundActivityStartMode(
                                ActivityOptions.MODE_BACKGROUND_ACTIVITY_START_ALLOWED,
                            )
                            pending.send(this, 0, null, null, null, null, options.toBundle())
                        } else {
                            pending.send()
                        }
                    }
                    IslandStateBus.withdraw(activity.id)
                }
                null -> Unit
                else -> userExpanded = true
            }
        }
    }

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        place()
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) = Unit

    override fun onInterrupt() = Unit

    override fun onUnbind(intent: Intent?): Boolean {
        shutDown()
        return false
    }

    override fun onDestroy() {
        shutDown()
        super.onDestroy()
    }

    private fun shutDown() {
        val view = window ?: return
        window = null
        instance = null
        scope.cancel()
        scope = MainScope()
        runCatching { unregisterReceiver(receiver) }
        runCatching { wm.removeView(view) }
        media.stop()
        calls.stop()
        weather.stop()
        chargingJob?.cancel()
        Control.attach(null, null)
        registry.currentState = Lifecycle.State.DESTROYED
    }

    companion object {
        private const val SHRINK_MS = 520L
        private const val RESTING_EXTRA_DP = 70f
        private const val CHARGE_POLL_MS = 5_000L
        private const val CHARGE_LIMIT_MS = 30 * 60_000L
        /** A phone is in landscape once it is wider than this multiple of its height. */
        private const val LANDSCAPE_ASPECT = 1.2f
        private const val TAG = "IslandService"
    private const val BANNER_MS = 4500L

        @SuppressLint("StaticFieldLeak")
        var instance: IslandAccessibilityService? = null
            private set
    }
}
