package io.github.andy250406.g2infohud

import androidx.health.connect.client.HealthConnectClient
import androidx.health.connect.client.HealthConnectFeatures
import androidx.health.connect.client.permission.HealthPermission
import androidx.health.connect.client.records.StepsRecord
import androidx.health.connect.client.request.AggregateRequest
import androidx.health.connect.client.time.TimeRangeFilter
import java.time.Clock
import java.time.LocalDate

internal object HealthSteps {
    val readSteps = HealthPermission.getReadPermission(StepsRecord::class)
    const val readInBackground = HealthPermission.PERMISSION_READ_HEALTH_DATA_IN_BACKGROUND

    fun supportsBackground(client: HealthConnectClient): Boolean =
        client.features.getFeatureStatus(HealthConnectFeatures.FEATURE_READ_HEALTH_DATA_IN_BACKGROUND) ==
            HealthConnectFeatures.FEATURE_STATUS_AVAILABLE

    suspend fun readToday(client: HealthConnectClient, clock: Clock): Pair<LocalDate, Long?> {
        val now = clock.instant()
        val day = now.atZone(clock.zone).toLocalDate()
        val start = day.atStartOfDay(clock.zone).toInstant()
        if (!now.isAfter(start)) return day to null

        // Health Connect applies the user's data-source priority to overlapping step records.
        val result = client.aggregate(
            AggregateRequest(
                metrics = setOf(StepsRecord.COUNT_TOTAL),
                timeRangeFilter = TimeRangeFilter.between(start, now),
            ),
        )
        return day to result[StepsRecord.COUNT_TOTAL]
    }
}
