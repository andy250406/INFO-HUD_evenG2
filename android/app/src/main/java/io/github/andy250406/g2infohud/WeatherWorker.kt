package io.github.andy250406.g2infohud

import android.content.Context
import android.location.Location
import android.location.Geocoder
import android.net.Uri
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.google.android.gms.location.CurrentLocationRequest
import com.google.android.gms.location.LocationServices
import com.google.android.gms.location.Priority
import com.google.android.gms.tasks.CancellationTokenSource
import java.net.HttpURLConnection
import java.net.URL
import java.util.Locale
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import kotlin.math.roundToInt
import org.json.JSONArray
import org.json.JSONObject

class WeatherWorker(context: Context, parameters: WorkerParameters) : CoroutineWorker(context, parameters) {
    override suspend fun doWork(): Result {
        val session = WeatherSync.session(applicationContext) ?: return Result.success()
        if (!WeatherSync.hasBackgroundLocation(applicationContext)) return Result.success()
        WeatherSync.refreshingSession = session
        try {
            val location = locate()
            if (WeatherSync.session(applicationContext) != session || !WeatherSync.hasBackgroundLocation(applicationContext)) {
                return Result.success()
            }
            if (location == null) {
                WeatherSync.failed(applicationContext, session)
                return Result.success()
            }
            val lat = String.format(Locale.ROOT, "%.2f", location.latitude)
            val lon = String.format(Locale.ROOT, "%.2f", location.longitude)
            val grid = "$lat, $lon"
            val forecast = withContext(Dispatchers.IO) { fetch(lat, lon) }
            if (forecast.isEmpty()) {
                WeatherSync.failed(applicationContext, session)
            } else {
                if (WeatherSync.session(applicationContext) != session) return Result.success()
                val locale = AppLanguage.locale(applicationContext)
                val place = WeatherSync.cachedPlace(applicationContext, grid, locale.language)
                    ?: withContext(Dispatchers.IO) { area(lat.toDouble(), lon.toDouble(), locale) }
                WeatherSync.save(applicationContext, session, forecast, grid, place, locale.language)
            }
        } catch (error: CancellationException) {
            throw error
        } catch (_: Exception) {
            WeatherSync.failed(applicationContext, session)
        } finally {
            if (WeatherSync.refreshingSession == session) WeatherSync.refreshingSession = null
        }
        return Result.success()
    }

    private suspend fun locate(): Location? {
        val request = CurrentLocationRequest.Builder()
            .setPriority(Priority.PRIORITY_BALANCED_POWER_ACCURACY)
            .setMaxUpdateAgeMillis(5 * 60_000L)
            .setDurationMillis(15_000L)
            .build()
        val cancellation = CancellationTokenSource()
        return try {
            LocationServices.getFusedLocationProviderClient(applicationContext)
                .getCurrentLocation(request, cancellation.token).await()
        } catch (_: SecurityException) {
            null
        } finally {
            cancellation.cancel()
        }
    }

    // Use the same rounded fix as the forecast. No extra location request or street address.
    @Suppress("DEPRECATION")
    private fun area(latitude: Double, longitude: Double, locale: Locale): String? {
        if (!Geocoder.isPresent() || !WeatherSync.hasBackgroundLocation(applicationContext)) return null
        return try {
            val address = Geocoder(applicationContext, locale)
                .getFromLocation(latitude, longitude, 1)?.firstOrNull() ?: return null
            listOfNotNull(address.adminArea, address.locality, address.subLocality)
                .distinct().joinToString(" ").ifBlank { null }
        } catch (_: Exception) {
            null // Show the rounded coordinates if a place name is unavailable.
        }
    }

    private fun fetch(latitude: String, longitude: String): List<WeatherHour> {
        val uri = Uri.parse("https://api.open-meteo.com/v1/forecast").buildUpon()
            .appendQueryParameter("latitude", latitude)
            .appendQueryParameter("longitude", longitude)
            .appendQueryParameter("hourly", "temperature_2m,weather_code,precipitation,precipitation_probability")
            // Rain totals and probabilities are stamped at the end of each hour.
            .appendQueryParameter("forecast_hours", "7")
            .appendQueryParameter("models", "jma_seamless,best_match")
            .appendQueryParameter("precipitation_unit", "mm")
            .appendQueryParameter("timeformat", "unixtime")
            .appendQueryParameter("temperature_unit", "celsius")
            .build()
        val connection = URL(uri.toString()).openConnection() as HttpURLConnection
        connection.connectTimeout = 8_000
        connection.readTimeout = 8_000
        return try {
            if (connection.responseCode != HttpURLConnection.HTTP_OK) return emptyList()
            connection.inputStream.bufferedReader().use { parseForecast(JSONObject(it.readText())) }
        } finally {
            connection.disconnect()
        }
    }
}

internal fun parseForecast(response: JSONObject): List<WeatherHour> {
    val hourly = response.getJSONObject("hourly")
    val times = hourly.getJSONArray("time")
    // Prefer JMA for the existing fields. Best Match also supplies ensemble probabilities.
    fun series(name: String) = listOfNotNull(
        hourly.optJSONArray("${name}_jma_seamless"),
        hourly.optJSONArray("${name}_best_match"),
        hourly.optJSONArray(name),
    ).filter { it.length() == times.length() }

    fun read(columns: List<JSONArray>, index: Int): Double? =
        columns.firstNotNullOfOrNull { (it.opt(index) as? Number)?.toDouble()?.takeIf(Double::isFinite) }

    val temperatures = series("temperature_2m")
    val codes = series("weather_code")
    val amounts = series("precipitation")
    val probabilities = series("precipitation_probability")
    return (0 until minOf(6, times.length())).mapNotNull { index ->
        val time = times.optLong(index)
        val temperature = read(temperatures, index) ?: return@mapNotNull null
        val code = read(codes, index)?.toInt() ?: return@mapNotNull null
        if (time <= 0 || code !in 0..99) return@mapNotNull null
        val end = index + 1
        val consecutive = times.optLong(end) == time + 3600L
        WeatherHour(
            time * 1_000L, temperature, code,
            read(amounts, end)?.takeIf { consecutive && it >= 0 },
            read(probabilities, end)?.takeIf { consecutive && it in 0.0..100.0 }?.roundToInt(),
        )
    }.sortedBy(WeatherHour::startsAt)
}
