package io.github.andy250406.g2infohud

import android.Manifest
import android.app.AlertDialog
import android.content.ActivityNotFoundException
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.PersistableBundle
import android.provider.Settings
import android.view.WindowInsets
import android.widget.Button
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.result.contract.ActivityResultContracts
import androidx.health.connect.client.HealthConnectClient
import androidx.health.connect.client.PermissionController
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import java.text.NumberFormat
import java.time.LocalDate
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    private val handler = Handler(Looper.getMainLooper())
    private lateinit var status: TextView
    private lateinit var disconnect: Button
    private lateinit var mediaAccess: Button
    private lateinit var weatherToggle: Button
    private var notice: String? = null

    private val permissionRequest = registerForActivityResult(
        PermissionController.createRequestPermissionResultContract(),
    ) { granted ->
        if (HealthSteps.readSteps in granted) {
            StepService.setEnabled(this, true)
            notice = null
            connectService()
        } else {
            notice = "Health Connect에서 걸음수 읽기를 허용하세요."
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

    private val updateStatus = object : Runnable {
        override fun run() {
            val result = if (StepService.enabled(this@MainActivity)) StepService.snapshot else StepService.Snapshot(StepService.State.STOPPED)
            val count = result.count?.takeIf { result.day == LocalDate.now() }
            val steps = count?.let { "\n오늘 걸음수 ${NumberFormat.getIntegerInstance().format(it)}" }.orEmpty()
            status.text = notice ?: (result.state.label + steps)
            disconnect.isEnabled = StepService.enabled(this@MainActivity)
            handler.postDelayed(this, 500)
        }
    }

    override fun onCreate(state: Bundle?) {
        super.onCreate(state)
        StepService.clearLegacyCounter(this)
        val padding = (24 * resources.displayMetrics.density).toInt()
        val root = ScrollView(this)
        val content = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(padding, padding, padding, padding)
        }
        root.addView(content)
        root.setOnApplyWindowInsetsListener { _, insets ->
            if (Build.VERSION.SDK_INT >= 30) {
                val bars = insets.getInsets(WindowInsets.Type.systemBars())
                content.setPadding(padding + bars.left, padding + bars.top, padding + bars.right, padding + bars.bottom)
            }
            insets
        }
        if (Build.VERSION.SDK_INT < 30) root.fitsSystemWindows = true
        setContentView(root)

        content.addView(TextView(this).apply {
            text = "G2 Info HUD"
            textSize = 26f
        })
        content.addView(TextView(this).apply {
            text = "Health Connect의 오늘 걸음수를 G2 HUD와 동기화합니다. 삼성 헬스 기록을 쓰려면 Health Connect에서 삼성 헬스의 걸음수 공유를 켜세요."
        })
        content.addView(Button(this).apply {
            text = "Health Connect 연결"
            setOnClickListener { requestAccess() }
        })
        content.addView(Button(this).apply {
            text = "Health Connect 설정"
            setOnClickListener { openSettings() }
        })
        content.addView(Button(this).apply {
            text = "Even 앱 연결 코드 복사"
            setOnClickListener { copyPairingCode() }
        })
        mediaAccess = Button(this).apply {
            setOnClickListener { startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)) }
        }
        content.addView(mediaAccess)
        weatherToggle = Button(this).apply {
            setOnClickListener {
                if (WeatherSync.enabled(this@MainActivity)) {
                    WeatherSync.disable(this@MainActivity)
                    if (!StepService.enabled(this@MainActivity)) stopService(Intent(this@MainActivity, StepService::class.java))
                    updateWeatherButton()
                } else {
                    requestWeatherAccess()
                }
            }
        }
        content.addView(weatherToggle)
        disconnect = Button(this).apply {
            text = "걸음수 동기화 중지"
            setOnClickListener {
                notice = null
                StepService.setEnabled(this@MainActivity, false)
                if (!WeatherSync.enabled(this@MainActivity)) stopService(Intent(this@MainActivity, StepService::class.java))
            }
        }
        content.addView(disconnect)
        status = TextView(this)
        content.addView(status)
    }

    override fun onResume() {
        super.onResume()
        StepService.appVisible = true
        mediaAccess.text = if (NowPlaying.hasAccess(this)) "음악 표시 권한 관리" else "음악 표시 켜기 · 알림 접근 허용"
        handler.post(updateStatus)
        updateWeatherButton()
        if (StepService.enabled(this) || WeatherSync.enabled(this)) connectService()
    }

    override fun onPause() {
        StepService.appVisible = false
        handler.removeCallbacks(updateStatus)
        super.onPause()
    }

    private fun updateWeatherButton() {
        weatherToggle.text = if (WeatherSync.enabled(this)) "날씨 자동 갱신 끄기" else "날씨 자동 갱신 켜기"
    }

    private fun requestWeatherAccess() {
        when {
            WeatherSync.hasBackgroundLocation(this) -> enableWeather()
            !WeatherSync.hasForegroundLocation(this) ->
                foregroundLocation.launch(Manifest.permission.ACCESS_COARSE_LOCATION)
            Build.VERSION.SDK_INT == 29 ->
                backgroundLocation.launch(Manifest.permission.ACCESS_BACKGROUND_LOCATION)
            else -> AlertDialog.Builder(this)
                .setTitle("백그라운드 날씨 갱신")
                .setMessage("앱이 닫혀 있을 때도 날씨를 갱신하려면 앱 설정의 위치 권한에서 ‘항상 허용’을 선택하세요. 정확한 위치는 필요하지 않습니다.")
                .setNegativeButton("취소", null)
                .setPositiveButton("앱 설정 열기") { _, _ ->
                    weatherSettings.launch(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", packageName, null)))
                }
                .show()
        }
    }

    private fun enableWeather() {
        if (!WeatherSync.hasBackgroundLocation(this)) return
        WeatherSync.enable(this)
        updateWeatherButton()
        connectService()
    }

    private fun connectService() {
        if (!lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)) return
        try {
            startForegroundService(Intent(this, StepService::class.java))
        } catch (_: IllegalStateException) {
            notice = "보조 앱을 화면에 표시한 상태에서 다시 연결하세요."
        }
    }

    private fun requestAccess() {
        notice = null
        lifecycleScope.launch {
            try {
                when (HealthConnectClient.getSdkStatus(this@MainActivity)) {
                    HealthConnectClient.SDK_UNAVAILABLE_PROVIDER_UPDATE_REQUIRED -> {
                        notice = "Health Connect를 설치하거나 업데이트하세요."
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
                    else -> notice = "이 휴대폰에서 Health Connect를 사용할 수 없습니다."
                }
            } catch (error: CancellationException) {
                throw error
            } catch (error: Exception) {
                notice = "Health Connect에 연결할 수 없습니다. 설정을 확인하세요."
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
                notice = "Play 스토어에서 Health Connect를 설치하거나 업데이트하세요."
            }
        }
    }

    private fun copyPairingCode() {
        val clip = ClipData.newPlainText("G2 Info HUD 연결 코드", StepService.pairingCode(this))
        if (Build.VERSION.SDK_INT >= 33) {
            clip.description.extras = PersistableBundle().apply {
                putBoolean("android.content.extra.IS_SENSITIVE", true)
            }
        }
        getSystemService(ClipboardManager::class.java).setPrimaryClip(clip)
        Toast.makeText(this, "연결 코드를 복사했습니다. Even 앱에 붙여넣으세요.", Toast.LENGTH_SHORT).show()
    }
}
