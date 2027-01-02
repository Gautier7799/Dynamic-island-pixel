package dev.gaidi.dynamicisland.sources.weather

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.location.Location
import android.location.LocationManager
import dev.gaidi.dynamicisland.model.WeatherActivity
import dev.gaidi.dynamicisland.service.IslandStateBus
import java.net.HttpURLConnection
import java.net.URL
import java.util.Locale
import kotlin.math.roundToInt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject

/**
 * The weather, from Open-Meteo: no key, no account, one request every half hour.
 *
 * Coarse location only, and the only thing that leaves the phone is a latitude and longitude rounded
 * to three decimals. A failed request keeps the island showing the last reading rather than vanishing.
 */
class WeatherSource(private val context: Context) {

    private val scope = MainScope()
    private var job: Job? = null
    private var published: WeatherActivity? = null

    fun start() {
        if (job != null) return
        job = scope.launch {
            while (true) {
                fetch()?.let {
                    published = it
                    IslandStateBus.publish(it)
                }
                delay(REFRESH_MS)
            }
        }
    }

    /** Ask now, e.g. right after the user turned the weather on. */
    fun refresh() {
        scope.launch {
            fetch()?.let {
                published = it
                IslandStateBus.publish(it)
            }
        }
    }

    fun stop() {
        job?.cancel()
        job = null
        published?.let { IslandStateBus.withdraw(it.id) }
        published = null
    }

    private suspend fun fetch(): WeatherActivity? {
        val location = lastLocation() ?: return null
        return withContext(Dispatchers.IO) {
            runCatching {
                val latitude = "%.3f".format(Locale.US, location.latitude)
                val longitude = "%.3f".format(Locale.US, location.longitude)
                val url = URL(
                    "https://api.open-meteo.com/v1/forecast?latitude=$latitude&longitude=$longitude" +
                        "&current=temperature_2m,weather_code",
                )
                val connection = url.openConnection() as HttpURLConnection
                try {
                    connection.connectTimeout = 8000
                    connection.readTimeout = 8000
                    if (connection.responseCode != HttpURLConnection.HTTP_OK) return@runCatching null
                    val body = connection.inputStream.bufferedReader().use { it.readText() }
                    val current = JSONObject(body).getJSONObject("current")
                    WeatherActivity(
                        temperatureC = current.getDouble("temperature_2m").roundToInt(),
                        code = current.getInt("weather_code"),
                    )
                } finally {
                    connection.disconnect()
                }
            }.getOrNull()
        }
    }

    private fun lastLocation(): Location? {
        val granted = context.checkSelfPermission(Manifest.permission.ACCESS_COARSE_LOCATION) ==
            PackageManager.PERMISSION_GRANTED
        if (!granted) return null
        val manager = context.getSystemService(LocationManager::class.java) ?: return null
        return runCatching {
            manager.getLastKnownLocation(LocationManager.NETWORK_PROVIDER)
                ?: manager.getLastKnownLocation(LocationManager.GPS_PROVIDER)
                ?: manager.getLastKnownLocation(LocationManager.PASSIVE_PROVIDER)
        }.getOrNull()
    }

    private companion object {
        const val REFRESH_MS = 30 * 60_000L
    }
}
