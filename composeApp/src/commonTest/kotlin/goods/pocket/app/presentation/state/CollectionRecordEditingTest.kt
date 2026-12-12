@file:OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)

package goods.pocket.app.presentation.state

import goods.pocket.app.data.InMemoryCollectionRepository
import goods.pocket.app.domain.collection.CollectionEntry
import goods.pocket.app.domain.collection.CollectionEntryStatus
import goods.pocket.app.domain.collection.MarkPreorderReceivedUseCase
import goods.pocket.app.domain.collection.ReservationDetails
import goods.pocket.app.domain.service.AppClock
import goods.pocket.app.domain.service.IdGenerator
import goods.pocket.app.presentation.collection.editor.CollectionDraft
import goods.pocket.app.presentation.collection.editor.collectionEditorDraft
import goods.pocket.app.testing.CollectionFeatureFixture
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest

class CollectionRecordEditingTest {
    @Test
    fun switchingQuickAddToReservedUsesTheReservationStoreOnReceipt() = runTest {
        val repository = InMemoryCollectionRepository()
        val holder = CollectionFeatureFixture(
            repository,
            MarkPreorderReceivedUseCase(repository, clock),
            clock,
            ids,
            backgroundScope,
        )
        val owned = CollectionDraft(name = "Figure", category = "goods", purchaseStore = "Shop A")
        val reserved = owned.copy(
            status = CollectionEntryStatus.RESERVED,
            releaseDate = "2026-12-01",
            reservationStore = "Shop B",
        )

        holder.save(reserved) {}
        runCurrent()
        val saved = repository.getAllEntries().single()
        assertEquals(CollectionEntryStatus.RESERVED, saved.status)
        assertNull(saved.purchaseStore)
        assertEquals("Shop B", saved.reservationStore)

        holder.markReceived(saved.id) {}
        runCurrent()
        val received = repository.getAllEntries().single()
        assertEquals(saved.id, received.id)
        assertEquals(CollectionEntryStatus.OWNED, received.status)
        assertEquals("Shop B", received.purchaseStore)
        assertEquals(saved.reservationStore, received.reservationStore)
        assertEquals(clock.currentTimestamp(), received.reservation?.receivedAt)
    }

    @Test
    fun editingANotePreservesLegacySpendingDatesButRejectsChangedInvalidDates() = runTest {
        val owned = entry().copy(purchaseDate = "2026-02-30")
        val reserved = entry().copy(
            id = "reserved",
            status = CollectionEntryStatus.RESERVED,
            reservation = ReservationDetails(orderDate = " legacy "),
        )
        val repository = InMemoryCollectionRepository(listOf(owned, reserved))
        val holder = CollectionFeatureFixture(
            repository,
            MarkPreorderReceivedUseCase(repository, clock),
            clock,
            ids,
            backgroundScope,
        )
        runCurrent()
        for (original in listOf(owned, reserved)) {
            val draft = collectionEditorDraft(original).copy(note = "New memo")
            val invalid = draft.copy(purchaseDate = "2026-04-31", orderDate = "2026-04-31")
            holder.save(invalid, original.id) {}
            runCurrent()
            assertEquals(original, repository.getEntry(original.id))

            holder.save(draft, original.id) {}
            runCurrent()
            assertEquals(
                original.copy(note = "New memo", updatedAt = clock.currentTimestamp()),
                repository.getEntry(original.id),
            )
        }
    }

    @Test
    fun creationWaitsForSavedCurrencyPreferenceToLoad() = runTest {
        val repository = InMemoryCollectionRepository()
        val currency = MutableStateFlow<String?>(null)
        val holder =
            CollectionFeatureFixture(
                repository,
                MarkPreorderReceivedUseCase(repository, clock),
                clock,
                ids,
                backgroundScope,
                currency,
            )
        val draft = CollectionDraft(name = "Figure", category = "goods", price = "1000")
        holder.save(draft) {}
        runCurrent()
        assertEquals(emptyList(), repository.getAllEntries())
        currency.value = "JPY"
        holder.save(draft) {}
        runCurrent()
        assertEquals("JPY", repository.getAllEntries().single().currencyCode)
    }

    @Test
    fun editsAndClearsOwnedPriceDateLocationAndLinkWithoutLosingUneditedFields() = runTest {
        val original = entry()
        val repository = InMemoryCollectionRepository(listOf(original))
        val holder =
            CollectionFeatureFixture(
                repository,
                MarkPreorderReceivedUseCase(repository, clock),
                clock,
                ids,
                backgroundScope,
            )
        runCurrent()
        holder.save(
            collectionEditorDraft(original).copy(
                price = "0",
                purchaseDate = " 2026-09-12 ",
                storageLocationId = " Shelf B ",
                relatedLink = " https://example.com/item ",
            ),
            original.id,
        ) {}
        runCurrent()
        val saved = assertNotNull(repository.getEntry(original.id))
        assertEquals(0L, saved.purchasePrice)
        assertEquals("2026-09-12", saved.purchaseDate)
        assertEquals("Shelf B", saved.storageLocationId)
        assertEquals("https://example.com/item", saved.relatedLink)
        assertEquals(original.quantity, saved.quantity)
        assertEquals(original.createdAt, saved.createdAt)
        assertEquals(original.currencyCode, saved.currencyCode)
        holder.save(
            collectionEditorDraft(saved).copy(
                price = "",
                purchaseDate = "",
                storageLocationId = " ",
                relatedLink = "",
            ),
            original.id,
        ) {}
        runCurrent()
        val cleared = assertNotNull(repository.getEntry(original.id))
        assertNull(cleared.purchasePrice)
        assertNull(cleared.purchaseDate)
        assertNull(cleared.storageLocationId)
        assertNull(cleared.relatedLink)
    }

    @Test
    fun reservationAndReceivedPriceEditsPreserveShippingAndReceiptHistory() = runTest {
        for (status in CollectionEntryStatus.entries) {
            val reservation = ReservationDetails(
                orderDate = "2026-08-01",
                totalPrice = 12000L,
                shippingFee = 3000L,
                reservationNumber = "order-123",
                receivedAt = "2026-09-10T00:00:00Z".takeUnless {
                    status == CollectionEntryStatus.RESERVED
                },
            )
            val original = entry().copy(status = status, reservation = reservation)
            val repository = InMemoryCollectionRepository(listOf(original))
            val holder =
                CollectionFeatureFixture(
                    repository,
                    MarkPreorderReceivedUseCase(repository, clock),
                    clock,
                    ids,
                    backgroundScope,
                )
            runCurrent()
            holder.save(
                collectionEditorDraft(original).copy(
                    price = "24000",
                    orderDate = "2026-07-15",
                    purchaseStore = "New store",
                ),
                original.id,
            ) {
            }
            runCurrent()
            val saved = assertNotNull(repository.getEntry(original.id))
            assertEquals(24000L, saved.recordedPrice)
            val expectedStore = if (status == CollectionEntryStatus.RESERVED) {
                original.purchaseStore
            } else {
                "New store"
            }
            assertEquals(expectedStore, saved.purchaseStore)
            assertEquals(
                reservation.copy(
                    totalPrice = 24000L,
                    orderDate = if (status ==
                        CollectionEntryStatus.RESERVED
                    ) {
                        "2026-07-15"
                    } else {
                        reservation.orderDate
                    },
                ),
                saved.reservation,
            )
            assertEquals(original.purchasePrice, saved.purchasePrice)
            holder.save(
                collectionEditorDraft(saved).copy(price = "", orderDate = ""),
                original.id,
            ) {
            }
            runCurrent()
            val cleared = assertNotNull(repository.getEntry(original.id))
            assertNull(cleared.recordedPrice)
            assertEquals(3000L, cleared.reservation?.shippingFee)
            if (status == CollectionEntryStatus.RESERVED) assertNull(cleared.reservation?.orderDate)
        }
    }

    @Test
    fun explicitCreationDatesAreNotReplacedByTodayAndCurrencyUsesPreference() = runTest {
        val repository = InMemoryCollectionRepository()
        val currency = MutableStateFlow("USD")
        val holder =
            CollectionFeatureFixture(
                repository,
                MarkPreorderReceivedUseCase(repository, clock),
                clock,
                ids,
                backgroundScope,
                currency,
            )
        holder.save(
            CollectionDraft(
                name = "Figure",
                category = "goods",
                price = "1234",
                purchaseDate = "2025-12-31",
            ),
        ) {
        }
        runCurrent()
        val saved = repository.getAllEntries().single()
        assertEquals("2025-12-31", saved.purchaseDate)
        assertEquals("USD", saved.currencyCode)
        currency.value = "JPY"
        holder.save(collectionEditorDraft(saved).copy(price = "2000"), saved.id) {}
        runCurrent()
        assertEquals("USD", repository.getEntry(saved.id)?.currencyCode)
    }

    private fun entry() = CollectionEntry(
        id = "owned", name = "Figure", category = "goods", status = CollectionEntryStatus.OWNED,
        quantity = 3, purchasePrice = 12000L, purchaseDate = "2026-09-01", purchaseStore = "Store",
        releaseDate = "2026-12-01", reservationStore = "Reservation store",
        createdAt = "2026-08-01T00:00:00Z",
        updatedAt = "2026-09-01T00:00:00Z",
        currencyCode = "JPY",
    )

    private val clock = object : AppClock {
        override fun currentDate() = "2026-12-02"
        override fun currentTimestamp() = "2026-12-02T00:00:00Z"
    }
    private val ids = object : IdGenerator {
        override fun generate(prefix: String) = "$prefix-new"
    }
}
