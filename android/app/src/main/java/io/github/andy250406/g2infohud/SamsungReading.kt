package io.github.andy250406.g2infohud

import android.content.Context

internal data class SamsungProblem(val message: Int, val code: Int? = null) {
    fun text(context: Context): String {
        val detail = context.getString(message)
        return code?.let { context.getString(R.string.samsung_error_code, detail, it) } ?: detail
    }
}

internal data class SamsungReading(val bpm: Int, val measuredAt: Long)
