package goods.pocket.app.presentation.component

import androidx.compose.runtime.saveable.SaverScope
import goods.pocket.app.domain.collection.CollectionEntryStatus
import goods.pocket.app.domain.event.EventType
import goods.pocket.app.presentation.collection.editor.CollectionDraft
import goods.pocket.app.presentation.collection.editor.CollectionDraftSaver
import goods.pocket.app.presentation.events.editor.EventDraft
import goods.pocket.app.presentation.events.editor.EventDraftSaver
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull

class DraftSaveableTest {
    private val scope = SaverScope { it is String }

    @Test
    fun collectionDraftRestoresAllUnsavedFieldsIncludingReservationAndNote() {
        val draft = CollectionDraft(
            "Figure", "Category", CollectionEntryStatus.RESERVED, "Series", "Character",
            "Purchase store", "2026-12-31", "Reservation store", "First line\nSecond line",
        ).copy(
            price = "12000",
            purchaseDate = "2026-01-",
            orderDate = "2026-02-01",
            storageLocationId = "Shelf A",
            relatedLink = "https://example.com/item",
        )
        val saved = with(CollectionDraftSaver) { scope.save(draft) }
        assertEquals(draft, CollectionDraftSaver.restore(assertNotNull(saved)))
    }

    @Test
    fun collectionDraftFromBeforePriceInputRestoresWithAnEmptyPrice() {
        val old = listOf("Figure", "Category", "OWNED", "", "", "", "", "", "Memo")
        val restored = assertNotNull(CollectionDraftSaver.restore(old))
        assertEquals("", restored.price)
        assertEquals("Memo", restored.note)
    }

    @Test
    fun eventDraftRestoresTypeAndIncompleteInputsWithoutValidation() {
        val draft = EventDraft("Unfinished event", "2026-", EventType.PAYMENT_DUE)
        val saved = with(EventDraftSaver) { scope.save(draft) }
        assertEquals(draft, EventDraftSaver.restore(assertNotNull(saved)))
    }
}
