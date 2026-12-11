package goods.pocket.app.domain.notification

import kotlinx.coroutines.flow.Flow

interface NotificationGateway {
    val openedTargets: Flow<ReminderTarget>
    val schedulingLimit: Int

    fun timeZoneId(): String
    suspend fun permission(): NotificationPermission
    suspend fun requestPermission(): NotificationPermission

    /** Reconciles the complete desired future set; stable IDs replace existing requests. */
    suspend fun replaceScheduled(reminders: List<ScheduledReminder>)
    fun openSystemSettings()
}
