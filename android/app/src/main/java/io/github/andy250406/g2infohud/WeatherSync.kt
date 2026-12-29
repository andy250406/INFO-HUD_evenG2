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
    private const val PLACE = "place"
    private const val PLACE_LANGUAGE = "place-language"
    private const val GRID = "grid"
    private const val UPDATED = "updated"
    private const val FAILED = "failed"
    @Volatile var refreshingSession: String? = null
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
        preferences(context).edit().clear().apply()
        loadedForecast = null
        hours = emptyList()
        WorkManager.getInstance(context).cancelUniqueWork(JOB)
    }

    fun cachedPlace(context: Context, grid: String, language: String): String? {
        val store = preferences(context)
        return store.getString(PLACE, null)?.takeIf {
            store.getString(GRID, null) == grid && store.getString(PLACE_LANGUAGE, null) == language
        }
    }

    @Synchronized fun failed(context: Context, expectedSession: String) {
        if (session(context) == expectedSession) preferences(context).edit().putBoolean(FAILED, true).apply()
    }

    @Synchronized fun save(
        context: Context, expectedSession: String, forecast: List<WeatherHour>, grid: String, place: String?, language: String,
    ) {
        if (session(context) != expectedSession || !hasBackgroundLocation(context)) return
        val encoded = JSONArray()
        forecast.forEach { encoded.put(it.json()) }
        preferences(context).edit().putString(FORECAST, encoded.toString())
            .putString(GRID, grid).putString(PLACE, place).putString(PLACE_LANGUAGE, language)
            .putLong(UPDATED, System.currentTimeMillis()).putBoolean(FAILED, false).apply()
    }

    data class Dashboard(
        val status: Int, val place: String? = null, val updated: Long = 0,
        val forecast: List<WeatherHour> = emptyList(),
    )

    @Synchronized fun dashboard(context: Context, now: Long): Dashboard {
        val session = session(context) ?: return Dashboard(R.string.weather_off)
        if (!hasBackgroundLocation(context)) return Dashboard(R.string.weather_permission)
        val store = preferences(context)
        val forecast = forecast(context).filter { it.startsAt + HOUR_MS > now }
        val status = when {
            refreshingSession == session -> R.string.weather_updating
            store.getBoolean(FAILED, false) -> R.string.weather_failed
            activeWeatherHour(forecast, now) == null -> R.string.weather_waiting
            else -> R.string.weather_auto
        }
        return Dashboard(status, store.getString(PLACE, null) ?: store.getString(GRID, null),
            store.getLong(UPDATED, 0), forecast)
    }

    @Synchronized fun hudHours(context: Context, now: Long): List<WeatherHour> {
        if (!enabled(context) || !hasBackgroundLocation(context)) return emptyList()
        return forecast(context).filter { it.startsAt + HOUR_MS > now }.take(6)
    }

    private fun forecast(context: Context): List<WeatherHour> {
        val raw = preferences(context).getString(FORECAST, null)
        if (raw != loadedForecast) {
            loadedForecast = raw
            hours = try {
                val data = JSONArray(raw ?: "[]")
                (0 until data.length()).map { index ->
                    WeatherHour.fromCache(data.getJSONObject(index))
                }
            } catch (_: org.json.JSONException) {
                emptyList()
            }
        }
        return hours
    }
}

internal fun activeWeatherHour(hours: List<WeatherHour>, now: Long): WeatherHour? =
    hours.lastOrNull { now >= it.startsAt && now < it.startsAt + HOUR_MS }

private const val HOUR_MS = 3_600_000L

internal data class WeatherHour(
    val startsAt: Long, val temperature: Double, val code: Int,
    val precipitation: Double? = null, val probability: Int? = null,
) {
    companion object {
        fun fromCache(row: JSONObject) = WeatherHour(
            row.getLong("validUntil") - HOUR_MS, row.getDouble("temperature"), row.getInt("code"),
            (row.opt("precipitation") as? Number)?.toDouble()?.takeIf { it.isFinite() && it >= 0 },
            (row.opt("probability") as? Number)?.toInt()?.takeIf { it in 0..100 },
        )
    }

    fun json(): JSONObject = JSONObject()
        .put("temperature", temperature)
        .put("code", code)
        .put("validUntil", startsAt + HOUR_MS)
        .put("precipitation", precipitation ?: JSONObject.NULL)
        .put("probability", probability ?: JSONObject.NULL)
}
