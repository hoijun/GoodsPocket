package goods.pocket.app.presentation.component

import goods.pocket.app.domain.collection.CollectionEntryStatus
import goods.pocket.app.domain.event.Event
import goods.pocket.app.domain.event.EventType
import goods.pocket.app.domain.service.isIsoCalendarDate

data class CollectionDraft(
    val name: String = "",
    val category: String = "",
    val status: CollectionEntryStatus = CollectionEntryStatus.OWNED,
    val seriesName: String = "",
    val characterName: String = "",
    val purchaseStore: String = "",
    val releaseDate: String = "",
    val reservationStore: String = "",
    val note: String = "",
    val price: String = "",
    val purchaseDate: String = "",
    val orderDate: String = "",
    val storageLocationId: String = "",
    val relatedLink: String = "",
) {
    val isReserved: Boolean
        get() = status == CollectionEntryStatus.RESERVED

    val priceAmount: Long?
        get() = price.trim().toLongOrNull()

    val isPriceValid: Boolean
        get() = price.isBlank() ||
            (price.trim().all { it in '0'..'9' } && priceAmount != null)

    val canSubmit: Boolean
        get() = name.isNotBlank() &&
            category.isNotBlank() &&
            isPriceValid &&
            (if (isReserved) orderDate else purchaseDate).let { date ->
                date.isBlank() || date.trim().isIsoCalendarDate()
            } &&
            (
                !isReserved ||
                    (reservationStore.isNotBlank() && releaseDate.trim().isIsoCalendarDate())
                )
}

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
}
