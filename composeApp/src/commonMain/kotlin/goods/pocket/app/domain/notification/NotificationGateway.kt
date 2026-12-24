package goods.pocket.app.domain.notification

import kotlinx.coroutines.flow.Flow

interface NotificationGateway {
    val openedTargets: Flow<ReminderTarget>
    val schedulingLimit: Int

    fun timeZoneId(): String
    suspend fun permission(): NotificationPermission
    suspend fun requestPermission(): NotificationPermission

    /** 안정적인 ID로 예약을 교체한다. 시간순으로 중복을 제거한 미래 알림을 [schedulingLimit]개까지 받는다. */
    suspend fun replaceScheduled(reminders: List<ScheduledReminder>)

    /** Removes only this kind and returns the number of app reminders still pending. */
    suspend fun cancelScheduled(kind: ReminderKind): Int

    suspend fun openSystemSettings()
}
