package io.github.andy250406.g2infohud

import android.app.Activity
import android.content.Context
import com.samsung.android.sdk.health.data.HealthDataService
import com.samsung.android.sdk.health.data.error.ErrorCode
import com.samsung.android.sdk.health.data.error.HealthDataException
import com.samsung.android.sdk.health.data.error.ResolvablePlatformException
import com.samsung.android.sdk.health.data.permission.AccessType
import com.samsung.android.sdk.health.data.permission.Permission
import com.samsung.android.sdk.health.data.request.DataType
import com.samsung.android.sdk.health.data.request.DataTypes
import com.samsung.android.sdk.health.data.request.InstantTimeFilter
import com.samsung.android.sdk.health.data.request.LocalTimeFilter
import com.samsung.android.sdk.health.data.request.LocalTimeGroup
import com.samsung.android.sdk.health.data.request.LocalTimeGroupUnit
import java.time.Duration
import java.time.Instant
import java.time.LocalDateTime
import kotlin.math.roundToInt

internal object SamsungHealth {
    val included = true
    private val pulseMaxAge = Duration.ofMinutes(10)
    private val stepsPermission = Permission.of(DataTypes.STEPS, AccessType.READ)
    private val pulsePermission = Permission.of(DataTypes.HEART_RATE, AccessType.READ)
    private fun store(context: Context) = HealthDataService.getStore(context.applicationContext)
    private fun permission(pulse: Boolean) = setOf(if (pulse) pulsePermission else stepsPermission)

    private fun sdkError(error: Throwable) =
        generateSequence(error) { it.cause?.takeUnless { cause -> cause === it } }
            .filterIsInstance<HealthDataException>().firstOrNull()

    fun problem(error: Throwable): SamsungProblem {
        val code = sdkError(error)?.errorCode
        val message = when (code) {
            ErrorCode.ERR_ACCESS_CONTROL -> R.string.samsung_sdk_access_denied
            ErrorCode.ERR_NO_USER_PERMISSION -> R.string.samsung_permission
            ErrorCode.ERR_PLATFORM_NOT_INSTALLED -> R.string.samsung_not_installed
            ErrorCode.ERR_OLD_VERSION_PLATFORM -> R.string.samsung_update_required
            ErrorCode.ERR_PLATFORM_DISABLED, ErrorCode.ERR_PLATFORM_NOT_INITIALIZED -> R.string.samsung_open_app
            ErrorCode.ERR_CHILD_ACCOUNT_ACCESS -> R.string.samsung_account_restricted
            ErrorCode.ERR_CONNECTION_TIMEOUT -> R.string.samsung_timeout
            else -> R.string.samsung_error
        }
        return SamsungProblem(message, code)
    }

    fun resolve(activity: Activity, error: Throwable) {
        val exception = sdkError(error) as? ResolvablePlatformException ?: return
        if (exception.hasResolution) exception.resolve(activity)
    }

    suspend fun hasAccess(context: Context, pulse: Boolean) =
        store(context).getGrantedPermissions(permission(pulse)).containsAll(permission(pulse))

    suspend fun requestAccess(activity: Activity, pulse: Boolean): Boolean {
        store(activity).requestPermissions(permission(pulse), activity)
        return hasAccess(activity, pulse)
    }

    suspend fun readSteps(context: Context, start: LocalDateTime, end: LocalDateTime): Long? {
        if (end <= start) return null
        val request = DataType.StepsType.TOTAL.requestBuilder
            .setLocalTimeFilterWithGroup(LocalTimeFilter.of(start, end), LocalTimeGroup.of(LocalTimeGroupUnit.HOURLY, 1))
            .build()
        val totals = store(context).aggregateData(request).dataList.mapNotNull { it.value }
        return totals.takeIf { it.isNotEmpty() }?.sum()
    }

    suspend fun readPulse(context: Context, now: Instant): SamsungReading? {
        val start = now.minus(pulseMaxAge)
        val request = DataTypes.HEART_RATE.readDataRequestBuilder
            .setInstantTimeFilter(InstantTimeFilter.of(now.minusSeconds(15 * 60), now))
            .build()
        return store(context).readData(request).dataList.asSequence()
            .flatMap { point ->
                val series = point.getValue(DataType.HeartRateType.SERIES_DATA).orEmpty()
                if (series.isNotEmpty()) series.asSequence().map { it.startTime to it.heartRate }
                else sequenceOf(point.startTime to point.getValue(DataType.HeartRateType.HEART_RATE))
            }
            .mapNotNull { (time, bpm) ->
                if (bpm == null || bpm !in 1f..300f || time < start || time > now) return@mapNotNull null
                SamsungReading(bpm.roundToInt(), time.toEpochMilli())
            }
            .maxByOrNull { it.measuredAt }
    }
}
