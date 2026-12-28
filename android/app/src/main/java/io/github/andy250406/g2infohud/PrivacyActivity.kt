package io.github.andy250406.g2infohud

import android.app.Activity
import android.os.Bundle
import android.view.Gravity
import android.widget.TextView

class PrivacyActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val inset = (24 * resources.displayMetrics.density).toInt()
        setContentView(TextView(this).apply {
            gravity = Gravity.CENTER_VERTICAL
            setPadding(inset, inset, inset, inset)
            textSize = 17f
            text = "G2 Info HUD는 안경에 오늘 걸음수를 표시하기 위해 Health Connect에서 걸음수 합계를 읽습니다. " +
                "Even 앱을 사용하는 동안 갱신하려면 백그라운드 읽기 권한이 필요합니다. " +
                "걸음수는 같은 휴대폰 안에서 연결 코드로 인증한 플러그인에 전달되며 외부 서버로 전송되지 않습니다. " +
                "알림 접근을 선택적으로 허용하면 현재 재생 중인 미디어 세션에서 곡 제목과 가수만 읽어 HUD에 표시합니다. " +
                "이 앱은 알림 내용이나 음악 오디오를 읽지 않습니다. Android 설정에서 알림 접근을 끌 수 있습니다. " +
                "날씨 갱신을 켜면 약 30분마다 대략적인 위치를 Open-Meteo로 보내 시간별 예보를 받습니다. " +
                "보조 앱에서 동기화를 중지하거나 Health Connect 설정에서 읽기 권한을 철회할 수 있습니다."
        })
    }
}
