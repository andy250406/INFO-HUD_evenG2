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
    @Volatile private var nowPlaying: NowPlaying? = null

    private fun hudConnected(now: Long) = hudLastSeen?.let { now - it < 5_000L } == true

    private fun hudSnapshot(): String {
        val now = SystemClock.elapsedRealtime()
        val wasConnected = hudConnected(now)
        hudLastSeen = now
        if (!wasConnected) refresh.trySend(Unit)
        val steps = if (enabled(this)) snapshot else Snapshot(State.STOPPED)
        val currentTime = System.currentTimeMillis()
        val hours = WeatherSync.hudHours(this, currentTime)
        return steps.json(nowPlaying)
            .put("weatherEnabled", WeatherSync.enabled(this))
            .put("weather", activeWeatherHour(hours, currentTime)?.json() ?: JSONObject.NULL)
            .put("forecast", JSONArray(hours.map { it.json() }))
            .toString()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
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
        while (scope.isActive) {
            val now = SystemClock.elapsedRealtime()
            val connected = hudConnected(now)
            val faster = connected && when (snapshot.state) {
                State.OK, State.NO_DATA, State.CONNECTING -> true
                else -> false
            }
            val interval = if (faster) 1_000L else 15_000L
            if (enabled(this) && (connected || appVisible) && now >= retryAt && (lastRead?.let { now - it >= interval } != false)) {
                lastRead = now
                syncOnce()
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

    private suspend fun syncOnce() {
        if (HealthConnectClient.getSdkStatus(this) != HealthConnectClient.SDK_AVAILABLE) {
            snapshot = Snapshot(State.UNAVAILABLE)
            return
        }
        try {
            val result = withTimeoutOrNull(12_000L) {
                val client = HealthConnectClient.getOrCreate(this@StepService)
                val grants = client.permissionController.getGrantedPermissions()
                if (HealthSteps.readSteps !in grants) {
                    return@withTimeoutOrNull Snapshot(State.PERMISSION_REQUIRED)
                }
                val canReadInBackground = HealthSteps.supportsBackground(client) && HealthSteps.readInBackground in grants
                if (!appVisible && !canReadInBackground) {
                    return@withTimeoutOrNull snapshot.copy(state = State.FOREGROUND_REQUIRED)
                }
                val (day, count) = HealthSteps.readToday(client, Clock.systemDefaultZone())
                Snapshot(if (count != null) State.OK else State.NO_DATA, day, count, System.currentTimeMillis())
            }
            snapshot = result ?: snapshot.copy(state = State.RETRYING)
        } catch (error: CancellationException) {
            throw error
        } catch (error: SecurityException) {
            snapshot = Snapshot(State.PERMISSION_REQUIRED)
        } catch (error: Exception) {
            val rateLimited = Build.VERSION.SDK_INT >= 34 &&
                ((error.cause ?: error) as? HealthConnectException)?.errorCode == HealthConnectException.ERROR_RATE_LIMIT_EXCEEDED
            snapshot = snapshot.copy(state = if (rateLimited) State.RATE_LIMITED else State.RETRYING)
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
                    addAction(Notification.Action.Builder(null, ui.getString(R.string.stop_health), stop).build())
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
    ) {
        fun json(track: NowPlaying?): JSONObject {
            val today = LocalDate.now()
            val currentDay = day == today
            return JSONObject()
                .put("source", "health-connect")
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
