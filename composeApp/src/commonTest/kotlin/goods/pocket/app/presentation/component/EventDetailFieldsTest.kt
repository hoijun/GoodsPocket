package goods.pocket.app.presentation.component

import goods.pocket.app.domain.collection.CollectionEntry
import goods.pocket.app.domain.collection.CollectionEntryStatus
import goods.pocket.app.domain.event.Event
import goods.pocket.app.domain.event.EventType
import goods.pocket.app.presentation.collection.CollectionUiState
import goods.pocket.app.presentation.events.detail.EventDetailField
import goods.pocket.app.presentation.events.detail.EventDetailFieldKind
import goods.pocket.app.presentation.events.detail.eventDetailFields
import kotlin.test.Test
import kotlin.test.assertEquals

class EventDetailFieldsTest {
    private val loaded = CollectionUiState(isLoading = false, hasLoaded = true)

    @Test
    fun absentOrBlankOptionalValuesLeaveOnlyTargetDate() {
        listOf(null, "", " \t\n").forEach { blank ->
            val event = event().copy(
                relatedEntryId = blank,
                locationOrStore = blank,
                memo = blank,
            )

            val fields = eventDetailFields(event, loaded)

            assertEquals(
                listOf(EventDetailField(EventDetailFieldKind.TARGET_DATE, event.targetDate)),
                fields,
            )
        }
    }

    @Test
    fun targetDateIsIncludedEvenWhenBlank() {
        val fields = eventDetailFields(event().copy(targetDate = ""), loaded)

        assertEquals(listOf(EventDetailField(EventDetailFieldKind.TARGET_DATE, "")), fields)
    }

    @Test
    fun populatedLocationAndMemoPreserveOriginalText() {
        val event = event().copy(
            locationOrStore = "  Store  ",
            memo = "  Bring receipt\nSecond line  ",
        )

        val fields = eventDetailFields(event, loaded)

        assertEquals(
            listOf(
                EventDetailField(EventDetailFieldKind.TARGET_DATE, event.targetDate),
                EventDetailField(EventDetailFieldKind.LOCATION, "  Store  "),
                EventDetailField(EventDetailFieldKind.MEMO, "  Bring receipt\nSecond line  "),
            ),
            fields,
        )
    }

    @Test
    fun linkedEntriesResolveNamesByIdInMetadataOrder() {
        val event = event().copy(relatedEntryId = "item")
        val entries =
            listOf(
                entry("other", "Unrelated"),
                entry("item", "Item name"),
                entry("preorder", "Preorder name"),
            )

        val fields = eventDetailFields(event, loaded.copy(entries = entries))

        assertEquals(
            listOf(
                EventDetailField(EventDetailFieldKind.TARGET_DATE, event.targetDate),
                EventDetailField(EventDetailFieldKind.RELATED_ITEM, "Item name"),
            ),
            fields,
        )
    }

    @Test
    fun missingLinkedEntriesFallBackToOriginalIds() {
        val event = event().copy(relatedEntryId = "missing-item")

        val collection = loaded.copy(entries = listOf(entry("other", "Unrelated")))
        val fields = eventDetailFields(event, collection)

        assertEquals(
            listOf(
                EventDetailField(EventDetailFieldKind.TARGET_DATE, event.targetDate),
                EventDetailField(EventDetailFieldKind.RELATED_ITEM, "missing-item"),
            ),
            fields,
        )
    }

    @Test
    fun unrelatedCachedItemsDoNotTurnAPendingOrFailedLinkIntoAnId() {
        val event = event().copy(relatedEntryId = "item")
        val collection = loaded.copy(entries = listOf(entry("other", "Unrelated")))
        val pending = collection.copy(isLoading = true)
        val failed = collection.copy(hasLoadFailure = true)

        assertEquals(
            EventDetailField(EventDetailFieldKind.RELATED_LOADING),
            eventDetailFields(event, pending)[1],
        )
        assertEquals(
            EventDetailField(EventDetailFieldKind.RELATED_LOAD_FAILED),
            eventDetailFields(event, failed)[1],
        )
        assertEquals(
            listOf(EventDetailField(EventDetailFieldKind.TARGET_DATE, event.targetDate)),
            eventDetailFields(event.copy(relatedEntryId = null), failed),
        )
    }

    @Test
    fun cachedPreorderKeepsItsNameAndLabelWhileReloadingOrAfterFailure() {
        val event = event().copy(relatedEntryId = "item")
        val preorder = entry("item", "Preorder name").copy(status = CollectionEntryStatus.RESERVED)
        val collection = loaded.copy(entries = listOf(preorder))
        val expected = EventDetailField(EventDetailFieldKind.RELATED_PREORDER, preorder.name)

        assertEquals(expected, eventDetailFields(event, collection.copy(isLoading = true))[1])
        assertEquals(expected, eventDetailFields(event, collection.copy(hasLoadFailure = true))[1])
    }

    private fun event() = Event(
        id = "event",
        title = "Release",
        eventType = EventType.RELEASE,
        targetDate = "2026-04-27",
        createdAt = "2026-04-01T00:00:00Z",
        updatedAt = "2026-04-01T00:00:00Z",
    )

    private fun entry(id: String, name: String) = CollectionEntry(
        id = id,
        name = name,
        category = "goods",
        status = CollectionEntryStatus.OWNED,
        createdAt = "2026-04-01T00:00:00Z",
        updatedAt = "2026-04-01T00:00:00Z",
    )
}
