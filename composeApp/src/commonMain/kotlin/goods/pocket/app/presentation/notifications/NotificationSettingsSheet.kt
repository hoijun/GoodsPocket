package goods.pocket.app.presentation.notifications

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import goods.pocket.app.domain.notification.NotificationPermission
import goods.pocket.app.domain.notification.NotificationPreferences
import goods.pocket.app.presentation.component.EditorField
import goods.pocket.app.presentation.component.HandleOnlyBottomSheet
import goods.pocket.app.presentation.component.SheetDismissHeader
import goods.pocket.app.presentation.component.SheetFormBody
import goods.pocket.app.presentation.component.boundedDetailSheetHeight
import goods.pocket.app.presentation.designsystem.GoodsPocketVisualTokens
import goods.pocket.app.presentation.i18n.tr
import goodspocket.composeapp.generated.resources.Res
import goodspocket.composeapp.generated.resources.action_retry
import goodspocket.composeapp.generated.resources.action_save
import goodspocket.composeapp.generated.resources.notification_day_before
import goodspocket.composeapp.generated.resources.notification_day_of
import goodspocket.composeapp.generated.resources.notification_days_error
import goodspocket.composeapp.generated.resources.notification_days_help
import goodspocket.composeapp.generated.resources.notification_days_title
import goodspocket.composeapp.generated.resources.notification_events_help
import goodspocket.composeapp.generated.resources.notification_events_label
import goodspocket.composeapp.generated.resources.notification_hour_label
import goodspocket.composeapp.generated.resources.notification_load_failed
import goodspocket.composeapp.generated.resources.notification_loading
import goodspocket.composeapp.generated.resources.notification_minute_label
import goodspocket.composeapp.generated.resources.notification_open_system_settings
import goodspocket.composeapp.generated.resources.notification_permission_denied
import goodspocket.composeapp.generated.resources.notification_reservations_help
import goodspocket.composeapp.generated.resources.notification_reservations_label
import goodspocket.composeapp.generated.resources.notification_retry_sync
import goodspocket.composeapp.generated.resources.notification_save_failed
import goodspocket.composeapp.generated.resources.notification_saving
import goodspocket.composeapp.generated.resources.notification_schedule_limit
import goodspocket.composeapp.generated.resources.notification_settings_title
import goodspocket.composeapp.generated.resources.notification_status_both
import goodspocket.composeapp.generated.resources.notification_status_events
import goodspocket.composeapp.generated.resources.notification_status_load_failed
import goodspocket.composeapp.generated.resources.notification_status_off
import goodspocket.composeapp.generated.resources.notification_status_permission
import goodspocket.composeapp.generated.resources.notification_status_permission_needed
import goodspocket.composeapp.generated.resources.notification_status_reservations
import goodspocket.composeapp.generated.resources.notification_status_retry
import goodspocket.composeapp.generated.resources.notification_sync_failed
import goodspocket.composeapp.generated.resources.notification_system_delay
import goodspocket.composeapp.generated.resources.notification_time_error
import goodspocket.composeapp.generated.resources.notification_time_help
import goodspocket.composeapp.generated.resources.notification_time_title
import goodspocket.composeapp.generated.resources.notification_types_title

@Composable
fun NotificationSettingsSheet(
    state: NotificationSettingsUiState,
    onSave: (NotificationPreferences) -> Unit,
    onRetryLoad: () -> Unit,
    onRetrySave: () -> Unit,
    onRetrySync: () -> Unit,
    onOpenSystemSettings: () -> Unit,
    onDismiss: () -> Unit,
) {
    var draft by rememberSaveable(state.preferences, stateSaver = NotificationDraftSaver) {
        mutableStateOf(state.preferences)
    }
    var hourText by rememberSaveable(state.preferences) {
        mutableStateOf(state.preferences.hour.toString())
    }
    var minuteText by rememberSaveable(state.preferences) {
        mutableStateOf(state.preferences.minute.toString())
    }
    var submitted by remember { mutableStateOf<NotificationPreferences?>(null) }
    val hour = hourText.toIntOrNull()?.takeIf { it in 0..23 }
    val minute = minuteText.toIntOrNull()?.takeIf { it in 0..59 }
    val hasTimeError = hour == null || minute == null
    val hasDayError =
        (draft.reservationsEnabled || draft.eventsEnabled) && !draft.dayBefore && !draft.dayOf
    val isEditable = state.hasLoaded && !state.isSaving
    val canSave = isEditable && !hasTimeError && !hasDayError
    val submit: () -> Unit = {
        if (canSave) {
            val preferences = draft.copy(hour = hour, minute = minute)
            if (state.hasSaveFailure && submitted == preferences) {
                onRetrySave()
            } else {
                submitted = preferences
                onSave(preferences)
            }
        }
    }
    val background = Color(GoodsPocketVisualTokens.BACKGROUND)
    HandleOnlyBottomSheet(
        onDismissRequest = onDismiss,
        canDismiss = !state.isSaving,
        dragHandle = null,
        containerColor = background,
        scrimColor = Color.Black.copy(alpha = 0.48f),
        contentWindowInsets = { WindowInsets(0, 0, 0, 0) },
    ) {
        Column(
            Modifier.fillMaxWidth().height(boundedDetailSheetHeight(648.dp))
                .windowInsetsPadding(
                    WindowInsets.safeDrawing.only(
                        WindowInsetsSides.Horizontal + WindowInsetsSides.Bottom,
                    ),
                ),
        ) {
            SheetDismissHeader(title = tr(Res.string.notification_settings_title))
            SheetFormBody(
                topPadding = 1.dp,
                containerColor = background,
                verticalArrangement = Arrangement.spacedBy(13.dp),
                footer = {
                    if (state.hasSaveFailure) {
                        NotificationFeedback(
                            tr(Res.string.notification_save_failed),
                            Modifier.padding(20.dp),
                        )
                    }
                    Button(
                        onClick = submit,
                        enabled = canSave,
                        modifier = Modifier.fillMaxWidth()
                            .padding(
                                start = 20.dp,
                                end = 20.dp,
                                bottom = 11.dp,
                            ).heightIn(min = 48.dp),
                        shape = RoundedCornerShape(8.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = Color(GoodsPocketVisualTokens.PRIMARY),
                            disabledContainerColor = Color(0xFFFFCDB8),
                        ),
                    ) {
                        Text(
                            tr(
                                when {
                                    state.isSaving -> Res.string.notification_saving
                                    state.hasSaveFailure -> Res.string.action_retry
                                    else -> Res.string.action_save
                                },
                            ),
                            fontSize = 15.sp,
                            fontWeight = FontWeight.SemiBold,
                        )
                    }
                },
            ) {
                if (!state.hasLoaded || state.hasLoadFailure) {
                    Text(
                        tr(
                            if (state.hasLoadFailure) {
                                Res.string.notification_load_failed
                            } else {
                                Res.string.notification_loading
                            },
                        ),
                        modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                        style = MaterialTheme.typography.bodyMedium,
                    )
                    if (state.hasLoadFailure) {
                        TextButton(onClick = onRetryLoad, enabled = !state.isSaving) {
                            Text(tr(Res.string.action_retry))
                        }
                    }
                }
                if (state.hasLoaded) {
                    if (state.permission == NotificationPermission.DENIED) {
                        Text(
                            tr(Res.string.notification_permission_denied),
                            style = MaterialTheme.typography.bodyMedium,
                        )
                        TextButton(onClick = onOpenSystemSettings, enabled = !state.isSaving) {
                            Text(tr(Res.string.notification_open_system_settings))
                        }
                    }
                    if (state.hasSyncFailure) {
                        NotificationFeedback(tr(Res.string.notification_sync_failed))
                        TextButton(onClick = onRetrySync, enabled = !state.isSaving) {
                            Text(tr(Res.string.notification_retry_sync))
                        }
                    }
                    NotificationSectionTitle(tr(Res.string.notification_types_title))
                    NotificationToggle(
                        label = tr(Res.string.notification_reservations_label),
                        checked = draft.reservationsEnabled,
                        enabled = isEditable,
                        help = tr(Res.string.notification_reservations_help),
                        onChange = { draft = draft.copy(reservationsEnabled = it) },
                    )
                    NotificationToggle(
                        label = tr(Res.string.notification_events_label),
                        checked = draft.eventsEnabled,
                        enabled = isEditable,
                        help = tr(Res.string.notification_events_help),
                        onChange = { draft = draft.copy(eventsEnabled = it) },
                    )
                    NotificationSectionTitle(tr(Res.string.notification_days_title))
                    NotificationToggle(
                        label = tr(Res.string.notification_day_before),
                        checked = draft.dayBefore,
                        enabled = isEditable,
                        onChange = { draft = draft.copy(dayBefore = it) },
                    )
                    NotificationToggle(
                        label = tr(Res.string.notification_day_of),
                        checked = draft.dayOf,
                        enabled = isEditable,
                        onChange = { draft = draft.copy(dayOf = it) },
                    )
                    NotificationHelp(tr(Res.string.notification_days_help))
                    if (hasDayError) NotificationFeedback(tr(Res.string.notification_days_error))
                    NotificationSectionTitle(tr(Res.string.notification_time_title))
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        Column(Modifier.weight(1f)) {
                            EditorField(
                                value = hourText,
                                label = tr(Res.string.notification_hour_label),
                                onValueChange = { hourText = it },
                                enabled = isEditable,
                                keyboardType = KeyboardType.Number,
                            )
                        }
                        Column(Modifier.weight(1f)) {
                            EditorField(
                                value = minuteText,
                                label = tr(Res.string.notification_minute_label),
                                onValueChange = { minuteText = it },
                                enabled = isEditable,
                                keyboardType = KeyboardType.Number,
                            )
                        }
                    }
                    if (hasTimeError) NotificationFeedback(tr(Res.string.notification_time_error))
                    NotificationHelp(tr(Res.string.notification_time_help))
                    NotificationHelp(tr(Res.string.notification_system_delay))
                    if (!state.hasSyncFailure &&
                        state.totalReminderCount > state.schedulingLimit &&
                        state.schedulingLimit > 0
                    ) {
                        NotificationHelp(
                            tr(
                                Res.string.notification_schedule_limit,
                                state.totalReminderCount,
                                state.scheduledCount,
                                state.schedulingLimit,
                            ),
                        )
                    }
                }
            }
        }
    }
}

private val NotificationDraftSaver: Saver<NotificationPreferences, Any> = listSaver(
    save = { preferences ->
        listOf(
            preferences.reservationsEnabled,
            preferences.eventsEnabled,
            preferences.dayBefore,
            preferences.dayOf,
            preferences.hour,
            preferences.minute,
        )
    },
    restore = { values ->
        NotificationPreferences(
            reservationsEnabled = values[0] as Boolean,
            eventsEnabled = values[1] as Boolean,
            dayBefore = values[2] as Boolean,
            dayOf = values[3] as Boolean,
            hour = values[4] as Int,
            minute = values[5] as Int,
        )
    },
)

@Composable
fun notificationSettingsStatus(state: NotificationRuntimeState): String {
    val preferences = state.preferences
    val enabled = preferences.reservationsEnabled || preferences.eventsEnabled
    return tr(
        when {
            state.hasLoadFailure -> Res.string.notification_status_load_failed
            !state.hasLoaded -> Res.string.notification_loading
            state.permission == NotificationPermission.DENIED ->
                Res.string.notification_status_permission
            state.hasSyncFailure -> Res.string.notification_status_retry
            enabled && state.permission != NotificationPermission.GRANTED ->
                Res.string.notification_status_permission_needed
            preferences.reservationsEnabled && preferences.eventsEnabled ->
                Res.string.notification_status_both
            preferences.reservationsEnabled -> Res.string.notification_status_reservations
            preferences.eventsEnabled -> Res.string.notification_status_events
            else -> Res.string.notification_status_off
        },
    )
}

@Composable
private fun NotificationToggle(
    label: String,
    checked: Boolean,
    enabled: Boolean,
    help: String? = null,
    onChange: (Boolean) -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
            .toggleable(
                value = checked,
                enabled = enabled,
                role = Role.Switch,
                onValueChange = onChange,
            ),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Column(Modifier.weight(1f)) {
            Text(label, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
            if (help != null) NotificationHelp(help)
        }
        Switch(checked = checked, onCheckedChange = null, enabled = enabled)
    }
}

@Composable
private fun NotificationSectionTitle(title: String) {
    Text(title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
}

@Composable
private fun NotificationHelp(text: String) {
    Text(
        text,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        style = MaterialTheme.typography.bodySmall,
    )
}

@Composable
private fun NotificationFeedback(text: String, modifier: Modifier = Modifier) {
    Text(
        text,
        modifier = modifier.semantics { liveRegion = LiveRegionMode.Polite },
        color = MaterialTheme.colorScheme.error,
        style = MaterialTheme.typography.bodyMedium,
    )
}
