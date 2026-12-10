package com.redpandaium.doflow.widget

import android.appwidget.AppWidgetManager
import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.glance.appwidget.GlanceAppWidgetManager
import androidx.glance.appwidget.updateAll
import androidx.lifecycle.lifecycleScope
import com.redpandaium.doflow.DoFlowApplication
import com.redpandaium.doflow.data.repository.ProjectRepository
import com.redpandaium.doflow.data.repository.SettingsRepository
import com.redpandaium.doflow.domain.model.AppSettings
import com.redpandaium.doflow.domain.model.SmartListType
import com.redpandaium.doflow.resources.Res
import com.redpandaium.doflow.resources.smart_assigned
import com.redpandaium.doflow.resources.smart_important
import com.redpandaium.doflow.resources.smart_my_day
import com.redpandaium.doflow.resources.smart_planned
import com.redpandaium.doflow.resources.smart_tasks
import com.redpandaium.doflow.resources.widget_config_save
import com.redpandaium.doflow.resources.widget_config_title
import com.redpandaium.doflow.resources.widget_overdue_only
import com.redpandaium.doflow.ui.i18n.LocalAppLocale
import com.redpandaium.doflow.ui.theme.DoFlowTheme
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.stringResource
import org.koin.android.ext.android.inject

private data class WidgetListOption(
    val id: String,
    val title: String
)

class WidgetConfigureActivity : ComponentActivity() {
    private val projectRepository: ProjectRepository by inject()
    private val settingsRepository: SettingsRepository by inject()

    private var appWidgetId: Int = AppWidgetManager.INVALID_APPWIDGET_ID

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        DoFlowApplication.ensureKoinStarted(this)
        setResult(RESULT_CANCELED)

        appWidgetId = intent?.extras?.getInt(
            AppWidgetManager.EXTRA_APPWIDGET_ID,
            AppWidgetManager.INVALID_APPWIDGET_ID
        ) ?: AppWidgetManager.INVALID_APPWIDGET_ID

        if (appWidgetId == AppWidgetManager.INVALID_APPWIDGET_ID) {
            finish()
            return
        }

        setContent {
            val settings by settingsRepository.observeSettings().collectAsState(initial = AppSettings())
            val projects by projectRepository.observeActiveProjects().collectAsState(initial = emptyList())

            CompositionLocalProvider(*LocalAppLocale.provideValues(settings.language)) {
                DoFlowTheme(themeMode = settings.themeMode) {
                    val smartOptions = listOf(
                        WidgetListOption(SmartListType.MY_DAY.stableId, stringResource(Res.string.smart_my_day)),
                        WidgetListOption(SmartListType.IMPORTANT.stableId, stringResource(Res.string.smart_important)),
                        WidgetListOption(SmartListType.PLANNED.stableId, stringResource(Res.string.smart_planned)),
                        WidgetListOption(SmartListType.ASSIGNED_TO_ME.stableId, stringResource(Res.string.smart_assigned)),
                        WidgetListOption(SmartListType.TASKS.stableId, stringResource(Res.string.smart_tasks))
                    )
                    val customOptions = projects.map { WidgetListOption(it.id, it.name) }
                    val allOptions = smartOptions + customOptions

                    var selectedId by remember {
                        mutableStateOf(WidgetConfigStore.getSelectedListId(this@WidgetConfigureActivity, appWidgetId))
                    }
                    var overdueOnly by remember {
                        mutableStateOf(WidgetConfigStore.isOverdueOnly(this@WidgetConfigureActivity, appWidgetId))
                    }

                    Surface(modifier = Modifier.fillMaxSize().safeDrawingPadding()) {
                        Column(modifier = Modifier.fillMaxSize().padding(18.dp)) {
                            Text(
                                text = stringResource(Res.string.widget_config_title),
                                style = MaterialTheme.typography.titleLarge
                            )
                            Spacer(modifier = Modifier.height(12.dp))

                            LazyColumn(
                                modifier = Modifier.weight(1f),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                items(allOptions, key = { it.id }) { option ->
                                    Surface(
                                        shape = RoundedCornerShape(10.dp),
                                        color = if (selectedId == option.id) {
                                            MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f)
                                        } else {
                                            MaterialTheme.colorScheme.surfaceContainerLow
                                        },
                                        modifier = Modifier.fillMaxWidth().clickable { selectedId = option.id }
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            RadioButton(
                                                selected = selectedId == option.id,
                                                onClick = { selectedId = option.id }
                                            )
                                            Text(
                                                text = option.title,
                                                style = MaterialTheme.typography.bodyLarge,
                                                modifier = Modifier.padding(start = 8.dp)
                                            )
                                        }
                                    }
                                }
                            }

                            Spacer(modifier = Modifier.height(10.dp))

                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = MaterialTheme.colorScheme.surfaceContainerLow,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { overdueOnly = !overdueOnly }
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text(
                                        text = stringResource(Res.string.widget_overdue_only),
                                        style = MaterialTheme.typography.bodyLarge,
                                        modifier = Modifier.weight(1f).padding(end = 8.dp)
                                    )
                                    Switch(
                                        checked = overdueOnly,
                                        onCheckedChange = { overdueOnly = it }
                                    )
                                }
                            }

                            Spacer(modifier = Modifier.height(12.dp))

                            Button(
                                onClick = {
                                    val chosen = allOptions.firstOrNull { it.id == selectedId } ?: smartOptions.first()
                                    saveAndFinish(chosen.id, chosen.title, overdueOnly)
                                },
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(stringResource(Res.string.widget_config_save))
                            }
                        }
                    }
                }
            }
        }
    }

    private fun saveAndFinish(listId: String, listTitle: String, overdueOnly: Boolean) {
        WidgetConfigStore.saveSelection(this, appWidgetId, listId, listTitle, overdueOnly)
        lifecycleScope.launch {
            val updatedSpecific = runCatching {
                val glanceId = GlanceAppWidgetManager(applicationContext).getGlanceIdBy(appWidgetId)
                DoFlowGlanceWidget().update(applicationContext, glanceId)
                true
            }.getOrDefault(false)
            if (!updatedSpecific) {
                runCatching { DoFlowGlanceWidget().updateAll(applicationContext) }
            }
            val resultIntent = Intent().putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, appWidgetId)
            setResult(RESULT_OK, resultIntent)
            finish()
        }
    }
}
