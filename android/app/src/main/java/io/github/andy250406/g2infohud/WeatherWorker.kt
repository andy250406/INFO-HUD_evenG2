package io.github.andy250406.g2infohud

import android.content.Context
import android.location.Location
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
import org.json.JSONObject

class WeatherWorker(context: Context, parameters: WorkerParameters) : CoroutineWorker(context, parameters) {
    override suspend fun doWork(): Result {
        val session = WeatherSync.session(applicationContext) ?: return Result.success()
        if (!WeatherSync.hasBackgroundLocation(applicationContext)) return Result.success()
        try {
            val location = locate() ?: return Result.success()
            if (WeatherSync.session(applicationContext) != session) return Result.success()
            val forecast = withContext(Dispatchers.IO) { fetch(location) }
            if (forecast.isNotEmpty()) WeatherSync.save(applicationContext, session, forecast)
        } catch (error: CancellationException) {
            throw error
        } catch (_: Exception) {
            // Keep the existing forecast. Wait for the next periodic run instead of retrying immediately.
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

    private fun fetch(location: Location): List<WeatherHour> {
        val uri = Uri.parse("https://api.open-meteo.com/v1/forecast").buildUpon()
            .appendQueryParameter("latitude", String.format(Locale.ROOT, "%.2f", location.latitude))
            .appendQueryParameter("longitude", String.format(Locale.ROOT, "%.2f", location.longitude))
            .appendQueryParameter("hourly", "temperature_2m,weather_code")
            .appendQueryParameter("forecast_hours", "6")
            .appendQueryParameter("models", "jma_seamless")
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
    val temperatures = hourly.getJSONArray("temperature_2m")
    val codes = hourly.getJSONArray("weather_code")
    if (times.length() != temperatures.length() || times.length() != codes.length()) return emptyList()
    return (0 until times.length()).mapNotNull { index ->
        if (temperatures.isNull(index) || codes.isNull(index)) return@mapNotNull null
        val time = times.getLong(index)
        val temperature = temperatures.getDouble(index)
        val code = codes.getInt(index)
        if (time <= 0 || !temperature.isFinite() || code !in 0..99) return@mapNotNull null
        WeatherHour(time * 1_000L, temperature, code)
    }.sortedBy(WeatherHour::startsAt)
}
