package io.github.andy250406.g2infohud

import android.content.Context
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.view.Gravity
import android.view.View
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView
import java.text.NumberFormat
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import kotlin.math.roundToInt

internal class Dashboard(context: Context) : LinearLayout(context) {
    private val ink = Color.rgb(21, 49, 41)
    private val muted = Color.rgb(69, 96, 86)
    private val teal = Color.rgb(13, 98, 75)
    private val mint = Color.rgb(221, 243, 234)
    private val locale = resources.configuration.locales[0]
    private val number = NumberFormat.getIntegerInstance(locale)
    private val millimeters = NumberFormat.getNumberInstance(locale).apply {
        minimumFractionDigits = 1
        maximumFractionDigits = 1
    }
    private val timestamp = DateTimeFormatter.ofPattern("MM/dd HH:mm", locale)
    private val time = DateTimeFormatter.ofPattern("HH:mm", locale)

    private fun dp(value: Int) = (value * resources.displayMetrics.density).roundToInt()
    private fun surface(fill: Int) = GradientDrawable().apply {
        cornerRadius = dp(18).toFloat()
        setColor(fill)
    }

    private fun LinearLayout.label(size: Float = 14f, color: Int = muted, bold: Boolean = false) =
        TextView(context).also {
            it.textSize = size
            it.setTextColor(color)
            if (bold) it.setTypeface(null, Typeface.BOLD)
            it.setPadding(0, dp(3), 0, dp(3))
            addView(it)
        }

    private fun LinearLayout.action(primary: Boolean = false) = Button(context).also {
        it.isAllCaps = false
        it.textSize = 15f
        it.setTextColor(if (primary) Color.WHITE else teal)
        it.backgroundTintList = android.content.res.ColorStateList.valueOf(if (primary) teal else mint)
        it.minimumHeight = dp(50)
        addView(it, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT))
    }

    private fun section(title: Int, help: Int? = null) = LinearLayout(context).apply {
        orientation = VERTICAL
        setPadding(dp(16), dp(12), dp(16), dp(14))
        background = surface(Color.WHITE)
        this@Dashboard.addView(this, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT).apply {
            topMargin = dp(12)
        })
        label(17f, ink, true).setText(title)
        if (help != null) label().setText(help)
    }

    init {
        orientation = VERTICAL
        setBackgroundColor(Color.rgb(241, 246, 243))
    }

    private val header = LinearLayout(context).apply {
        gravity = Gravity.CENTER_VERTICAL
        this@Dashboard.addView(this)
        label(23f, ink, true).apply {
            text = if (NowPlaying.supported) "G2 Info HUD" else "G2 Info HUD Basic"
            layoutParams = LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f)
        }
    }
    val language = header.action().apply {
        setText(R.string.language_button)
        layoutParams = LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT)
    }

    private val status = section(R.string.sync_title)
    private val health = status.label(15f, teal, true)
    private val steps = status.label(24f, ink, true)
    val stepSource = status.action()
    val healthToggle = status.action(true)
    val samsungPulse = status.action()
    private val weather = status.label(15f, teal, true).apply { setPadding(0, dp(12), 0, dp(3)) }
    private val place = status.label()
    private val updated = status.label()
    private val hourly = status.label(14f, ink, true).apply { setText(R.string.weather_hourly) }
    private val rows = List(6) {
        val row = LinearLayout(context)
        status.addView(row, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT))
        val columns = listOf(1.05f, 1.6f, 1f, 1f, 1.4f).mapIndexed { index, weight ->
            row.label(14f, ink, index == 2).apply {
                layoutParams = LayoutParams(0, LayoutParams.WRAP_CONTENT, weight)
                if (index >= 2) gravity = Gravity.END
            }
        }
        row to columns
    }

    val healthSettings = section(R.string.health_title, R.string.health_info).action().apply {
        setText(R.string.health_settings)
    }
    val weatherToggle = section(R.string.weather_title, R.string.weather_info).action()
    val mediaAccess = if (NowPlaying.supported) section(R.string.music_title, R.string.music_info).action() else null
    val copyCode = section(R.string.pair_title, R.string.pair_info).action(true).apply { setText(R.string.pair_copy) }

    fun applyInsets(left: Int, top: Int, right: Int, bottom: Int) {
        setPadding(dp(16) + left, dp(12) + top, dp(16) + right, dp(24) + bottom)
    }

    private fun TextView.display(value: String) {
        if (text.toString() != value) text = value
        visibility = if (value.isBlank()) View.GONE else View.VISIBLE
    }

    fun update(enabled: Boolean, result: StepService.Snapshot, notice: Int?, samsungProblem: SamsungProblem?, now: Long) {
        val zone = ZoneId.systemDefault()
        val today = Instant.ofEpochMilli(now).atZone(zone).toLocalDate()
        val count = result.count?.takeIf { result.day == today }
        val samsung = StepService.usesSamsung(context)
        val statusLabel = if (samsung) when (result.state) {
            StepService.State.OK -> R.string.samsung_connected
            StepService.State.STOPPED -> R.string.samsung_stopped
            StepService.State.CONNECTING -> R.string.samsung_connect
            StepService.State.NO_DATA -> R.string.samsung_no_steps
            StepService.State.UNAVAILABLE -> R.string.samsung_sdk_missing
            StepService.State.PERMISSION_REQUIRED -> R.string.samsung_permission
            else -> R.string.samsung_error
        } else result.state.label
        val issue = if (samsung) samsungProblem ?: result.samsungProblem else null
        health.display(issue?.text(context) ?: context.getString(notice ?: statusLabel))
        stepSource.display(context.getString(R.string.step_source_value, if (samsung) "Samsung Health" else "Health Connect"))
        samsungPulse.display(if (samsung && enabled) context.getString(
            if (StepService.pulseEnabled(context)) R.string.samsung_pulse_off else R.string.samsung_pulse_on
        ) else "")
        steps.display(context.getString(R.string.steps_today, count?.let { number.format(it) } ?: "—"))
        healthToggle.display(context.getString(when {
            samsung && enabled -> R.string.samsung_stop
            samsung -> R.string.samsung_connect
            enabled -> R.string.stop_health
            else -> R.string.connect_health
        }))
        val data = WeatherSync.dashboard(context, now)
        weather.display(context.getString(data.status))
        place.display(data.place?.let { context.getString(R.string.weather_place, it) }.orEmpty())
        updated.display(if (data.updated > 0) context.getString(R.string.weather_time,
            timestamp.format(Instant.ofEpochMilli(data.updated).atZone(zone))) else "")
        hourly.visibility = if (data.forecast.isEmpty()) View.GONE else View.VISIBLE
        val current = activeWeatherHour(data.forecast, now)
        rows.forEachIndexed { index, (row, columns) ->
            val hour = data.forecast.getOrNull(index)
            row.visibility = if (hour == null) View.GONE else View.VISIBLE
            if (hour == null) return@forEachIndexed
            val active = hour == current
            row.setBackgroundColor(if (active) mint else Color.TRANSPARENT)
            columns[0].display(if (active) context.getString(R.string.weather_now)
                else time.format(Instant.ofEpochMilli(hour.startsAt).atZone(zone)))
            columns[1].display(weatherName(hour.code)?.let { context.getString(it) } ?: "—")
            columns[2].display("${hour.temperature.roundToInt()}°C")
            columns[3].display(hour.probability?.let { "$it%" } ?: "—")
            columns[4].display(hour.precipitation?.let { "${millimeters.format(it)} mm" } ?: "—")
        }
        weatherToggle.display(context.getString(if (WeatherSync.enabled(context)) R.string.weather_disable else R.string.weather_enable))
    }
}

internal fun weatherName(code: Int): Int? = when (code) {
    0 -> R.string.sun
    1, 2 -> R.string.partly_cloudy
    3 -> R.string.cloud
    45, 48 -> R.string.fog
    51, 53, 55, 56, 57, 61, 63, 65, 66, 67, 80, 81, 82 -> R.string.rain
    71, 73, 75, 77, 85, 86 -> R.string.snow
    95, 96, 99 -> R.string.storm
    else -> null
}
