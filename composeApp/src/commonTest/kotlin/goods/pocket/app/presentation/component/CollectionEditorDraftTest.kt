package goods.pocket.app.presentation.component

import goods.pocket.app.domain.collection.CollectionEntry
import goods.pocket.app.domain.collection.CollectionEntryStatus
import goods.pocket.app.domain.collection.ReservationDetails
import goods.pocket.app.presentation.collection.editor.collectionEditorDraft
import goods.pocket.app.presentation.collection.editor.editableCollectionStatuses
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class CollectionEditorDraftTest {
    @Test
    fun `editor restores dates location and link and validates optional date inputs`() {
        val entry = CollectionEntry(
            id = "entry", name = "Figure", category = "goods",
            status = CollectionEntryStatus.OWNED,
            purchaseDate = "2026-02-12", storageLocationId = "Shelf A",
            relatedLink = "https://example.com/item",
            reservation = ReservationDetails(orderDate = "2026-01-02"),
            createdAt = "", updatedAt = "",
        )
        val draft = collectionEditorDraft(entry)
        assertEquals("2026-02-12", draft.purchaseDate)
        assertEquals("2026-01-02", draft.orderDate)
        assertEquals("Shelf A", draft.storageLocationId)
        assertEquals("https://example.com/item", draft.relatedLink)
        assertTrue(draft.canSubmit)
        assertTrue(draft.copy(purchaseDate = "").canSubmit)
        assertFalse(draft.copy(purchaseDate = "2026-02-30").canSubmit)
        val reserved = draft.copy(
            status = CollectionEntryStatus.RESERVED,
            releaseDate = "2026-12-01",
            reservationStore = "Store",
        )
        assertTrue(reserved.canSubmit)
        assertTrue(reserved.copy(orderDate = "").canSubmit)
        assertFalse(reserved.copy(orderDate = "2026-02-30").canSubmit)
    }

    @Test
    fun `editor initializes the recorded price for owned reserved and received entries`() {
        val owned = CollectionEntry(
            id = "priced",
            name = "Figure",
            category = "goods",
            status = CollectionEntryStatus.OWNED,
            purchasePrice = 12000L,
            createdAt = "2026-01-01",
            updatedAt = "2026-01-01",
        )
        assertEquals("12000", collectionEditorDraft(owned).price)
        val reserved = owned.copy(
            status = CollectionEntryStatus.RESERVED,
            reservation = ReservationDetails(totalPrice = 34000L),
        )
        assertEquals("34000", collectionEditorDraft(reserved).price)
        assertEquals(
            "34000",
            collectionEditorDraft(reserved.copy(status = CollectionEntryStatus.OWNED)).price,
        )
        assertEquals(
            "",
            collectionEditorDraft(reserved.copy(reservation = ReservationDetails())).price,
        )
        assertEquals("0", collectionEditorDraft(owned.copy(purchasePrice = 0L)).price)
    }

    @Test
    fun `reservation draft preserves store date and note and requires reservation fields`() {
        val entry = CollectionEntry(
            id = "reserved",
            name = "Reserved book",
            category = "book",
            status = CollectionEntryStatus.RESERVED,
            reservationStore = "Shop",
            releaseDate = "2026-10-01",
            note = "Keep packaging",
            createdAt = "2026-01-01",
            updatedAt = "2026-01-01",
        )
        val draft = collectionEditorDraft(entry)
        assertTrue(draft.isReserved)
        assertEquals("Shop", draft.reservationStore)
        assertEquals("2026-10-01", draft.releaseDate)
        assertEquals("Keep packaging", draft.note)
        assertTrue(draft.canSubmit)
        assertFalse(draft.copy(reservationStore = " ").canSubmit)
        assertFalse(draft.copy(releaseDate = " ").canSubmit)
    }

    @Test
    fun `owned and cleanup edits cannot convert into reservations`() {
        val expected = listOf(CollectionEntryStatus.OWNED, CollectionEntryStatus.PLANNED_CLEANUP)
        assertEquals(expected, editableCollectionStatuses(CollectionEntryStatus.OWNED))
        assertEquals(expected, editableCollectionStatuses(CollectionEntryStatus.PLANNED_CLEANUP))
        assertEquals(
            listOf(CollectionEntryStatus.RESERVED),
            editableCollectionStatuses(CollectionEntryStatus.RESERVED),
        )
    }

    @Test
    fun `draft starts with existing editable values and validates required fields`() {
        val entry = CollectionEntry(
            id = "owned",
            name = "Art book",
            category = "book",
            status = CollectionEntryStatus.OWNED,
            seriesName = "Series",
            characterName = "Character",
            purchaseStore = "Store",
            note = "Note",
            createdAt = "2026-01-01",
            updatedAt = "2026-01-01",
        )
        val draft = collectionEditorDraft(entry)
        assertEquals("Art book", draft.name)
        assertEquals("Series", draft.seriesName)
        assertEquals("Character", draft.characterName)
        assertEquals("Store", draft.purchaseStore)
        assertEquals("Note", draft.note)
        assertTrue(draft.canSubmit)
        assertFalse(draft.copy(name = " ").canSubmit)
        assertFalse(draft.copy(category = " ").canSubmit)
    }
}
