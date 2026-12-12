package goods.pocket.app.presentation.editor

import goods.pocket.app.domain.collection.CollectionEntry
import goods.pocket.app.domain.collection.CollectionEntryStatus
import goods.pocket.app.domain.collection.ReservationDetails
import goods.pocket.app.domain.event.Event
import goods.pocket.app.domain.event.EventType
import goods.pocket.app.presentation.collection.editor.collectionEditorDraft
import goods.pocket.app.presentation.collection.editor.toEntry
import goods.pocket.app.presentation.events.editor.EventDraft
import kotlin.test.Test
import kotlin.test.assertEquals

class EditorDraftMappingTest {
    @Test
    fun receivedEntryEditsPurchaseDateAndReservationPriceWithoutRewritingOrderHistory() {
        val reservation = ReservationDetails(
            orderDate = " legacy ",
            totalPrice = 1200,
            receivedAt = "2026-05-01T00:00:00Z",
        )
        val original = CollectionEntry(
            id = "figure",
            name = "Figure",
            category = "goods",
            status = CollectionEntryStatus.OWNED,
            purchaseDate = "2026-05-01",
            purchasePrice = 900,
            reservation = reservation,
            reservationStore = "Original shop",
            createdAt = "2026-02-01T00:00:00Z",
            updatedAt = "2026-05-01T00:00:00Z",
        )
        val draft = collectionEditorDraft(original).copy(
            purchaseDate = " 2026-05-02 ",
            price = " 1300 ",
            orderDate = "",
            reservationStore = "",
        )
        val now = "2026-05-03T00:00:00Z"

        val saved = draft.toEntry(
            original = original,
            id = original.id,
            currencyCode = original.currencyCode,
            now = now,
        )

        assertEquals(
            original.copy(
                purchaseDate = "2026-05-02",
                reservation = reservation.copy(totalPrice = 1300),
                updatedAt = now,
            ),
            saved,
        )
    }

    @Test
    fun eventEditTrimsTextAndClearsBlankFieldsWhileKeepingTheLinkAndCreationTime() {
        val original = Event(
            id = "event",
            title = "Delivery",
            eventType = EventType.DELIVERY,
            targetDate = "2026-05-04",
            relatedEntryId = "figure",
            memo = "Old memo",
            createdAt = "2026-02-01T00:00:00Z",
            updatedAt = "2026-05-01T00:00:00Z",
        )
        val draft = EventDraft.fromEvent(original).copy(
            title = " New delivery ",
            locationOrStore = " Shop ",
            memo = " ",
        )
        val now = "2026-05-03T00:00:00Z"

        val saved = draft.toEvent(original = original, id = original.id, now = now)

        assertEquals(
            original.copy(
                title = "New delivery",
                locationOrStore = "Shop",
                memo = null,
                updatedAt = now,
            ),
            saved,
        )
    }
}
