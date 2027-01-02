package dev.gaidi.dynamicisland.settings

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.net.Uri
import android.os.Bundle
import android.provider.Settings
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.absoluteOffset
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.graphics.drawable.toBitmap
import dev.gaidi.dynamicisland.BuildConfig
import dev.gaidi.dynamicisland.R
import dev.gaidi.dynamicisland.geometry.IslandGeometry
import dev.gaidi.dynamicisland.model.IslandSettings
import dev.gaidi.dynamicisland.service.IslandAccessibilityService
import dev.gaidi.dynamicisland.service.readCameraHole
import dev.gaidi.dynamicisland.sources.activity.LiveActivityEngine
import kotlin.math.roundToInt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private val Card = Color(0xFF1C1C1E)
private val Line = Color(0xFF38383A)
private val Dim = Color(0xFF8E8E93)
private val Blue = Color(0xFF0A84FF)
private val Green = Color(0xFF30D158)
private val Orange = Color(0xFFFF9F0A)
private val Red = Color(0xFFFF453A)
private val Purple = Color(0xFFBF5AF2)

private enum class Page { Home, Permissions, Size, Motion, Notifications, Try }

private class AppEntry(val packageName: String, val label: String, val icon: Bitmap?)

/** The settings, arranged as iOS arranges them: grouped rows, and a page for each subject. */
class SettingsActivity : ComponentActivity() {

    private val askPermissions = registerForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        resumes++
        IslandAccessibilityService.instance?.refresh()
    }

    /** Bumped whenever the user may have changed a permission, so the rows are read again. */
    private var resumes by mutableStateOf(0)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val prefs = Prefs.of(this)
        setContent {
            var page by rememberSaveable { mutableStateOf(Page.Home) }
            var settings by remember { mutableStateOf(prefs.read()) }
            var on by remember { mutableStateOf(prefs.enabled) }
            val change: (IslandSettings) -> Unit = { next ->
                prefs.update { next }
                settings = next
            }
            BackHandler(enabled = page != Page.Home) { page = Page.Home }

            Column(
                modifier = Modifier.fillMaxSize().background(Color.Black).safeDrawingPadding()
                    .padding(horizontal = 16.dp),
            ) {
                val title = when (page) {
                    Page.Home -> R.string.app_name
                    Page.Permissions -> R.string.permissions
                    Page.Size -> R.string.size
                    Page.Motion -> R.string.motion
                    Page.Notifications -> R.string.notifications
                    Page.Try -> R.string.try_it
                }
                if (page != Page.Home) {
                    val back = if (LocalLayoutDirection.current == LayoutDirection.Rtl) "›" else "‹"
                    Text(
                        text = "$back  " + stringResource(R.string.app_name),
                        color = Blue,
                        fontSize = 17.sp,
                        modifier = Modifier.clickable { page = Page.Home }.padding(vertical = 10.dp),
                    )
                }
                Text(
                    text = stringResource(title),
                    color = Color.White,
                    fontSize = 32.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(vertical = 12.dp),
                )
                // The preview stays put while the sliders under it move.
                if (page == Page.Home || page == Page.Size || page == Page.Motion) {
                    Preview(settings)
                    Spacer(Modifier.height(16.dp))
                }
                if (page == Page.Notifications) {
                    NotificationsPage(settings, change)
                } else {
                    val scroll = remember(page) { androidx.compose.foundation.ScrollState(0) }
                    Column(
                        modifier = Modifier.fillMaxWidth().weight(1f).verticalScroll(scroll),
                        verticalArrangement = Arrangement.spacedBy(20.dp),
                    ) {
                        when (page) {
                            Page.Home -> Home(settings, change, on, {
                                on = it
                                prefs.enabled = it
                                IslandAccessibilityService.instance?.refresh()
                            }) { page = it }
                            Page.Permissions -> PermissionsPage()
                            Page.Size -> SizePage(settings, change)
                            Page.Motion -> MotionPage(settings, change)
                            Page.Try -> TryPage()
                            Page.Notifications -> Unit
                        }
                        Spacer(Modifier.height(8.dp))
                    }
                }
            }
        }
    }

    override fun onResume() {
        super.onResume()
        resumes++
        IslandAccessibilityService.instance?.refresh()
    }

    @Composable
    private fun Home(
        settings: IslandSettings,
        change: (IslandSettings) -> Unit,
        on: Boolean,
        setOn: (Boolean) -> Unit,
        open: (Page) -> Unit,
    ) {
        Group { SwitchRow(R.string.show_island, "●", Green, on, last = true, onChange = setOn) }

        val granted = permissions().count { it.second }
        val total = permissions().size
        Group {
            LinkRow(
                R.string.permissions, "✓", if (granted == total) Green else Orange,
                value = stringResource(R.string.permissions_count, granted, total),
                last = true,
            ) { open(Page.Permissions) }
        }

        Group(R.string.activities) {
            SwitchRow(R.string.calls, "✆", Green, settings.call) { change(settings.copy(call = it)) }
            SwitchRow(R.string.music, "♪", Red, settings.media) { change(settings.copy(media = it)) }
            SwitchRow(R.string.timers, "◔", Orange, settings.timer) { change(settings.copy(timer = it)) }
            SwitchRow(R.string.weather, "☀", Blue, settings.weather, last = true) {
                change(settings.copy(weather = it))
                if (it) askPermissions.launch(arrayOf(Manifest.permission.ACCESS_COARSE_LOCATION))
                IslandAccessibilityService.instance?.refresh()
            }
        }

        Group {
            LinkRow(R.string.notifications, "✉", Red) { open(Page.Notifications) }
            LinkRow(R.string.size, "⤢", Blue) { open(Page.Size) }
            LinkRow(R.string.motion, "≋", Purple) { open(Page.Motion) }
            LinkRow(R.string.try_it, "▶", Dim, last = true) { open(Page.Try) }
        }

        Text(
            text = stringResource(R.string.version, BuildConfig.VERSION_NAME),
            color = Dim,
            fontSize = 12.sp,
        )
    }

    private fun permissions(): List<Pair<Int, Boolean>> {
        resumes // read, so the rows follow a change
        val accessibility = IslandAccessibilityService.instance != null ||
            Settings.Secure.getString(contentResolver, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES)
                .orEmpty().contains("$packageName/")
        val listener = Settings.Secure.getString(contentResolver, "enabled_notification_listeners")
            .orEmpty().contains(packageName)
        val phone = checkSelfPermission(Manifest.permission.READ_PHONE_STATE) == PackageManager.PERMISSION_GRANTED
        return listOf(
            R.string.perm_accessibility to accessibility,
            R.string.perm_notifications to listener,
            R.string.perm_phone to phone,
        )
    }

    @Composable
    private fun PermissionsPage() {
        val rows = permissions()
        Group {
            rows.forEachIndexed { index, (title, granted) ->
                LinkRow(
                    title,
                    if (granted) "✓" else "!",
                    if (granted) Green else Orange,
                    value = stringResource(if (granted) R.string.granted else R.string.tap_to_allow),
                    last = index == rows.lastIndex,
                ) {
                    when (title) {
                        R.string.perm_accessibility -> startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
                        R.string.perm_notifications ->
                            startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))
                        else -> askPermissions.launch(
                            arrayOf(Manifest.permission.READ_PHONE_STATE, Manifest.permission.ANSWER_PHONE_CALLS),
                        )
                    }
                }
            }
        }
        Hint(R.string.restricted_hint)
        Group {
            ButtonRow(R.string.app_info, last = true) {
                startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:$packageName")))
            }
        }
    }

    /** The capsule as these settings draw it; a touch opens it with the chosen spring. */
    @Composable
    private fun Preview(settings: IslandSettings) {
        val context = LocalContext.current
        val density = LocalDensity.current.density
        var open by remember { mutableStateOf(false) }
        val windows = context.getSystemService(WindowManager::class.java)
        val screen = windows.currentWindowMetrics.bounds.width().toFloat()
        val bounds = IslandGeometry.compact(
            readCameraHole(windows, density), screen, density,
            settings.pillWidthDp.toFloat(), settings.pillHeightDp.toFloat(),
            settings.topGapDp.toFloat(), settings.xOffsetDp.toFloat(), settings.autoSize,
        )
        val spec = spring<androidx.compose.ui.unit.Dp>(settings.damping, settings.stiffness)
        val width by animateDpAsState(if (open) 300.dp else (bounds.width / density).dp, spec, label = "w")
        val height by animateDpAsState(if (open) 96.dp else (bounds.height / density).dp, spec, label = "h")
        Box(
            modifier = Modifier.fillMaxWidth().height(130.dp).clip(RoundedCornerShape(20.dp))
                .background(Color(0xFF3A4A6B)),
            contentAlignment = Alignment.TopCenter,
        ) {
            val top = (bounds.top / density).coerceAtMost(30f).dp
            val shift = if (settings.autoSize || open) 0.dp else settings.xOffsetDp.dp
            Box(
                Modifier.absoluteOffset(x = shift, y = top).size(width, height)
                    .clip(RoundedCornerShape(if (open) 36.dp else height / 2))
                    .background(Color.Black)
                    .clickable { open = !open },
                contentAlignment = Alignment.Center,
            ) {
                // The camera, so the fit can be judged.
                if (!open) Box(Modifier.size(12.dp).clip(CircleShape).background(Color(0xFF1B2A3A)))
            }
        }
    }

    @Composable
    private fun SizePage(settings: IslandSettings, change: (IslandSettings) -> Unit) {
        Hint(R.string.preview_hint)
        Group {
            SwitchRow(R.string.auto_size, "◎", Green, settings.autoSize, last = true) {
                change(settings.copy(autoSize = it))
            }
        }
        if (settings.autoSize) return
        Group {
            SliderRow(R.string.width, settings.pillWidthDp, IslandGeometry.MIN_WIDTH_DP..IslandGeometry.MAX_WIDTH_DP) {
                change(settings.copy(pillWidthDp = it))
            }
            SliderRow(R.string.height, settings.pillHeightDp, IslandGeometry.MIN_HEIGHT_DP..IslandGeometry.MAX_HEIGHT_DP) {
                change(settings.copy(pillHeightDp = it))
            }
            SliderRow(R.string.top_gap, settings.topGapDp, IslandGeometry.MIN_TOP_GAP_DP..IslandGeometry.MAX_TOP_GAP_DP) {
                change(settings.copy(topGapDp = it))
            }
            // Left is left in every language.
            SliderRow(
                R.string.sideways, settings.xOffsetDp,
                IslandGeometry.MIN_X_OFFSET_DP..IslandGeometry.MAX_X_OFFSET_DP,
                physical = true, last = true,
            ) { change(settings.copy(xOffsetDp = it)) }
        }
        Group {
            ButtonRow(R.string.apple_sizes) {
                val windows = getSystemService(WindowManager::class.java)
                val hole = readCameraHole(windows, resources.displayMetrics.density)
                change(
                    settings.copy(
                        pillWidthDp = IslandGeometry.iosCompactWidthDp(hole, resources.displayMetrics.density)
                            .roundToInt().coerceIn(70, 190),
                        pillHeightDp = IslandGeometry.HIG_COMPACT_HEIGHT_DP.roundToInt(),
                        topGapDp = 0,
                        xOffsetDp = 0,
                    ),
                )
            }
            ButtonRow(R.string.reset, last = true) {
                change(settings.copy(pillWidthDp = 96, pillHeightDp = 38, topGapDp = 4, xOffsetDp = 0))
            }
        }
    }

    @Composable
    private fun MotionPage(settings: IslandSettings, change: (IslandSettings) -> Unit) {
        Hint(R.string.preview_hint)
        Group(R.string.speed) {
            listOf(R.string.speed_calm, R.string.speed_ios, R.string.speed_quick).forEachIndexed { i, name ->
                ChoiceRow(stringResource(name), settings.motionSpeed == i, last = i == 2) {
                    change(settings.copy(motionSpeed = i))
                }
            }
        }
        Group(R.string.bounce) {
            listOf(R.string.bounce_none, R.string.speed_ios, R.string.bounce_lively).forEachIndexed { i, name ->
                ChoiceRow(stringResource(name), settings.bounce == i, last = i == 2) {
                    change(settings.copy(bounce = i))
                }
            }
        }
    }

    @Composable
    private fun ColumnScope.NotificationsPage(settings: IslandSettings, change: (IslandSettings) -> Unit) {
        val context = LocalContext.current
        val apps by produceState(emptyList<AppEntry>()) { value = withContext(Dispatchers.IO) { launchable(context) } }
        androidx.compose.foundation.lazy.LazyColumn(Modifier.fillMaxWidth().weight(1f)) {
            item {
                Column(verticalArrangement = Arrangement.spacedBy(20.dp)) {
                    Group {
                        SwitchRow(R.string.notifications, "✉", Red, settings.notification) {
                            change(settings.copy(notification = it))
                        }
                        SwitchRow(R.string.hide_text, "◉", Blue, settings.hideNotificationContent, last = true) {
                            change(settings.copy(hideNotificationContent = it))
                        }
                    }
                    Hint(R.string.private_hint)
                    Group(R.string.banner_time) {
                        listOf(3, 5, 8).forEach { seconds ->
                            ChoiceRow(
                                stringResource(R.string.seconds, seconds),
                                settings.bannerSeconds == seconds,
                                last = seconds == 8,
                            ) { change(settings.copy(bannerSeconds = seconds)) }
                        }
                    }
                    Hint(R.string.apps_hint)
                }
            }
            items(apps.size, key = { apps[it].packageName }) { i ->
                val app = apps[i]
                Row(
                    Modifier.fillMaxWidth().background(Card).heightIn(min = 52.dp).padding(horizontal = 16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    app.icon?.let {
                        Image(it.asImageBitmap(), null, Modifier.size(30.dp).clip(RoundedCornerShape(7.dp)))
                    }
                    Spacer(Modifier.width(12.dp))
                    Text(app.label, color = Color.White, fontSize = 16.sp, modifier = Modifier.weight(1f))
                    IosSwitch(app.packageName !in settings.mutedApps) { shown ->
                        change(
                            settings.copy(
                                mutedApps = if (shown) settings.mutedApps - app.packageName
                                else settings.mutedApps + app.packageName,
                            ),
                        )
                    }
                }
            }
        }
    }

    private fun launchable(context: Context): List<AppEntry> {
        val manager = context.packageManager
        val main = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        return manager.queryIntentActivities(main, 0)
            .distinctBy { it.activityInfo.packageName }
            .filter { it.activityInfo.packageName != context.packageName }
            .map {
                AppEntry(
                    it.activityInfo.packageName,
                    it.loadLabel(manager).toString(),
                    runCatching { it.loadIcon(manager).toBitmap(72, 72) }.getOrNull(),
                )
            }
            .sortedBy { it.label.lowercase() }
    }

    @Composable
    private fun TryPage() {
        Group {
            ButtonRow(R.string.try_timer) {
                LiveActivityEngine.addCountdown(LiveActivityEngine.COUNTDOWN_ID, "", 300_000)
            }
            ButtonRow(R.string.try_stopwatch) {
                LiveActivityEngine.addStopwatch(LiveActivityEngine.STOPWATCH_ID, "")
            }
            ButtonRow(R.string.clear, Red, last = true) {
                LiveActivityEngine.cancel(LiveActivityEngine.COUNTDOWN_ID)
                LiveActivityEngine.cancel(LiveActivityEngine.STOPWATCH_ID)
            }
        }
    }

    @Composable
    private fun Group(title: Int? = null, content: @Composable ColumnScope.() -> Unit) {
        Column {
            if (title != null) {
                Text(stringResource(title), color = Dim, fontSize = 13.sp, modifier = Modifier.padding(16.dp, 0.dp, 16.dp, 6.dp))
            }
            Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(Card), content = content)
        }
    }

    @Composable
    private fun Hint(text: Int) {
        Text(stringResource(text), color = Dim, fontSize = 13.sp, modifier = Modifier.padding(horizontal = 16.dp))
    }

    /** One row of a group: an optional tinted icon, its name, and what sits at the far end. */
    @Composable
    private fun BaseRow(
        title: String,
        icon: String?,
        tint: Color,
        last: Boolean,
        color: Color = Color.White,
        onClick: (() -> Unit)? = null,
        end: @Composable () -> Unit = {},
    ) {
        Column(if (onClick == null) Modifier else Modifier.clickable { onClick() }) {
            Row(
                Modifier.fillMaxWidth().heightIn(min = 52.dp).padding(horizontal = 16.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (icon != null) {
                    Box(
                        Modifier.size(30.dp).clip(RoundedCornerShape(7.dp)).background(tint),
                        contentAlignment = Alignment.Center,
                    ) { Text(icon, color = Color.White, fontSize = 15.sp) }
                    Spacer(Modifier.width(12.dp))
                }
                Text(title, color = color, fontSize = 16.sp, modifier = Modifier.weight(1f).padding(vertical = 8.dp))
                end()
            }
            if (!last) {
                Box(Modifier.fillMaxWidth().padding(start = if (icon != null) 58.dp else 16.dp).height(0.5.dp).background(Line))
            }
        }
    }

    @Composable
    private fun SwitchRow(title: Int, icon: String, tint: Color, checked: Boolean, last: Boolean = false, onChange: (Boolean) -> Unit) {
        BaseRow(stringResource(title), icon, tint, last) { IosSwitch(checked, onChange) }
    }

    @Composable
    private fun LinkRow(title: Int, icon: String, tint: Color, value: String = "", last: Boolean = false, onClick: () -> Unit) {
        val chevron = if (LocalLayoutDirection.current == LayoutDirection.Rtl) "‹" else "›"
        BaseRow(stringResource(title), icon, tint, last, onClick = onClick) {
            Text("$value  $chevron", color = Dim, fontSize = 15.sp)
        }
    }

    @Composable
    private fun ChoiceRow(title: String, chosen: Boolean, last: Boolean, onClick: () -> Unit) {
        BaseRow(title, null, Dim, last, onClick = onClick) {
            if (chosen) Text("✓", color = Blue, fontSize = 18.sp, fontWeight = FontWeight.Bold)
        }
    }

    @Composable
    private fun ButtonRow(title: Int, color: Color = Blue, last: Boolean = false, onClick: () -> Unit) {
        BaseRow(stringResource(title), null, Dim, last, color = color, onClick = onClick)
    }

    @Composable
    private fun IosSwitch(checked: Boolean, onChange: (Boolean) -> Unit) {
        Switch(
            checked = checked,
            onCheckedChange = onChange,
            colors = SwitchDefaults.colors(
                checkedThumbColor = Color.White,
                checkedTrackColor = Green,
                checkedBorderColor = Green,
                uncheckedThumbColor = Color.White,
                uncheckedTrackColor = Line,
                uncheckedBorderColor = Line,
            ),
        )
    }

    @Composable
    private fun SliderRow(
        title: Int,
        value: Int,
        range: ClosedFloatingPointRange<Float>,
        physical: Boolean = false,
        last: Boolean = false,
        onChange: (Int) -> Unit,
    ) {
        val direction = if (physical) LayoutDirection.Ltr else LocalLayoutDirection.current
        Column(Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text(stringResource(title), color = Color.White, fontSize = 15.sp)
                Text("$value dp", color = Dim, fontSize = 13.sp)
            }
            CompositionLocalProvider(LocalLayoutDirection provides direction) {
                Slider(
                    value = value.toFloat().coerceIn(range.start, range.endInclusive),
                    onValueChange = { onChange(it.roundToInt()) },
                    valueRange = range,
                    colors = SliderDefaults.colors(thumbColor = Color.White, activeTrackColor = Blue, inactiveTrackColor = Line),
                )
            }
            if (!last) Box(Modifier.fillMaxWidth().height(0.5.dp).background(Line))
        }
    }
}
