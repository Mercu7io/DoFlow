package com.redpandaium.doflow.widget

import android.appwidget.AppWidgetManager
import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Inbox
import androidx.compose.material.icons.rounded.PersonOutline
import androidx.compose.material.icons.rounded.StarOutline
import androidx.compose.material.icons.rounded.WbSunny
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.lifecycleScope
import com.redpandaium.doflow.DoFlowApplication
import com.redpandaium.doflow.data.repository.ProjectRepository
import com.redpandaium.doflow.data.repository.SettingsRepository
import com.redpandaium.doflow.domain.model.AppSettings
import com.redpandaium.doflow.domain.model.ProjectItem
import com.redpandaium.doflow.domain.model.SmartListType
import com.redpandaium.doflow.resources.Res
import com.redpandaium.doflow.resources.smart_assigned
import com.redpandaium.doflow.resources.smart_important
import com.redpandaium.doflow.resources.smart_my_day
import com.redpandaium.doflow.resources.smart_planned
import com.redpandaium.doflow.resources.smart_tasks
import com.redpandaium.doflow.resources.widget_done
import com.redpandaium.doflow.resources.widget_font_large
import com.redpandaium.doflow.resources.widget_font_medium
import com.redpandaium.doflow.resources.widget_font_size
import com.redpandaium.doflow.resources.widget_font_small
import com.redpandaium.doflow.resources.widget_opacity
import com.redpandaium.doflow.resources.widget_overdue_only
import com.redpandaium.doflow.resources.widget_settings_title
import com.redpandaium.doflow.resources.widget_show_completed
import com.redpandaium.doflow.resources.widget_show_details
import com.redpandaium.doflow.ui.i18n.LocalAppLocale
import com.redpandaium.doflow.ui.theme.DoFlowColors
import com.redpandaium.doflow.ui.theme.DoFlowTheme
import com.redpandaium.doflow.ui.theme.parseColorHex
import com.redpandaium.doflow.ui.theme.resolveListIconOrNull
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.stringResource
import org.koin.android.ext.android.inject

private data class SmartWidgetOption(
    val id: String,
    val title: String,
    val icon: ImageVector,
    val tint: Color
)

class WidgetConfigureActivity : ComponentActivity() {
    private val projectRepository: ProjectRepository by inject()
    private val settingsRepository: SettingsRepository by inject()

    private val activeAppWidgetId = mutableStateOf(AppWidgetManager.INVALID_APPWIDGET_ID)
    private val activeSheetMode = mutableStateOf(MODE_LISTS)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        DoFlowApplication.ensureKoinStarted(this)
        setResult(RESULT_CANCELED)

        if (!bindIntentExtras(intent)) {
            finish()
            return
        }

        setContent {
            val settings by settingsRepository.observeSettings().collectAsState(initial = AppSettings())
            val projects by projectRepository.observeActiveProjects().collectAsState(initial = emptyList())
            val appWidgetId by activeAppWidgetId
            val sheetMode by activeSheetMode

            CompositionLocalProvider(*LocalAppLocale.provideValues(settings.language)) {
                DoFlowTheme(themeMode = settings.themeMode) {
                    var config by remember(appWidgetId) {
                        mutableStateOf(WidgetConfigStore.getConfig(this@WidgetConfigureActivity, appWidgetId))
                    }

                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .clickable(
                                indication = null,
                                interactionSource = remember { MutableInteractionSource() }
                            ) {
                                finish()
                            },
                        contentAlignment = Alignment.BottomCenter
                    ) {
                        Surface(
                            shape = RoundedCornerShape(topStart = 22.dp, topEnd = 22.dp),
                            color = MaterialTheme.colorScheme.surfaceContainer,
                            tonalElevation = 6.dp,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable(
                                    indication = null,
                                    interactionSource = remember { MutableInteractionSource() }
                                ) {}
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .navigationBarsPadding()
                                    .padding(top = 10.dp, bottom = 18.dp)
                            ) {
                                // Sheet drag handle
                                Box(
                                    modifier = Modifier
                                        .align(Alignment.CenterHorizontally)
                                        .width(38.dp)
                                        .height(4.dp)
                                        .clip(CircleShape)
                                        .background(MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.35f))
                                )
                                Spacer(modifier = Modifier.height(10.dp))

                                if (sheetMode == MODE_SETTINGS) {
                                    WidgetSettingsSheetContent(
                                        config = config,
                                        onUpdate = { next ->
                                            config = next
                                            WidgetConfigStore.saveConfig(this@WidgetConfigureActivity, appWidgetId, next)
                                        },
                                        onCommitWidgetRefresh = {
                                            DoFlowApplication.refreshWidgetsAsync(this@WidgetConfigureActivity, appWidgetId)
                                        },
                                        onDone = {
                                            commitAndFinish(appWidgetId, config)
                                        }
                                    )
                                } else {
                                    WidgetListSwitcherSheetContent(
                                        selectedListId = config.listId,
                                        projects = projects,
                                        onSelectList = { listId, listTitle ->
                                            val updated = config.copy(listId = listId, listTitle = listTitle)
                                            config = updated
                                            commitAndFinish(appWidgetId, updated)
                                        }
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        if (!bindIntentExtras(intent)) {
            finish()
        }
    }

    private fun bindIntentExtras(intent: Intent?): Boolean {
        val id = intent?.getIntExtra(
            AppWidgetManager.EXTRA_APPWIDGET_ID,
            AppWidgetManager.INVALID_APPWIDGET_ID
        ) ?: AppWidgetManager.INVALID_APPWIDGET_ID
        if (id == AppWidgetManager.INVALID_APPWIDGET_ID) return false
        activeAppWidgetId.value = id
        activeSheetMode.value = intent?.getStringExtra(EXTRA_SHEET_MODE) ?: MODE_LISTS
        return true
    }

    private fun commitAndFinish(appWidgetId: Int, config: WidgetConfig) {
        WidgetConfigStore.saveConfig(this, appWidgetId, config)
        lifecycleScope.launch {
            DoFlowApplication.refreshWidgetsSuspend(applicationContext, appWidgetId)
            val resultIntent = Intent().putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, appWidgetId)
            setResult(RESULT_OK, resultIntent)
            finish()
        }
    }

    companion object {
        const val EXTRA_SHEET_MODE = "extra_widget_sheet_mode"
        const val MODE_LISTS = "lists"
        const val MODE_SETTINGS = "settings"
    }
}

@Composable
private fun WidgetListSwitcherSheetContent(
    selectedListId: String,
    projects: List<ProjectItem>,
    onSelectList: (id: String, title: String) -> Unit
) {
    val smartOptions = listOf(
        SmartWidgetOption(SmartListType.MY_DAY.stableId, stringResource(Res.string.smart_my_day), Icons.Rounded.WbSunny, DoFlowColors.Cobalt),
        SmartWidgetOption(SmartListType.IMPORTANT.stableId, stringResource(Res.string.smart_important), Icons.Rounded.StarOutline, Color(0xFFEC4899)),
        SmartWidgetOption(SmartListType.PLANNED.stableId, stringResource(Res.string.smart_planned), Icons.Rounded.CalendarMonth, DoFlowColors.Teal),
        SmartWidgetOption(SmartListType.ASSIGNED_TO_ME.stableId, stringResource(Res.string.smart_assigned), Icons.Rounded.PersonOutline, DoFlowColors.Emerald),
        SmartWidgetOption(SmartListType.TASKS.stableId, stringResource(Res.string.smart_tasks), Icons.Rounded.Inbox, DoFlowColors.Cobalt)
    )

    LazyColumn(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(max = 460.dp)
            .padding(horizontal = 8.dp)
    ) {
        items(smartOptions, key = { it.id }) { opt ->
            val selected = opt.id == selectedListId
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(10.dp))
                    .background(if (selected) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.4f) else Color.Transparent)
                    .clickable { onSelectList(opt.id, opt.title) }
                    .padding(horizontal = 16.dp, vertical = 13.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = opt.icon,
                    contentDescription = null,
                    tint = opt.tint,
                    modifier = Modifier.size(22.dp)
                )
                Spacer(modifier = Modifier.width(16.dp))
                Text(
                    text = opt.title,
                    style = MaterialTheme.typography.bodyLarge.copy(
                        fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal
                    ),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                if (selected) {
                    Icon(
                        imageVector = Icons.Rounded.Check,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
        }

        if (projects.isNotEmpty()) {
            item(key = "sheet_divider") {
                HorizontalDivider(
                    modifier = Modifier.padding(vertical = 8.dp, horizontal = 12.dp),
                    color = MaterialTheme.colorScheme.outlineVariant
                )
            }

            items(projects, key = { it.id }) { project ->
                val selected = project.id == selectedListId
                val accent = parseColorHex(project.colorHex)
                val iconVec = resolveListIconOrNull(project.iconName)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .background(if (selected) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.4f) else Color.Transparent)
                        .clickable { onSelectList(project.id, project.name) }
                        .padding(horizontal = 16.dp, vertical = 13.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (iconVec != null) {
                        Icon(
                            imageVector = iconVec,
                            contentDescription = null,
                            tint = accent,
                            modifier = Modifier.size(22.dp)
                        )
                    } else {
                        Box(
                            modifier = Modifier.size(22.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(11.dp)
                                    .clip(CircleShape)
                                    .background(accent)
                            )
                        }
                    }
                    Spacer(modifier = Modifier.width(16.dp))
                    Text(
                        text = project.name,
                        style = MaterialTheme.typography.bodyLarge.copy(
                            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal
                        ),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    if (project.activeTaskCount > 0) {
                        Text(
                            text = project.activeTaskCount.toString(),
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                    }
                    if (selected) {
                        Icon(
                            imageVector = Icons.Rounded.Check,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun WidgetSettingsSheetContent(
    config: WidgetConfig,
    onUpdate: (WidgetConfig) -> Unit,
    onCommitWidgetRefresh: () -> Unit,
    onDone: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = stringResource(Res.string.widget_settings_title),
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold)
            )
            TextButton(onClick = onDone) {
                Text(stringResource(Res.string.widget_done))
            }
        }

        // Opacity slider matching Screenshot 1
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                text = stringResource(Res.string.widget_opacity),
                style = MaterialTheme.typography.bodyLarge
            )
            Slider(
                value = config.opacityPercent.toFloat(),
                onValueChange = { value ->
                    onUpdate(config.copy(opacityPercent = value.toInt().coerceIn(20, 100)))
                },
                onValueChangeFinished = onCommitWidgetRefresh,
                valueRange = 20f..100f,
                modifier = Modifier.weight(1f)
            )
            Text(
                text = "${config.opacityPercent}%",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        // Font size selector
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = stringResource(Res.string.widget_font_size),
                style = MaterialTheme.typography.bodyLarge
            )
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                val sizes = listOf(
                    WidgetFontSize.SMALL to stringResource(Res.string.widget_font_small),
                    WidgetFontSize.MEDIUM to stringResource(Res.string.widget_font_medium),
                    WidgetFontSize.LARGE to stringResource(Res.string.widget_font_large)
                )
                sizes.forEach { (sizeEnum, label) ->
                    FilterChip(
                        selected = config.fontSize == sizeEnum,
                        onClick = {
                            onUpdate(config.copy(fontSize = sizeEnum))
                            onCommitWidgetRefresh()
                        },
                        label = { Text(label, style = MaterialTheme.typography.labelMedium) }
                    )
                }
            }
        }

        // Show completed tasks toggle
        SettingToggleRow(
            title = stringResource(Res.string.widget_show_completed),
            checked = config.showCompleted,
            onCheckedChange = {
                onUpdate(config.copy(showCompleted = it))
                onCommitWidgetRefresh()
            }
        )

        // Show task details toggle
        SettingToggleRow(
            title = stringResource(Res.string.widget_show_details),
            checked = config.showTaskDetails,
            onCheckedChange = {
                onUpdate(config.copy(showTaskDetails = it))
                onCommitWidgetRefresh()
            }
        )

        // Show overdue tasks only toggle
        SettingToggleRow(
            title = stringResource(Res.string.widget_overdue_only),
            checked = config.overdueOnly,
            onCheckedChange = {
                onUpdate(config.copy(overdueOnly = it))
                onCommitWidgetRefresh()
            }
        )
    }
}

@Composable
private fun SettingToggleRow(
    title: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onCheckedChange(!checked) }
            .padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.bodyLarge,
            modifier = Modifier.weight(1f).padding(end = 12.dp)
        )
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange
        )
    }
}
