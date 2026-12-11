package com.redpandaium.doflow.platform

import androidx.compose.runtime.Composable
import com.redpandaium.doflow.domain.model.CalendarEventItem
import com.redpandaium.doflow.domain.model.DeviceCalendarInfo

interface PlatformCalendarActions {
    val supportsDeviceCalendars: Boolean
    val hasCalendarPermission: Boolean
    fun requestCalendarPermission()
    suspend fun loadDeviceCalendars(): List<DeviceCalendarInfo>
    suspend fun loadDeviceEvents(
        startMillis: Long,
        endMillis: Long,
        calendarIds: Set<String>?
    ): List<CalendarEventItem>
}

@Composable
expect fun rememberPlatformCalendarActions(
    onPermissionResult: (Boolean) -> Unit = {}
): PlatformCalendarActions

@Composable
expect fun PlatformKeepScreenOn(enabled: Boolean)
