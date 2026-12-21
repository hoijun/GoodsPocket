package goods.pocket.app.testing

import goods.pocket.app.domain.notification.NotificationGateway
import goods.pocket.app.domain.notification.NotificationPermission
import goods.pocket.app.domain.notification.NotificationPreferences
import goods.pocket.app.domain.notification.NotificationPreferencesRepository
import goods.pocket.app.domain.notification.ReminderKind
import goods.pocket.app.domain.notification.ReminderTarget
import goods.pocket.app.domain.notification.ScheduledReminder
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.emptyFlow

/** Explicit isolated defaults for pre-existing feature tests; never requests native permission. */
class TestNotificationPreferences : NotificationPreferencesRepository {
    private val stored = MutableStateFlow(NotificationPreferences())
    override fun observe(): Flow<NotificationPreferences> = stored
    override suspend fun get(): NotificationPreferences = stored.value
    override suspend fun update(preferences: NotificationPreferences) {
        stored.value = preferences
    }
}

class TestNotificationGateway : NotificationGateway {
    override val openedTargets: Flow<ReminderTarget> = emptyFlow()
    override val schedulingLimit: Int = 64
    override fun timeZoneId(): String = "UTC"
    override suspend fun permission(): NotificationPermission = NotificationPermission.GRANTED
    override suspend fun requestPermission(): NotificationPermission =
        error("Native permission must not be requested in an unrelated feature test")
    override suspend fun cancelScheduled(kind: ReminderKind): Int = 0
    override suspend fun replaceScheduled(reminders: List<ScheduledReminder>) = Unit
    override suspend fun openSystemSettings() = Unit
}
