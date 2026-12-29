package io.github.andy250406.g2infohud

import android.content.Context
import android.content.res.Configuration
import android.os.LocaleList
import java.util.Locale

internal object AppLanguage {
    val choices = listOf("auto", "ko", "en", "ja")
    private fun preferences(context: Context) = context.getSharedPreferences("hud", Context.MODE_PRIVATE)
    fun choice(context: Context) = preferences(context).getString("language", "auto")
    fun save(context: Context, code: String) {
        preferences(context).edit().putString("language", code).apply()
    }

    fun locale(context: Context): Locale {
        val code = choice(context).takeUnless { it == "auto" } ?: LocaleList.getDefault()[0].language
        return when (code) {
            "ko" -> Locale.KOREAN
            "ja" -> Locale.JAPANESE
            else -> Locale.ENGLISH
        }
    }

    fun localized(context: Context): Context {
        val config = Configuration(context.resources.configuration)
        config.setLocale(locale(context))
        return context.createConfigurationContext(config)
    }
}
