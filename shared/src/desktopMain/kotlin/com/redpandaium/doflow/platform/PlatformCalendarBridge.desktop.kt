package com.redpandaium.doflow.platform

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import com.redpandaium.doflow.domain.model.CalendarEventItem
import com.redpandaium.doflow.domain.model.DeviceCalendarInfo

@Composable
actual fun rememberPlatformCalendarActions(
    onPermissionResult: (Boolean) -> Unit
): PlatformCalendarActions {
    return remember {
        object : PlatformCalendarActions {
            override val supportsDeviceCalendars: Boolean = false
            override val hasCalendarPermission: Boolean = false
            override fun requestCalendarPermission() {
                onPermissionResult(false)
            }

            override suspend fun loadDeviceCalendars(): List<DeviceCalendarInfo> = emptyList()

            override suspend fun loadDeviceEvents(
                startMillis: Long,
                endMillis: Long,
                calendarIds: Set<String>?
            ): List<CalendarEventItem> = emptyList()
        }
    }
}

@Composable
actual fun PlatformKeepScreenOn(enabled: Boolean) {
    // No-op on Windows Desktop
}
