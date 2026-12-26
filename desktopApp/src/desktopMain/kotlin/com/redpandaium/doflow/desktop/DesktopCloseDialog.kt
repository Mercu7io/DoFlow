package com.redpandaium.doflow.desktop

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.redpandaium.doflow.domain.model.DesktopCloseBehavior
import com.redpandaium.doflow.resources.Res
import com.redpandaium.doflow.resources.desktop_close_body
import com.redpandaium.doflow.resources.desktop_close_exit
import com.redpandaium.doflow.resources.desktop_close_minimize
import com.redpandaium.doflow.resources.desktop_close_remember
import com.redpandaium.doflow.resources.desktop_close_title
import org.jetbrains.compose.resources.stringResource

enum class DesktopCloseAction {
    PROMPT_USER,
    MINIMIZE_TO_TRAY,
    EXIT_APP
}

fun resolveDesktopCloseAction(
    behavior: DesktopCloseBehavior,
    isOverlayVisible: Boolean
): DesktopCloseAction = when (behavior) {
    DesktopCloseBehavior.ASK -> DesktopCloseAction.PROMPT_USER
    DesktopCloseBehavior.MINIMIZE_TO_TRAY -> DesktopCloseAction.MINIMIZE_TO_TRAY
    DesktopCloseBehavior.EXIT ->
        if (isOverlayVisible) DesktopCloseAction.MINIMIZE_TO_TRAY else DesktopCloseAction.EXIT_APP
}

@Composable
fun DesktopCloseConfirmDialog(
    onChoose: (targetBehavior: DesktopCloseBehavior, rememberChoice: Boolean) -> Unit,
    onDismiss: () -> Unit
) {
    var rememberChoice by remember { mutableStateOf(true) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(Res.string.desktop_close_title)) },
        text = {
            Column {
                Text(
                    text = stringResource(Res.string.desktop_close_body),
                    style = MaterialTheme.typography.bodyMedium
                )
                Spacer(modifier = Modifier.height(12.dp))
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .clickable { rememberChoice = !rememberChoice }
                        .padding(vertical = 2.dp)
                ) {
                    Checkbox(
                        checked = rememberChoice,
                        onCheckedChange = { rememberChoice = it }
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                        text = stringResource(Res.string.desktop_close_remember),
                        style = MaterialTheme.typography.bodySmall
                    )
                }
            }
        },
        confirmButton = {
            Button(onClick = { onChoose(DesktopCloseBehavior.MINIMIZE_TO_TRAY, rememberChoice) }) {
                Text(stringResource(Res.string.desktop_close_minimize))
            }
        },
        dismissButton = {
            OutlinedButton(onClick = { onChoose(DesktopCloseBehavior.EXIT, rememberChoice) }) {
                Text(stringResource(Res.string.desktop_close_exit))
            }
        }
    )
}
