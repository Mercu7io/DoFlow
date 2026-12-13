package com.redpandaium.doflow.wear.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.Inbox
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material.icons.rounded.WbSunny
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.wear.compose.foundation.lazy.ScalingLazyColumn
import androidx.wear.compose.foundation.lazy.items
import androidx.wear.compose.foundation.lazy.rememberScalingLazyListState
import androidx.wear.compose.material.Chip
import androidx.wear.compose.material.ChipDefaults
import androidx.wear.compose.material.Icon
import androidx.wear.compose.material.PositionIndicator
import androidx.wear.compose.material.Scaffold
import androidx.wear.compose.material.Text
import androidx.wear.compose.material.TimeText
import androidx.wear.compose.material.Vignette
import androidx.wear.compose.material.VignettePosition
import com.redpandaium.doflow.domain.model.SmartListType
import com.redpandaium.doflow.domain.model.TaskListSelection
import com.redpandaium.doflow.ui.viewmodel.MainShellViewModel
import com.redpandaium.doflow.wear.theme.WearPalette

@Composable
fun WearListsScreen(
    shellVm: MainShellViewModel,
    onSelectList: (TaskListSelection) -> Unit,
    onOpenPomodoro: () -> Unit,
    onOpenSettings: () -> Unit
) {
    val projects by shellVm.projects.collectAsState()
    val counts by shellVm.smartListCounts.collectAsState()
    val scrollState = rememberScalingLazyListState()

    val smartEntries: List<Triple<SmartListType, String, Pair<ImageVector, Int>>> = listOf(
        Triple(SmartListType.MY_DAY, "My Day", Icons.Rounded.WbSunny to counts.myDay),
        Triple(SmartListType.IMPORTANT, "Important", Icons.Rounded.Star to counts.important),
        Triple(SmartListType.PLANNED, "Planned", Icons.Rounded.CalendarMonth to counts.planned),
        Triple(SmartListType.TASKS, "Inbox", Icons.Rounded.Inbox to counts.tasks)
    )

    Scaffold(
        timeText = { TimeText() },
        vignette = { Vignette(vignettePosition = VignettePosition.TopAndBottom) },
        positionIndicator = { PositionIndicator(scalingLazyListState = scrollState) }
    ) {
        ScalingLazyColumn(
            state = scrollState,
            modifier = Modifier.fillMaxSize().background(Color.Black),
            contentPadding = PaddingValues(top = 28.dp, bottom = 32.dp, start = 10.dp, end = 10.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            item {
                Text(
                    text = "DoFlow Lists",
                    color = WearPalette.TextSecondary,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold
                )
            }

            items(smartEntries, key = { it.first.stableId }) { (smartType, label, iconCount) ->
                Chip(
                    modifier = Modifier.fillMaxWidth(),
                    onClick = { onSelectList(TaskListSelection.Smart(smartType)) },
                    label = {
                        Text(label, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    },
                    secondaryLabel = if (iconCount.second > 0) {
                        { Text("${iconCount.second} open") }
                    } else null,
                    icon = {
                        Icon(iconCount.first, contentDescription = null, modifier = Modifier.size(18.dp))
                    },
                    colors = ChipDefaults.chipColors(backgroundColor = WearPalette.SurfaceCard)
                )
            }

            items(projects, key = { it.id }) { proj ->
                val badgeColor = runCatching {
                    Color(android.graphics.Color.parseColor(proj.colorHex))
                }.getOrDefault(WearPalette.Cobalt)
                Chip(
                    modifier = Modifier.fillMaxWidth(),
                    onClick = { onSelectList(TaskListSelection.CustomProject(proj.id)) },
                    label = {
                        Text(proj.name, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    },
                    secondaryLabel = if (proj.activeTaskCount > 0) {
                        { Text("${proj.activeTaskCount} open") }
                    } else null,
                    icon = {
                        Box(modifier = Modifier.size(12.dp).clip(CircleShape).background(badgeColor))
                    },
                    colors = ChipDefaults.chipColors(backgroundColor = WearPalette.SurfaceCard)
                )
            }

            item {
                Chip(
                    modifier = Modifier.fillMaxWidth(),
                    onClick = onOpenPomodoro,
                    label = { Text("Focus Pomodoro") },
                    icon = { Icon(Icons.Rounded.Timer, contentDescription = null, modifier = Modifier.size(18.dp)) },
                    colors = ChipDefaults.chipColors(backgroundColor = WearPalette.SurfaceElevated)
                )
            }

            item {
                Chip(
                    modifier = Modifier.fillMaxWidth(),
                    onClick = onOpenSettings,
                    label = { Text("Settings & Sync") },
                    icon = { Icon(Icons.Rounded.Settings, contentDescription = null, modifier = Modifier.size(18.dp)) },
                    colors = ChipDefaults.chipColors(backgroundColor = WearPalette.SurfaceElevated)
                )
            }
        }
    }
}
