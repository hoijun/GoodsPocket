package goods.pocket.app.domain.notification

data class ReminderMessages(
    val reservationTitle: String,
    val eventTitle: String,
    val reservationBefore: String,
    val reservationToday: String,
    val eventBefore: String,
    val eventToday: String,
)
