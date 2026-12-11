package com.redpandaium.doflow.domain.model

data class DeviceCalendarInfo(
    val id: String,
    val displayName: String,
    val accountName: String,
    val colorInt: Int,
    val isPrimary: Boolean = false
)

data class CalendarEventItem(
    val id: String,
    val uid: String,
    val subscriptionId: String,
    val summary: String,
    val startDate: String,
    val startTime: String? = null,
    val endDate: String? = null,
    val endTime: String? = null,
    val allDay: Boolean = false,
    val location: String? = null,
    val colorInt: Int? = null,
    val isDeviceEvent: Boolean = false,
    val calendarDisplayName: String? = null
)
