package io.github.andy250406.g2infohud

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import androidx.work.Constraints
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import java.util.UUID
import java.util.concurrent.TimeUnit
import org.json.JSONArray
import org.json.JSONObject

internal object WeatherSync {
    private const val JOB = "hud-weather"
    private const val SESSION = "session"
    private const val FORECAST = "forecast"
    private var loadedForecast: String? = null
    private var hours = emptyList<WeatherHour>()

    private fun preferences(context: Context) = context.getSharedPreferences(JOB, Context.MODE_PRIVATE)

    fun hasForegroundLocation(context: Context) =
        context.checkSelfPermission(Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED

    fun hasBackgroundLocation(context: Context) = hasForegroundLocation(context) &&
        context.checkSelfPermission(Manifest.permission.ACCESS_BACKGROUND_LOCATION) == PackageManager.PERMISSION_GRANTED

    fun session(context: Context): String? = preferences(context).getString(SESSION, null)
    fun enabled(context: Context): Boolean = session(context) != null

    @Synchronized fun enable(context: Context) {
        if (enabled(context)) return
        preferences(context).edit().putString(SESSION, UUID.randomUUID().toString()).apply()
        val request = PeriodicWorkRequestBuilder<WeatherWorker>(30, TimeUnit.MINUTES)
            .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
            .build()
        WorkManager.getInstance(context).enqueueUniquePeriodicWork(JOB, ExistingPeriodicWorkPolicy.CANCEL_AND_REENQUEUE, request)
    }

    @Synchronized fun disable(context: Context) {
        preferences(context).edit().remove(SESSION).remove(FORECAST).apply()
        WorkManager.getInstance(context).cancelUniqueWork(JOB)
    }

    @Synchronized fun save(context: Context, expectedSession: String, forecast: List<WeatherHour>) {
        if (session(context) != expectedSession || !hasBackgroundLocation(context)) return
        val encoded = JSONArray()
        forecast.forEach { encoded.put(it.json()) }
        preferences(context).edit().putString(FORECAST, encoded.toString()).apply()
    }

    @Synchronized fun current(context: Context, now: Long = System.currentTimeMillis()): WeatherHour? {
        if (!enabled(context) || !hasBackgroundLocation(context)) return null
        val raw = preferences(context).getString(FORECAST, null)
        if (raw != loadedForecast) {
            loadedForecast = raw
            hours = try {
                val data = JSONArray(raw ?: "[]")
                (0 until data.length()).map { index ->
                    val row = data.getJSONObject(index)
                    WeatherHour(row.getLong("validUntil") - HOUR_MS, row.getDouble("temperature"), row.getInt("code"))
                }
            } catch (_: org.json.JSONException) {
                emptyList()
            }
        }
        return activeWeatherHour(hours, now)
    }
}

internal fun activeWeatherHour(hours: List<WeatherHour>, now: Long): WeatherHour? =
    hours.lastOrNull { now >= it.startsAt && now < it.startsAt + HOUR_MS }

private const val HOUR_MS = 3_600_000L

internal data class WeatherHour(val startsAt: Long, val temperature: Double, val code: Int) {
    fun json(): JSONObject = JSONObject()
        .put("temperature", temperature)
        .put("code", code)
        .put("validUntil", startsAt + HOUR_MS)
}
