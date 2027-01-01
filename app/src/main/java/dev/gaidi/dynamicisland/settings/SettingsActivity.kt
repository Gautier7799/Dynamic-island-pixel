package dev.gaidi.dynamicisland.settings

import android.Manifest
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.provider.Settings
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.gaidi.dynamicisland.BuildConfig
import dev.gaidi.dynamicisland.geometry.CameraHole
import dev.gaidi.dynamicisland.geometry.IslandGeometry
import dev.gaidi.dynamicisland.model.IslandSettings
import dev.gaidi.dynamicisland.service.IslandAccessibilityService
import dev.gaidi.dynamicisland.service.readCameraHole
import dev.gaidi.dynamicisland.sources.activity.LiveActivityEngine
import kotlin.math.roundToInt

/**
 * Everything the island needs from the user in one screen: the overlay, the notification listener,
 * the telephone permissions, and what the island is allowed to show.
 */
class SettingsActivity : ComponentActivity() {

    private val askPermissions = registerForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {}

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            val prefs = remember { Prefs.of(this) }
            var settings by remember { mutableStateOf(prefs.read()) }

            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color(0xFF000000))
                    .verticalScroll(rememberScrollState())
                    .padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                Text("Dynamic Island", color = Color.White, fontSize = 26.sp, fontWeight = FontWeight.Bold)
                Text(
                    text = "The island hugs the Pixel 8 camera hole and opens for calls, music, timers and notifications.",
                    color = Color(0xFF8E8E93),
                    fontSize = 13.sp,
                )

                // Re-read each time the user comes back from a system settings page.
                val tick = resumes
                var on by remember { mutableStateOf(prefs.enabled) }
                Section("Permissions") {
                    key(tick) {
                        PermissionRow(
                            title = "Accessibility service (required)",
                            granted = IslandAccessibilityService.instance != null || accessibilityGranted(),
                            onAsk = { startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)) },
                        )
                        PermissionRow(
                            title = "Notification access (music and banners)",
                            granted = notificationAccessGranted(),
                            onAsk = { startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)) },
                        )
                        PermissionRow(
                            title = "Phone calls",
                            granted = phonePermissionsGranted(),
                            onAsk = {
                                askPermissions.launch(
                                    arrayOf(Manifest.permission.READ_PHONE_STATE, Manifest.permission.ANSWER_PHONE_CALLS),
                                )
                            },
                        )
                    }
                    Text(
                        text = "If a switch is greyed out: tap below, open the top-right menu, choose \"Allow restricted settings\", then try again.",
                        color = Color(0xFF8E8E93),
                        fontSize = 12.sp,
                    )
                    Button(
                        onClick = {
                            startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:$packageName")))
                        },
                        modifier = Modifier.fillMaxWidth(),
                    ) { Text("App info") }
                    Toggle("Show the island", on) {
                        on = it
                        prefs.enabled = it
                        IslandAccessibilityService.instance?.refresh()
                    }
                }

                Section("What the island shows") {
                    Toggle("Calls", settings.call) { settings = write(prefs, settings.copy(call = it)) }
                    Toggle("Timers and stopwatches", settings.timer) { settings = write(prefs, settings.copy(timer = it)) }
                    Toggle("Music", settings.media) { settings = write(prefs, settings.copy(media = it)) }
                    Toggle("Notifications", settings.notification) { settings = write(prefs, settings.copy(notification = it)) }
                    Toggle("Weather", settings.weather) {
                        settings = write(prefs, settings.copy(weather = it))
                        if (it) askPermissions.launch(arrayOf(Manifest.permission.ACCESS_COARSE_LOCATION))
                        IslandAccessibilityService.instance?.refresh()
                    }
                }

                Section("Privacy") {
                    Toggle("Hide notification text", settings.hideNotificationContent) {
                        settings = write(prefs, settings.copy(hideNotificationContent = it))
                    }
                    Text(
                        text = "A notification the phone marks private never shows its text, whatever this is set to.",
                        color = Color(0xFF8E8E93),
                        fontSize = 12.sp,
                    )
                }

                Section("Capsule") {
                    Toggle("Fit this phone automatically", settings.autoSize) {
                        settings = write(prefs, settings.copy(autoSize = it))
                    }
                    Text(
                        text = "Measured from your own camera hole — on a Pixel 8 that is a small round hole, not the wide bar an iPhone hides, so the island stays compact.",
                        color = Color(0xFF8E8E93),
                        fontSize = 12.sp,
                    )
                    if (settings.autoSize) {
                        MeasuredCapsule()
                    } else {
                        NumberSlider(
                            label = "Width",
                            value = settings.pillWidthDp,
                            range = IslandGeometry.MIN_WIDTH_DP..IslandGeometry.MAX_WIDTH_DP,
                            onChange = { settings = write(prefs, settings.copy(pillWidthDp = it)) },
                        )
                        NumberSlider(
                            label = "Height",
                            value = settings.pillHeightDp,
                            range = IslandGeometry.MIN_HEIGHT_DP..IslandGeometry.MAX_HEIGHT_DP,
                            onChange = { settings = write(prefs, settings.copy(pillHeightDp = it)) },
                        )
                        NumberSlider(
                            label = "Distance from the top",
                            value = settings.topGapDp,
                            range = IslandGeometry.MIN_TOP_GAP_DP..IslandGeometry.MAX_TOP_GAP_DP,
                            onChange = { settings = write(prefs, settings.copy(topGapDp = it)) },
                        )
                        NumberSlider(
                            label = "Sideways",
                            value = settings.xOffsetDp,
                            range = IslandGeometry.MIN_X_OFFSET_DP..IslandGeometry.MAX_X_OFFSET_DP,
                            onChange = { settings = write(prefs, settings.copy(xOffsetDp = it)) },
                        )
                        Text(
                            text = "The island is never drawn smaller than your camera hole: raise the height and it grows under the hole, lower it and it stops at the hole.",
                            color = Color(0xFF8E8E93),
                            fontSize = 12.sp,
                        )
                        Button(
                            onClick = {
                                val preset = applePreset()
                                settings = write(
                                    prefs,
                                    settings.copy(
                                        pillWidthDp = preset.first,
                                        pillHeightDp = preset.second,
                                        topGapDp = 0,
                                        xOffsetDp = 0,
                                    ),
                                )
                            },
                            modifier = Modifier.fillMaxWidth(),
                        ) { Text("Apple's published sizes") }
                        Button(
                            onClick = {
                                settings = write(
                                    prefs,
                                    settings.copy(pillWidthDp = 96, pillHeightDp = 38, topGapDp = 4, xOffsetDp = 0),
                                )
                            },
                            modifier = Modifier.fillMaxWidth(),
                        ) { Text("Reset the capsule") }
                    }
                }

                Section("Try it") {
                    Button(onClick = { startTimer(seconds = 300) }, modifier = Modifier.fillMaxWidth()) {
                        Text("Try a 5 minute timer")
                    }
                    Button(onClick = { startStopwatch() }, modifier = Modifier.fillMaxWidth()) { Text("Try a stopwatch") }
                    Button(
                        onClick = {
                            LiveActivityEngine.cancel(LiveActivityEngine.COUNTDOWN_ID)
                            LiveActivityEngine.cancel(LiveActivityEngine.STOPWATCH_ID)
                        },
                        modifier = Modifier.fillMaxWidth(),
                    ) { Text("Clear") }
                }

                Text(
                    text = "Version ${BuildConfig.VERSION_NAME} · the island never uses root",
                    color = Color(0xFF636366),
                    fontSize = 11.sp,
                )
                Spacer(Modifier.height(20.dp))
            }
        }
    }

    private var resumes by mutableStateOf(0)

    override fun onResume() {
        super.onResume()
        resumes++
        IslandAccessibilityService.instance?.refresh()
    }

    private fun write(prefs: Prefs, next: IslandSettings): IslandSettings {
        prefs.update { next }
        return next
    }

    private fun startTimer(seconds: Long) {
        LiveActivityEngine.addCountdown(LiveActivityEngine.COUNTDOWN_ID, "Timer", seconds * 1000)
    }

    private fun startStopwatch() {
        LiveActivityEngine.addStopwatch(LiveActivityEngine.STOPWATCH_ID, "Stopwatch")
    }

    private fun accessibilityGranted(): Boolean =
        Settings.Secure.getString(contentResolver, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES)
            .orEmpty().contains("$packageName/")

    private fun notificationAccessGranted(): Boolean {
        val enabled = Settings.Secure.getString(contentResolver, "enabled_notification_listeners").orEmpty()
        return enabled.contains(packageName)
    }

    private fun phonePermissionsGranted(): Boolean =
        checkSelfPermission(Manifest.permission.READ_PHONE_STATE) == android.content.pm.PackageManager.PERMISSION_GRANTED

    @Composable
    private fun Section(title: String, content: @Composable () -> Unit) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .background(Color(0xFF1C1C1E), RoundedCornerShape(16.dp))
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Text(title, color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
            content()
        }
    }

    /** Apple's compact island, measured against this phone's hole: hole + 2 x 52.33 dp, 36.67 dp tall. */
    private fun applePreset(): Pair<Int, Int> {
        val metrics = getSystemService(WindowManager::class.java).currentWindowMetrics
        val hole = metrics.windowInsets.displayCutout?.boundingRects?.firstOrNull()?.let {
            CameraHole(it.left.toFloat(), it.top.toFloat(), it.width().toFloat(), it.height().toFloat())
        }
        val width = IslandGeometry.iosCompactWidthDp(hole, resources.displayMetrics.density)
            .roundToInt()
            .coerceIn(IslandGeometry.MIN_WIDTH_DP.toInt(), IslandGeometry.MAX_WIDTH_DP.toInt())
        val height = IslandGeometry.HIG_COMPACT_HEIGHT_DP.roundToInt()
            .coerceIn(IslandGeometry.MIN_HEIGHT_DP.toInt(), IslandGeometry.MAX_HEIGHT_DP.toInt())
        return width to height
    }

    /** What the automatic capsule works out to on this phone, so the number is not a mystery. */
    @Composable
    private fun MeasuredCapsule() {
        val context = LocalContext.current
        val density = LocalDensity.current.density
        val bounds = remember(density) {
            val metrics = context.getSystemService(WindowManager::class.java).currentWindowMetrics
            val hole = readCameraHole(
                context.getSystemService(WindowManager::class.java),
                context.resources.displayMetrics.density,
            )
            IslandGeometry.compact(hole, metrics.bounds.width().toFloat(), density, auto = true)
        }
        Text(
            text = "On this phone: ${(bounds.width / density).roundToInt()} x ${(bounds.height / density).roundToInt()} dp, "
                + "${(bounds.top / density).roundToInt()} dp below the top edge.",
            color = Color(0xFF30D158),
            fontSize = 13.sp,
            fontWeight = FontWeight.Medium,
        )
    }

    @Composable
    private fun NumberSlider(
        label: String,
        value: Int,
        range: ClosedFloatingPointRange<Float>,
        onChange: (Int) -> Unit,
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text(label, color = Color.White, fontSize = 14.sp)
                Text("${value}dp", color = Color(0xFF8E8E93), fontSize = 13.sp)
            }
            Slider(
                value = value.toFloat().coerceIn(range.start, range.endInclusive),
                onValueChange = { onChange(it.toInt()) },
                valueRange = range,
            )
        }
    }

    @Composable
    private fun Toggle(title: String, checked: Boolean, onChange: (Boolean) -> Unit) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(title, color = Color.White, fontSize = 14.sp)
            Switch(checked = checked, onCheckedChange = onChange)
        }
    }

    @Composable
    private fun PermissionRow(title: String, granted: Boolean, onAsk: () -> Unit) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable { onAsk() },
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(title, color = Color.White, fontSize = 14.sp)
            Text(if (granted) "Granted" else "Tap to allow", color = if (granted) Color(0xFF30D158) else Color(0xFFFF9F0A), fontSize = 12.sp)
        }
    }
}
