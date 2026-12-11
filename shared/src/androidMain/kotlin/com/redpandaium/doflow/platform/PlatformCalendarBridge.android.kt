package com.redpandaium.doflow.platform

import android.Manifest
import android.content.ContentUris
import android.content.pm.PackageManager
import android.provider.CalendarContract
import androidx.activity.compose.LocalActivityResultRegistryOwner
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.core.content.ContextCompat
import com.redpandaium.doflow.domain.model.CalendarEventItem
import com.redpandaium.doflow.domain.model.DeviceCalendarInfo
import com.redpandaium.doflow.util.epochMillisToLocalDate
import com.redpandaium.doflow.util.formatTimeHHmm
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@Composable
actual fun rememberPlatformCalendarActions(
    onPermissionResult: (Boolean) -> Unit
): PlatformCalendarActions {
    val context = LocalContext.current
    val currentCallback by rememberUpdatedState(onPermissionResult)
    var granted by remember(context) {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.READ_CALENDAR) ==
                PackageManager.PERMISSION_GRANTED
        )
    }

    val hasRegistry = LocalActivityResultRegistryOwner.current != null
    val launcher = if (hasRegistry) {
        rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { isGranted ->
            granted = isGranted
            currentCallback(isGranted)
        }
    } else null

    return remember(context, granted, launcher) {
        object : PlatformCalendarActions {
            override val supportsDeviceCalendars: Boolean = true
            override val hasCalendarPermission: Boolean = granted

            override fun requestCalendarPermission() {
                if (granted) {
                    currentCallback(true)
                } else {
                    launcher?.launch(Manifest.permission.READ_CALENDAR) ?: currentCallback(false)
                }
            }

            override suspend fun loadDeviceCalendars(): List<DeviceCalendarInfo> = withContext(Dispatchers.IO) {
                if (ContextCompat.checkSelfPermission(context, Manifest.permission.READ_CALENDAR) !=
                    PackageManager.PERMISSION_GRANTED
                ) {
                    return@withContext emptyList()
                }
                val result = mutableListOf<DeviceCalendarInfo>()
                val projection = arrayOf(
                    CalendarContract.Calendars._ID,
                    CalendarContract.Calendars.CALENDAR_DISPLAY_NAME,
                    CalendarContract.Calendars.ACCOUNT_NAME,
                    CalendarContract.Calendars.CALENDAR_COLOR,
                    CalendarContract.Calendars.IS_PRIMARY,
                    CalendarContract.Calendars.VISIBLE
                )
                runCatching {
                    context.contentResolver.query(
                        CalendarContract.Calendars.CONTENT_URI,
                        projection,
                        "${CalendarContract.Calendars.VISIBLE} = 1",
                        null,
                        "${CalendarContract.Calendars.ACCOUNT_NAME} ASC, ${CalendarContract.Calendars.CALENDAR_DISPLAY_NAME} ASC"
                    )?.use { cursor ->
                        val idIdx = cursor.getColumnIndexOrThrow(CalendarContract.Calendars._ID)
                        val nameIdx = cursor.getColumnIndexOrThrow(CalendarContract.Calendars.CALENDAR_DISPLAY_NAME)
                        val accIdx = cursor.getColumnIndexOrThrow(CalendarContract.Calendars.ACCOUNT_NAME)
                        val colorIdx = cursor.getColumnIndexOrThrow(CalendarContract.Calendars.CALENDAR_COLOR)
                        val primIdx = cursor.getColumnIndexOrThrow(CalendarContract.Calendars.IS_PRIMARY)
                        while (cursor.moveToNext()) {
                            result += DeviceCalendarInfo(
                                id = cursor.getLong(idIdx).toString(),
                                displayName = cursor.getString(nameIdx)?.takeIf { it.isNotBlank() } ?: "Calendar",
                                accountName = cursor.getString(accIdx).orEmpty(),
                                colorInt = cursor.getInt(colorIdx),
                                isPrimary = cursor.getInt(primIdx) == 1
                            )
                        }
                    }
                }
                result
            }

            override suspend fun loadDeviceEvents(
                startMillis: Long,
                endMillis: Long,
                calendarIds: Set<String>?
            ): List<CalendarEventItem> = withContext(Dispatchers.IO) {
                if (ContextCompat.checkSelfPermission(context, Manifest.permission.READ_CALENDAR) !=
                    PackageManager.PERMISSION_GRANTED
                ) {
                    return@withContext emptyList()
                }
                if (calendarIds != null && calendarIds.isEmpty()) return@withContext emptyList()

                val calendarsById = loadDeviceCalendars().associateBy { it.id }
                val events = mutableListOf<CalendarEventItem>()
                val uriBuilder = CalendarContract.Instances.CONTENT_URI.buildUpon()
                ContentUris.appendId(uriBuilder, startMillis)
                ContentUris.appendId(uriBuilder, endMillis)
                val projection = arrayOf(
                    CalendarContract.Instances._ID,
                    CalendarContract.Instances.EVENT_ID,
                    CalendarContract.Instances.CALENDAR_ID,
                    CalendarContract.Instances.TITLE,
                    CalendarContract.Instances.BEGIN,
                    CalendarContract.Instances.END,
                    CalendarContract.Instances.ALL_DAY,
                    CalendarContract.Instances.EVENT_LOCATION,
                    CalendarContract.Instances.DISPLAY_COLOR
                )
                runCatching {
                    context.contentResolver.query(
                        uriBuilder.build(),
                        projection,
                        null,
                        null,
                        "${CalendarContract.Instances.BEGIN} ASC"
                    )?.use { cursor ->
                        val instIdx = cursor.getColumnIndexOrThrow(CalendarContract.Instances._ID)
                        val evIdx = cursor.getColumnIndexOrThrow(CalendarContract.Instances.EVENT_ID)
                        val calIdx = cursor.getColumnIndexOrThrow(CalendarContract.Instances.CALENDAR_ID)
                        val titleIdx = cursor.getColumnIndexOrThrow(CalendarContract.Instances.TITLE)
                        val beginIdx = cursor.getColumnIndexOrThrow(CalendarContract.Instances.BEGIN)
                        val endIdx = cursor.getColumnIndexOrThrow(CalendarContract.Instances.END)
                        val allDayIdx = cursor.getColumnIndexOrThrow(CalendarContract.Instances.ALL_DAY)
                        val locIdx = cursor.getColumnIndexOrThrow(CalendarContract.Instances.EVENT_LOCATION)
                        val colIdx = cursor.getColumnIndexOrThrow(CalendarContract.Instances.DISPLAY_COLOR)

                        while (cursor.moveToNext()) {
                            val calId = cursor.getLong(calIdx).toString()
                            if (calendarIds != null && calId !in calendarIds) continue
                            val begin = cursor.getLong(beginIdx)
                            val end = cursor.getLong(endIdx)
                            val allDay = cursor.getInt(allDayIdx) == 1
                            val startDate = epochMillisToLocalDate(begin).toString()
                            val endDate = epochMillisToLocalDate(end).toString()
                            val startTime = if (allDay) null else formatTimeHHmm(begin)
                            val endTime = if (allDay) null else formatTimeHHmm(end)
                            val calInfo = calendarsById[calId]
                            val evId = cursor.getLong(evIdx)
                            val instId = cursor.getLong(instIdx)
                            events += CalendarEventItem(
                                id = "dev-$evId-$instId",
                                uid = "android-cal-$evId",
                                subscriptionId = calId,
                                summary = cursor.getString(titleIdx)?.takeIf { it.isNotBlank() } ?: "(Event)",
                                startDate = startDate,
                                startTime = startTime,
                                endDate = endDate,
                                endTime = endTime,
                                allDay = allDay,
                                location = cursor.getString(locIdx)?.takeIf { it.isNotBlank() },
                                colorInt = cursor.getInt(colIdx).takeIf { it != 0 } ?: calInfo?.colorInt,
                                isDeviceEvent = true,
                                calendarDisplayName = calInfo?.displayName
                            )
                        }
                    }
                }
                events
            }
        }
    }
}

@Composable
actual fun PlatformKeepScreenOn(enabled: Boolean) {
    val view = LocalView.current
    DisposableEffect(view, enabled) {
        val prev = view.keepScreenOn
        if (enabled) view.keepScreenOn = true
        onDispose { view.keepScreenOn = prev }
    }
}
