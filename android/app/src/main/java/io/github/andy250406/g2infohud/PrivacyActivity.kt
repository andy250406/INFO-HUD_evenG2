package io.github.andy250406.g2infohud

import android.app.Activity
import android.content.Context
import android.os.Bundle
import android.widget.ScrollView
import android.widget.TextView

class PrivacyActivity : Activity() {
    override fun attachBaseContext(base: Context) = super.attachBaseContext(AppLanguage.localized(base))

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val inset = (24 * resources.displayMetrics.density).toInt()
        val body = TextView(this).apply {
            setPadding(inset, inset * 2, inset, inset * 2)
            textSize = 17f
            text = listOfNotNull(
                getString(R.string.privacy_health),
                getString(R.string.privacy_samsung),
                if (NowPlaying.supported) getString(R.string.music_info) else null,
                getString(R.string.weather_info),
            ).joinToString("\n\n")
        }
        setContentView(ScrollView(this).apply { addView(body) })
    }
}
