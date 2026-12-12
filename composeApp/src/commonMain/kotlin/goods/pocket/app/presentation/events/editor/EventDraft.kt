package goods.pocket.app.presentation.events.editor

import goods.pocket.app.domain.event.Event
import goods.pocket.app.domain.event.EventType
import goods.pocket.app.domain.service.isIsoCalendarDate

data class EventDraft(
    val title: String = "",
    val targetDate: String = "",
    val eventType: EventType = EventType.RELEASE,
    val locationOrStore: String = "",
    val memo: String = "",
    val relatedEntryId: String? = null,
) {
    companion object {
        fun fromEvent(event: Event): EventDraft = EventDraft(
            title = event.title,
            targetDate = event.targetDate,
            eventType = event.eventType,
            locationOrStore = event.locationOrStore.orEmpty(),
            memo = event.memo.orEmpty(),
            relatedEntryId = event.relatedEntryId,
        )
    }

    val canSubmit: Boolean
        get() = title.isNotBlank() && targetDate.trim().isIsoCalendarDate()

    internal fun toEvent(original: Event?, id: String, now: String): Event = Event(
        id = id,
        title = title.trim(),
        targetDate = targetDate.trim(),
        eventType = eventType,
        locationOrStore = locationOrStore.trim().ifBlank { null },
        memo = memo.trim().ifBlank { null },
        relatedEntryId = relatedEntryId,
        createdAt = original?.createdAt ?: now,
        updatedAt = now,
    )
}
