package io.github.andy250406.g2infohud

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.os.IBinder
import android.os.Build
import android.os.SystemClock
import android.health.connect.HealthConnectException
import androidx.health.connect.client.HealthConnectClient
import java.time.Clock
import java.time.Instant
import java.time.LocalDateTime
import java.time.LocalDate
import java.util.UUID
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import org.json.JSONArray
import org.json.JSONObject

class StepService : Service() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val refresh = Channel<Unit>(Channel.CONFLATED)
    private var server: StepServer? = null
    @Volatile private var hudLastSeen: Long? = null
    @Volatile private var samsungPulse: SamsungReading? = null
    @Volatile private var nowPlaying: NowPlaying? = null

    private fun hudConnected(now: Long) = hudLastSeen?.let { now - it < 5_000L } == true

    private fun hudSnapshot(): String {
        val now = SystemClock.elapsedRealtime()
        val wasConnected = hudConnected(now)
        hudLastSeen = now
        if (!wasConnected) refresh.trySend(Unit)
        val samsung = usesSamsung(this)
        val steps = snapshot.takeIf { enabled(this) && it.samsung == samsung }
            ?: Snapshot(if (enabled(this)) State.CONNECTING else State.STOPPED, samsung = samsung)
        val currentTime = System.currentTimeMillis()
        val hours = WeatherSync.hudHours(this, currentTime)
        val pulse = samsungPulse.takeIf { samsung && enabled(this) && pulseEnabled(this) }
        return steps.json(nowPlaying)
            .put("heartRate", pulse?.let {
                JSONObject().put("bpm", it.bpm).put("measuredAt", it.measuredAt)
            } ?: JSONObject.NULL)
            .put("weatherEnabled", WeatherSync.enabled(this))
            .put("weather", activeWeatherHour(hours, currentTime)?.json() ?: JSONObject.NULL)
            .put("forecast", JSONArray(hours.map { it.json() }))
            .toString()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        prepareSamsungRuntimeUpgrade(this)
        if (intent?.action == STOP) {
            setEnabled(this, false)
        }
        if (!enabled(this) && !WeatherSync.enabled(this)) {
            stopSelf()
            return START_NOT_STICKY
        }
        startForeground(1, notification())
        if (running) {
            if (!enabled(this)) snapshot = Snapshot(State.STOPPED)
            else if (snapshot.state == State.STOPPED) snapshot = Snapshot(State.CONNECTING)
            refresh.trySend(Unit)
            return START_STICKY
        }

        snapshot = Snapshot(if (enabled(this)) State.CONNECTING else State.STOPPED)
        running = true
        server = StepServer(pairingCode(this), ::hudSnapshot, {
            mainExecutor.execute {
                snapshot = Snapshot(State.PORT_ERROR)
                stopSelf()
            }
        }).also(Thread::start)
        scope.launch { syncWhileEnabled() }
        if (SamsungHealth.included) scope.launch { syncPulse() }
        if (NowPlaying.supported) scope.launch {
            while (isActive) {
                nowPlaying = if (hudConnected(SystemClock.elapsedRealtime())) NowPlaying.read(this@StepService) else null
                delay(1_000L)
            }
        }
        return START_STICKY
    }

    private suspend fun syncWhileEnabled() {
        var lastRead: Long? = null
        var retryAt = 0L
        var failures = 0
        var previousSamsung = usesSamsung(this)
        while (scope.isActive) {
            val samsung = usesSamsung(this)
            if (samsung != previousSamsung) {
                previousSamsung = samsung
                lastRead = null
                retryAt = 0
                failures = 0
            }
            val now = SystemClock.elapsedRealtime()
            val connected = hudConnected(now)
            val faster = connected && when (snapshot.state) {
                State.OK, State.NO_DATA, State.CONNECTING -> true
                else -> false
            }
            val interval = if (faster) (if (samsung) 5_000L else 1_000L) else 15_000L
            if (enabled(this) && (connected || appVisible) && now >= retryAt && (lastRead?.let { now - it >= interval } != false)) {
                lastRead = now
                val reading = if (samsung) readSamsungSteps() else readHealthConnectSteps()
                if (usesSamsung(this) == samsung) snapshot = reading
                if (snapshot.state == State.RETRYING || snapshot.state == State.RATE_LIMITED) {
                    failures = (failures + 1).coerceAtMost(5)
                    val minimum = if (snapshot.state == State.RATE_LIMITED) 60_000L else 5_000L
                    retryAt = SystemClock.elapsedRealtime() + (minimum shl (failures - 1)).coerceAtMost(300_000L)
                } else {
                    failures = 0
                    retryAt = 0L
                }
            }
            val tick = if (connected) 1_000L else 15_000L
            val remaining = (tick - (SystemClock.elapsedRealtime() - now)).coerceAtLeast(1)
            if (withTimeoutOrNull(remaining) { refresh.receive() } != null) {
                if (retryAt == 0L && !faster) lastRead = null
            }
        }
    }

    private suspend fun readHealthConnectSteps(): Snapshot {
        if (HealthConnectClient.getSdkStatus(this) != HealthConnectClient.SDK_AVAILABLE) {
            return Snapshot(State.UNAVAILABLE)
        }
        return try {
            val result = withTimeoutOrNull(12_000L) {
                val client = HealthConnectClient.getOrCreate(this@StepService)
                val grants = client.permissionController.getGrantedPermissions()
                if (HealthSteps.readSteps !in grants) {
                    return@withTimeoutOrNull Snapshot(State.PERMISSION_REQUIRED)
                }
                val canReadInBackground = HealthSteps.supportsBackground(client) && HealthSteps.readInBackground in grants
                if (!appVisible && !canReadInBackground) {
                    return@withTimeoutOrNull snapshot.takeUnless { it.samsung }?.copy(state = State.FOREGROUND_REQUIRED) ?: Snapshot(State.FOREGROUND_REQUIRED)
                }
                val (day, count) = HealthSteps.readToday(client, Clock.systemDefaultZone())
                Snapshot(if (count != null) State.OK else State.NO_DATA, day, count, System.currentTimeMillis())
            }
            result ?: healthRetry(State.RETRYING)
        } catch (error: CancellationException) {
            throw error
        } catch (error: SecurityException) {
            Snapshot(State.PERMISSION_REQUIRED)
        } catch (error: Exception) {
            val rateLimited = Build.VERSION.SDK_INT >= 34 &&
                ((error.cause ?: error) as? HealthConnectException)?.errorCode == HealthConnectException.ERROR_RATE_LIMIT_EXCEEDED
            healthRetry(if (rateLimited) State.RATE_LIMITED else State.RETRYING)
        }
    }

    private fun healthRetry(state: State) = snapshot.takeUnless { it.samsung }?.copy(state = state) ?: Snapshot(state)

    private suspend fun readSamsungSteps(): Snapshot {
        if (!SamsungHealth.included) return Snapshot(State.UNAVAILABLE, samsung = true)
        return try {
            withTimeoutOrNull(8_000L) {
                if (!SamsungHealth.hasAccess(this@StepService, pulse = false)) {
                    return@withTimeoutOrNull Snapshot(State.PERMISSION_REQUIRED, samsung = true)
                }
                val end = LocalDateTime.now()
                val day = end.toLocalDate()
                val count = SamsungHealth.readSteps(this@StepService, day.atStartOfDay(), end)
                Snapshot(if (count != null) State.OK else State.NO_DATA, day, count,
                    System.currentTimeMillis(), samsung = true)
            } ?: Snapshot(State.RETRYING, samsung = true,
                samsungProblem = SamsungProblem(R.string.samsung_timeout))
        } catch (error: CancellationException) {
            throw error
        } catch (error: Exception) {
            Snapshot(State.RETRYING, samsung = true,
                samsungProblem = SamsungHealth.problem(error))
        }
    }

    private suspend fun syncPulse() {
        while (scope.isActive) {
            samsungPulse = if (usesSamsung(this) && pulseEnabled(this) && enabled(this)
                && hudConnected(SystemClock.elapsedRealtime())) {
                try {
                    withTimeoutOrNull(4_000L) {
                        if (SamsungHealth.hasAccess(this@StepService, pulse = true)) {
                            SamsungHealth.readPulse(this@StepService, Instant.now())
                        } else null
                    }
                } catch (error: CancellationException) {
                    throw error
                } catch (_: Exception) {
                    null
                }
            } else null
            delay(5_000L)
        }
    }

    private fun notification(): Notification {
        val ui = AppLanguage.localized(this)
        val manager = getSystemService(NotificationManager::class.java)
        manager.createNotificationChannel(NotificationChannel(CHANNEL, ui.getString(R.string.sync_title), NotificationManager.IMPORTANCE_LOW))
        val flags = PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        val open = PendingIntent.getActivity(this, 1, Intent(this, MainActivity::class.java), flags)
        val stop = PendingIntent.getService(this, 2, Intent(this, StepService::class.java).setAction(STOP), flags)
        return Notification.Builder(this, CHANNEL)
            .setSmallIcon(android.R.drawable.ic_popup_sync)
            .setContentTitle("G2 Info HUD")
            .setContentText(ui.getString(if (enabled(this)) R.string.notify_steps else R.string.notify_weather))
            .setContentIntent(open)
            .apply {
                if (enabled(this@StepService)) {
                    addAction(Notification.Action.Builder(null, ui.getString(if (usesSamsung(this@StepService)) R.string.samsung_stop else R.string.stop_health), stop).build())
                }
            }
            .setOngoing(true)
            .build()
    }

    override fun onDestroy() {
        scope.cancel()
        server?.close()
        running = false
        if (snapshot.state != State.PORT_ERROR) snapshot = Snapshot(State.STOPPED)
        stopForeground(STOP_FOREGROUND_REMOVE)
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    internal enum class State(val value: String, val label: Int) {
        STOPPED("stopped", R.string.health_stopped),
        CONNECTING("connecting", R.string.health_connecting),
        UNAVAILABLE("unavailable", R.string.health_unavailable),
        PERMISSION_REQUIRED("permission_required", R.string.health_permission_required),
        FOREGROUND_REQUIRED("foreground_required", R.string.health_foreground_required),
        RETRYING("retrying", R.string.health_retrying),
        RATE_LIMITED("rate_limited", R.string.health_rate_limited),
        NO_DATA("no_data", R.string.health_no_data),
        OK("ok", R.string.health_ok),
        PORT_ERROR("port_error", R.string.health_port_error),
    }

    internal data class Snapshot(
        val state: State,
        val day: LocalDate = LocalDate.now(),
        val count: Long? = null,
        val updatedAt: Long? = null,
        val samsung: Boolean = false,
        val samsungProblem: SamsungProblem? = null,
    ) {
        fun json(track: NowPlaying?): JSONObject {
            val today = LocalDate.now()
            val currentDay = day == today
            return JSONObject()
                .put("source", if (samsung) "samsung-health" else "health-connect")
                .put("status", if (currentDay) state.value else State.CONNECTING.value)
                .put("day", today.toString())
                .put("count", count?.takeIf { currentDay } ?: JSONObject.NULL)
                .put("updatedAt", updatedAt?.takeIf { currentDay } ?: JSONObject.NULL)
                .put("media", track?.json() ?: JSONObject.NULL)
        }
    }

    companion object {
        private const val CHANNEL = "health-step-sync"
        private const val STOP = "io.github.andy250406.g2infohud.STOP"
        @Volatile internal var running = false
            private set
        @Volatile internal var appVisible = false
        @Volatile internal var snapshot = Snapshot(State.STOPPED)
            private set

        private fun preferences(context: Context) = context.getSharedPreferences("hud", Context.MODE_PRIVATE)

        internal fun enabled(context: Context) = preferences(context).getBoolean("health_sync", false)

        internal fun setEnabled(context: Context, enabled: Boolean) {
            preferences(context).edit().putBoolean("health_sync", enabled).apply()
        }

        @Synchronized
        internal fun prepareSamsungRuntimeUpgrade(context: Context) {
            val prefs = preferences(context)
            if (prefs.getBoolean("samsung_parcelize_runtime_ready", false)) return

            // Let users restart Samsung sync explicitly after upgrading from a crashing build.
            prefs.edit().apply {
                if (usesSamsung(context)) putBoolean("health_sync", false)
                putBoolean("samsung_parcelize_runtime_ready", true)
            }.apply()
        }

        internal fun usesSamsung(context: Context) = preferences(context).getBoolean("samsung_steps", false)

        internal fun setSource(context: Context, samsung: Boolean) {
            snapshot = Snapshot(State.STOPPED, samsung = samsung)
            preferences(context).edit().putBoolean("samsung_steps", samsung).putBoolean("health_sync", false).apply()
        }

        internal fun pulseEnabled(context: Context) = preferences(context).getBoolean("samsung_pulse", false)

        internal fun setPulseEnabled(context: Context, enabled: Boolean) {
            preferences(context).edit().putBoolean("samsung_pulse", enabled).apply()
        }

        @Synchronized internal fun pairingCode(context: Context): String {
            val store = preferences(context)
            store.getString("pairing", null)?.let { return it }
            return UUID.randomUUID().toString().replace("-", "").also {
                store.edit().putString("pairing", it).apply()
            }
        }

        internal fun clearLegacyCounter(context: Context) {
            val store = preferences(context)
            if (store.contains("raw") || store.contains("count")) {
                store.edit().remove("raw").remove("boot").remove("count").remove("day").apply()
            }
        }
    }
}
