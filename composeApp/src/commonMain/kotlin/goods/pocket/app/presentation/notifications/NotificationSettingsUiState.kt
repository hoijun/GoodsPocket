package goods.pocket.app.presentation.notifications

import goods.pocket.app.domain.notification.NotificationPermission
import goods.pocket.app.domain.notification.NotificationPreferences

data class NotificationSettingsUiState(
    val preferences: NotificationPreferences = NotificationPreferences(),
    val permission: NotificationPermission = NotificationPermission.NOT_REQUESTED,
    val hasLoaded: Boolean = false,
    val isSaving: Boolean = false,
    val hasLoadFailure: Boolean = false,
    val hasSaveFailure: Boolean = false,
    val hasSettingsOpenFailure: Boolean = false,
    val hasSyncFailure: Boolean = false,
    val scheduledCount: Int = 0,
    val totalReminderCount: Int = 0,
    val schedulingLimit: Int = 0,
    val saveRevision: Int = 0,
)
