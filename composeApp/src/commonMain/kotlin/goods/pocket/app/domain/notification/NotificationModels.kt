package goods.pocket.app.domain.notification

data class NotificationPreferences(
    val reservationsEnabled: Boolean = false,
    val eventsEnabled: Boolean = false,
    val dayBefore: Boolean = true,
    val dayOf: Boolean = true,
    val hour: Int = 9,
    val minute: Int = 0,
) {
    val isEnabled: Boolean get() = reservationsEnabled || eventsEnabled
    val isValid: Boolean
        get() = hour in 0..23 && minute in 0..59 && (!isEnabled || dayBefore || dayOf)
}

enum class NotificationPermission { NOT_REQUESTED, GRANTED, DENIED }

enum class ReminderKind { RESERVATION, EVENT }

data class ReminderTarget(val kind: ReminderKind, val id: String)

data class ScheduledReminder(
    val id: String,
    val target: ReminderTarget,
    val title: String,
    val body: String,
    val scheduledDate: String,
    val hour: Int,
    val minute: Int,
    val triggerAtMillis: Long,
)

class NotificationFailure(cause: Throwable) : Exception(cause)
