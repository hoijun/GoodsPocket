package goods.pocket.app.presentation.events.detail

import goods.pocket.app.domain.collection.CollectionEntryStatus
import goods.pocket.app.domain.event.Event
import goods.pocket.app.presentation.collection.CollectionUiState

internal enum class EventDetailFieldKind {
    TARGET_DATE,
    RELATED_PREORDER,
    RELATED_ITEM,
    RELATED_LOADING,
    RELATED_LOAD_FAILED,
    LOCATION,
    MEMO,
}

internal data class EventDetailField(val kind: EventDetailFieldKind, val value: String = "")

internal fun eventDetailFields(
    event: Event,
    collection: CollectionUiState,
): List<EventDetailField> = buildList {
    add(EventDetailField(EventDetailFieldKind.TARGET_DATE, event.targetDate))
    event.relatedEntryId?.takeIf { it.isNotBlank() }?.let { id ->
        val entry = collection.entry(id)
        val field = when {
            entry?.status == CollectionEntryStatus.RESERVED ->
                EventDetailField(EventDetailFieldKind.RELATED_PREORDER, entry.name)
            entry != null -> EventDetailField(EventDetailFieldKind.RELATED_ITEM, entry.name)
            collection.hasLoadFailure -> EventDetailField(EventDetailFieldKind.RELATED_LOAD_FAILED)
            collection.isLoading -> EventDetailField(EventDetailFieldKind.RELATED_LOADING)
            else -> EventDetailField(EventDetailFieldKind.RELATED_ITEM, id)
        }

        add(field)
    }
    event.locationOrStore?.takeIf { it.isNotBlank() }?.let { location ->
        add(EventDetailField(EventDetailFieldKind.LOCATION, location))
    }
    event.memo?.takeIf { it.isNotBlank() }?.let { memo ->
        add(EventDetailField(EventDetailFieldKind.MEMO, memo))
    }
}
