package goods.pocket.app.presentation.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import goods.pocket.app.presentation.i18n.tr
import goods.pocket.app.presentation.state.CommandState
import goodspocket.composeapp.generated.resources.Res
import goodspocket.composeapp.generated.resources.action_cancel
import goodspocket.composeapp.generated.resources.action_retry
import goodspocket.composeapp.generated.resources.action_save
import goodspocket.composeapp.generated.resources.settings_currency_help
import goodspocket.composeapp.generated.resources.settings_currency_title
import goodspocket.composeapp.generated.resources.settings_date_format_title
import goodspocket.composeapp.generated.resources.settings_save_failed
import goodspocket.composeapp.generated.resources.settings_saving

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun SettingsFormatSheet(
    editor: SettingsFormatEditor,
    command: CommandState,
    onSelect: (String) -> Unit,
    onSave: () -> Unit,
    onRetry: () -> Unit,
    onDismiss: () -> Unit,
) {
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(
            skipPartiallyExpanded = true,
            confirmValueChange = { !command.isRunning },
        ),
        containerColor = Color.White,
        contentWindowInsets = { WindowInsets.safeDrawing },
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(
                text = tr(
                    when (editor.format) {
                        SettingsFormat.CURRENCY -> Res.string.settings_currency_title
                        SettingsFormat.DATE -> Res.string.settings_date_format_title
                    },
                ),
                style = MaterialTheme.typography.titleLarge,
            )
            if (editor.format == SettingsFormat.CURRENCY) {
                Text(
                    text = tr(Res.string.settings_currency_help),
                    style = MaterialTheme.typography.bodyMedium,
                )
            }
            Column(Modifier.fillMaxWidth().selectableGroup()) {
                editor.format.values.forEach { value ->
                    Row(
                        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
                            .selectable(
                                selected = editor.selectedValue == value,
                                enabled = !command.isRunning,
                                role = Role.RadioButton,
                                onClick = { onSelect(value) },
                            ),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        RadioButton(
                            selected = editor.selectedValue == value,
                            onClick = null,
                            enabled = !command.isRunning,
                        )
                        Text(value, modifier = Modifier.padding(start = 12.dp))
                    }
                }
            }
            if (command.hasFailure) {
                Text(tr(Res.string.settings_save_failed), color = MaterialTheme.colorScheme.error)
            }
            Button(
                onClick = if (command.hasFailure) onRetry else onSave,
                enabled = !command.isRunning,
                modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
            ) {
                Text(
                    tr(
                        when {
                            command.isRunning -> Res.string.settings_saving
                            command.hasFailure -> Res.string.action_retry
                            else -> Res.string.action_save
                        },
                    ),
                )
            }
            TextButton(
                onClick = onDismiss,
                enabled = !command.isRunning,
                modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
            ) {
                Text(tr(Res.string.action_cancel))
            }
        }
    }
}
