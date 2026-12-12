package goods.pocket.app.domain.event

import goods.pocket.app.domain.service.isIsoCalendarDate

data class Event(
    val id: String,
    val title: String,
    val eventType: EventType,
    val targetDate: String,
    val relatedEntryId: String? = null,
    val locationOrStore: String? = null,
    val memo: String? = null,
    val createdAt: String,
    val updatedAt: String,
) {
    fun matchesCreation(request: Event): Boolean =
        this == request.copy(createdAt = createdAt, updatedAt = updatedAt)
}

internal fun Event.isUpcomingOn(today: String): Boolean =
    targetDate >= today && targetDate.isIsoCalendarDate()

enum class EventType {
    RELEASE,
    PAYMENT_DUE,
    DELIVERY,
    OFFLINE_EVENT,
}
