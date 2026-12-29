package io.github.andy250406.g2infohud

import android.app.Activity
import android.content.Context
import java.time.Instant
import java.time.LocalDateTime

@Suppress("UNUSED_PARAMETER")
internal object SamsungHealth {
    val included = false
    fun problem(error: Throwable) = SamsungProblem(R.string.samsung_sdk_missing)
    fun resolve(activity: Activity, error: Throwable) = Unit
    suspend fun hasAccess(context: Context, pulse: Boolean) = false
    suspend fun requestAccess(activity: Activity, pulse: Boolean) = false
    suspend fun readSteps(context: Context, start: LocalDateTime, end: LocalDateTime): Long? = null
    suspend fun readPulse(context: Context, now: Instant): SamsungReading? = null
}
