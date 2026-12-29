package io.github.andy250406.g2infohud

import android.Manifest
import android.app.AlertDialog
import android.content.ActivityNotFoundException
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.PersistableBundle
import android.provider.Settings
import android.view.WindowInsets
import android.widget.ScrollView
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.result.contract.ActivityResultContracts
import androidx.health.connect.client.HealthConnectClient
import androidx.health.connect.client.PermissionController
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    private val handler = Handler(Looper.getMainLooper())
    private lateinit var dashboard: Dashboard
    private var notice: Int? = null
    private var samsungProblem: SamsungProblem? = null
    private var samsungRequestInProgress = false

    override fun attachBaseContext(base: Context) = super.attachBaseContext(AppLanguage.localized(base))

    private val permissionRequest = registerForActivityResult(
        PermissionController.createRequestPermissionResultContract(),
    ) { granted ->
        if (HealthSteps.readSteps in granted) {
            StepService.setEnabled(this, true)
            notice = null
            connectService()
        } else {
            notice = R.string.health_permission_required
        }
    }

    private val weatherSettings = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) {
        if (WeatherSync.hasBackgroundLocation(this)) enableWeather()
    }

    private val backgroundLocation = registerForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) enableWeather()
    }

    private val foregroundLocation = registerForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) requestWeatherAccess()
    }

    private fun render() {
        val enabled = StepService.enabled(this)
        val result = when {
            StepService.snapshot.state == StepService.State.PORT_ERROR -> StepService.snapshot
            !enabled -> StepService.Snapshot(StepService.State.STOPPED)
            StepService.snapshot.state == StepService.State.STOPPED -> StepService.Snapshot(StepService.State.CONNECTING)
            else -> StepService.snapshot
        }
        dashboard.update(enabled, result, notice, samsungProblem, System.currentTimeMillis())
    }

    private val updateStatus = object : Runnable {
        override fun run() {
            render()
            handler.postDelayed(this, 1_000L)
        }
    }

    override fun onCreate(state: Bundle?) {
        super.onCreate(state)
        StepService.prepareSamsungRuntimeUpgrade(this)
        StepService.clearLegacyCounter(this)
        dashboard = Dashboard(this)
        dashboard.applyInsets(0, 0, 0, 0)
        val root = ScrollView(this)
        root.addView(dashboard)
        if (Build.VERSION.SDK_INT >= 30) {
            root.setOnApplyWindowInsetsListener { _, insets ->
                val bars = insets.getInsets(WindowInsets.Type.systemBars() or WindowInsets.Type.displayCutout())
                dashboard.applyInsets(bars.left, bars.top, bars.right, bars.bottom)
                insets
            }
        } else root.fitsSystemWindows = true
        setContentView(root)

        dashboard.language.setOnClickListener { chooseLanguage() }
        dashboard.healthToggle.setOnClickListener {
            notice = null
            if (samsungRequestInProgress) return@setOnClickListener
            samsungProblem = null
            if (StepService.enabled(this)) {
                StepService.setEnabled(this, false)
                if (WeatherSync.enabled(this)) connectService() else stopService(Intent(this, StepService::class.java))
            } else if (StepService.usesSamsung(this)) requestSamsungAccess(pulse = false)
            else requestAccess()
            render()
        }
        dashboard.stepSource.setOnClickListener {
            if (samsungRequestInProgress) return@setOnClickListener
            val previous = if (StepService.usesSamsung(this)) 1 else 0
            AlertDialog.Builder(this).setTitle(R.string.step_source)
                .setSingleChoiceItems(arrayOf("Health Connect", "Samsung Health"), previous) { dialog, selected ->
                    dialog.dismiss()
                    if (selected == previous) return@setSingleChoiceItems
                    notice = null
                    samsungProblem = null
                    StepService.setSource(this, samsung = selected == 1)
                    if (!WeatherSync.enabled(this)) stopService(Intent(this, StepService::class.java))
                    render()
                }.show()
        }
        dashboard.samsungPulse.setOnClickListener {
            if (samsungRequestInProgress) return@setOnClickListener
            if (StepService.pulseEnabled(this)) {
                StepService.setPulseEnabled(this, false)
                render()
            } else requestSamsungAccess(pulse = true)
        }
        dashboard.healthSettings.setOnClickListener {
            notice = null
            openSettings()
        }
        dashboard.copyCode.setOnClickListener { copyPairingCode() }
        dashboard.mediaAccess?.setOnClickListener { startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)) }
        dashboard.weatherToggle.setOnClickListener {
            if (WeatherSync.enabled(this)) {
                WeatherSync.disable(this)
                if (!StepService.enabled(this)) stopService(Intent(this, StepService::class.java))
                render()
            } else requestWeatherAccess()
        }
    }

    private fun chooseLanguage() {
        val labels = arrayOf(getString(R.string.automatic), "한국어", "English", "日本語")
        val selected = AppLanguage.choices.indexOf(AppLanguage.choice(this))
        AlertDialog.Builder(this).setTitle(R.string.language_button)
            .setSingleChoiceItems(labels, selected) { dialog, index ->
                dialog.dismiss()
                if (selected != index) {
                    AppLanguage.save(this, AppLanguage.choices[index])
                    recreate()
                }
            }.show()
    }

    override fun onResume() {
        super.onResume()
        StepService.appVisible = true
        dashboard.mediaAccess?.setText(if (NowPlaying.hasAccess(this)) R.string.music_manage else R.string.music_enable)
        handler.post(updateStatus)
        if (StepService.enabled(this) || WeatherSync.enabled(this)) connectService()
    }

    override fun onPause() {
        StepService.appVisible = false
        handler.removeCallbacks(updateStatus)
        super.onPause()
    }

    private fun requestWeatherAccess() {
        when {
            WeatherSync.hasBackgroundLocation(this) -> enableWeather()
            !WeatherSync.hasForegroundLocation(this) ->
                foregroundLocation.launch(Manifest.permission.ACCESS_COARSE_LOCATION)
            Build.VERSION.SDK_INT == 29 ->
                backgroundLocation.launch(Manifest.permission.ACCESS_BACKGROUND_LOCATION)
            else -> AlertDialog.Builder(this)
                .setTitle(R.string.background_title)
                .setMessage(R.string.background_info)
                .setNegativeButton(R.string.cancel, null)
                .setPositiveButton(R.string.open_settings) { _, _ ->
                    weatherSettings.launch(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", packageName, null)))
                }
                .show()
        }
    }

    private fun enableWeather() {
        if (!WeatherSync.hasBackgroundLocation(this)) return
        WeatherSync.enable(this)
        render()
        connectService()
    }

    private fun connectService() {
        if (!lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)) return
        try {
            startForegroundService(Intent(this, StepService::class.java))
        } catch (_: IllegalStateException) {
            notice = R.string.service_error
        }
    }

    private fun requestSamsungAccess(pulse: Boolean) {
        notice = null
        samsungProblem = null
        if (!SamsungHealth.included) {
            notice = R.string.samsung_sdk_missing
            render()
            return
        }
        samsungRequestInProgress = true
        lifecycleScope.launch {
            try {
                if (SamsungHealth.hasAccess(this@MainActivity, pulse) ||
                    SamsungHealth.requestAccess(this@MainActivity, pulse)) {
                    notice = null
                    if (pulse) StepService.setPulseEnabled(this@MainActivity, true)
                    else StepService.setEnabled(this@MainActivity, true)
                    connectService()
                } else {
                    notice = R.string.samsung_permission
                }
            } catch (error: CancellationException) {
                throw error
            } catch (error: Exception) {
                samsungProblem = SamsungHealth.problem(error)
                try {
                    SamsungHealth.resolve(this@MainActivity, error)
                } catch (_: Exception) {
                    // Keep the SDK error visible if Samsung's recovery screen cannot open.
                }
            } finally {
                samsungRequestInProgress = false
                render()
            }
        }
    }

    private fun requestAccess() {
        notice = null
        lifecycleScope.launch {
            try {
                when (HealthConnectClient.getSdkStatus(this@MainActivity)) {
                    HealthConnectClient.SDK_UNAVAILABLE_PROVIDER_UPDATE_REQUIRED -> {
                        notice = R.string.health_update
                        openSettings()
                    }
                    HealthConnectClient.SDK_AVAILABLE -> {
                        val client = HealthConnectClient.getOrCreate(this@MainActivity)
                        val permissions = buildSet {
                            add(HealthSteps.readSteps)
                            if (HealthSteps.supportsBackground(client)) add(HealthSteps.readInBackground)
                        }
                        if (client.permissionController.getGrantedPermissions().containsAll(permissions)) {
                            StepService.setEnabled(this@MainActivity, true)
                            connectService()
                        } else if (lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) {
                            permissionRequest.launch(permissions)
                        }
                    }
                    else -> notice = R.string.health_unavailable
                }
            } catch (error: CancellationException) {
                throw error
            } catch (error: Exception) {
                notice = R.string.health_error
            }
        }
    }

    private fun openSettings() {
        try {
            startActivity(Intent(HealthConnectClient.ACTION_HEALTH_CONNECT_SETTINGS))
        } catch (_: ActivityNotFoundException) {
            val url = "https://play.google.com/store/apps/details?id=com.google.android.apps.healthdata"
            try {
                startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
            } catch (_: ActivityNotFoundException) {
                notice = R.string.health_update
            }
        }
    }

    private fun copyPairingCode() {
        val clip = ClipData.newPlainText(getString(R.string.pair_title), StepService.pairingCode(this))
        if (Build.VERSION.SDK_INT >= 33) {
            clip.description.extras = PersistableBundle().apply {
                putBoolean("android.content.extra.IS_SENSITIVE", true)
            }
        }
        getSystemService(ClipboardManager::class.java).setPrimaryClip(clip)
        Toast.makeText(this, R.string.pair_copied, Toast.LENGTH_SHORT).show()
    }
}
