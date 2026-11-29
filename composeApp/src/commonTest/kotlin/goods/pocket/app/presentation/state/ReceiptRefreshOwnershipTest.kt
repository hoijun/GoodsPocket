@file:OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)

package goods.pocket.app.presentation.state

import goods.pocket.app.data.InMemoryCollectionRepository
import goods.pocket.app.domain.collection.CollectionEntry
import goods.pocket.app.domain.collection.CollectionEntryStatus
import goods.pocket.app.domain.collection.CollectionRepository
import goods.pocket.app.domain.collection.MarkPreorderReceivedUseCase
import goods.pocket.app.domain.collection.ReservationDetails
import goods.pocket.app.domain.collection.ReservationResult
import goods.pocket.app.domain.service.AppClock
import goods.pocket.app.domain.service.IdGenerator
import goods.pocket.app.presentation.collection.CollectionStateHolder
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest

class ReceiptRefreshOwnershipTest {
    @Test
    fun failedRefreshKeepsItsOwnerUntilReadRetryThenAllowsAnotherReceipt() = runTest {
        val first = reservedEntry("receipt-first")
        val second = reservedEntry("receipt-second")
        val backing = InMemoryCollectionRepository(listOf(first, second))
        val receipts = mutableListOf<String>()
        var refreshFails = true
        val repository = object : CollectionRepository by backing {
            override fun observeEntries(): Flow<List<CollectionEntry>> = flow {
                emit(backing.getEntries())
                awaitCancellation()
            }

            override suspend fun receiveReservation(
                id: String,
                receivedAt: String,
                receivedDate: String,
            ): ReservationResult {
                receipts += id
                return backing.receiveReservation(id, receivedAt, receivedDate)
            }

            override suspend fun getEntry(id: String): CollectionEntry? {
                val entry = backing.getEntry(id)
                if (id == first.id && entry?.reservation?.receivedAt != null && refreshFails) {
                    error("Fixture receipt refresh unavailable")
                }
                return entry
            }
        }
        val holder = CollectionStateHolder(
            repository,
            MarkPreorderReceivedUseCase(repository, clock),
            clock,
            readOnlyIds,
            backgroundScope,
        )
        runCurrent()

        holder.markReceived(first.id) {}
        runCurrent()
        assertEquals(first.id, holder.state.value.receiptPendingId)
        assertTrue(holder.state.value.receiptRefresh.hasFailure)
        assertFalse(holder.state.value.canEdit(first.id))

        var secondCompletions = 0
        holder.markReceived(second.id) { secondCompletions++ }
        runCurrent()
        assertEquals(listOf(first.id), receipts)
        assertEquals(0, secondCompletions)
        assertEquals(first.id, holder.state.value.receiptPendingId)
        assertTrue(holder.state.value.receiptRefresh.hasFailure)
        assertFalse(holder.state.value.canEdit(first.id))
        assertEquals(CollectionEntryStatus.RESERVED, backing.getEntry(second.id)?.status)

        refreshFails = false
        holder.retryReceiptRefresh()
        runCurrent()
        assertEquals(listOf(first.id), receipts)
        assertNull(holder.state.value.receiptPendingId)
        assertFalse(holder.state.value.receiptRefresh.hasFailure)
        assertTrue(holder.state.value.canEdit(first.id))
        assertEquals(CollectionEntryStatus.OWNED, holder.state.value.entry(first.id)?.status)
        assertNotNull(holder.state.value.entry(first.id)?.reservation?.receivedAt)

        holder.markReceived(second.id) { secondCompletions++ }
        runCurrent()
        assertEquals(listOf(first.id, second.id), receipts)
        assertEquals(1, secondCompletions)
        assertNull(holder.state.value.receiptPendingId)
        assertEquals(CollectionEntryStatus.OWNED, holder.state.value.entry(second.id)?.status)
        assertEquals(CollectionEntryStatus.OWNED, backing.getEntry(first.id)?.status)
        assertEquals(CollectionEntryStatus.OWNED, backing.getEntry(second.id)?.status)
    }

    @Test
    fun heldRefreshCannotBeReplacedAndItsCompletionCannotUnlockAnotherRefresh() = runTest {
        val first = reservedEntry("receipt-first")
        val second = reservedEntry("receipt-second")
        val backing = InMemoryCollectionRepository(listOf(first, second))
        val releaseFirst = CompletableDeferred<Unit>()
        val releaseSecond = CompletableDeferred<Unit>()
        val receipts = mutableListOf<String>()
        val refreshed = mutableListOf<String>()
        val repository = object : CollectionRepository by backing {
            override fun observeEntries(): Flow<List<CollectionEntry>> = flow {
                emit(backing.getEntries())
                awaitCancellation()
            }

            override suspend fun receiveReservation(
                id: String,
                receivedAt: String,
                receivedDate: String,
            ): ReservationResult {
                receipts += id
                return backing.receiveReservation(id, receivedAt, receivedDate)
            }

            override suspend fun getEntry(id: String): CollectionEntry? {
                val entry = backing.getEntry(id)
                if (entry?.reservation?.receivedAt != null) {
                    refreshed += id
                    when (id) {
                        first.id -> releaseFirst.await()
                        second.id -> releaseSecond.await()
                    }
                }
                return entry
            }
        }
        val holder = CollectionStateHolder(
            repository,
            MarkPreorderReceivedUseCase(repository, clock),
            clock,
            readOnlyIds,
            backgroundScope,
        )
        runCurrent()

        holder.markReceived(first.id) {}
        runCurrent()
        assertEquals(first.id, holder.state.value.receiptPendingId)
        assertTrue(holder.state.value.receiptRefresh.isRunning)
        assertFalse(holder.state.value.canEdit(first.id))

        holder.markReceived(second.id) {}
        runCurrent()
        assertEquals(listOf(first.id), receipts)
        assertEquals(listOf(first.id), refreshed)
        assertEquals(first.id, holder.state.value.receiptPendingId)
        assertFalse(holder.state.value.canEdit(first.id))
        assertEquals(CollectionEntryStatus.RESERVED, backing.getEntry(second.id)?.status)

        releaseFirst.complete(Unit)
        runCurrent()
        assertNull(holder.state.value.receiptPendingId)
        assertTrue(holder.state.value.canEdit(first.id))
        assertEquals(CollectionEntryStatus.OWNED, holder.state.value.entry(first.id)?.status)

        holder.markReceived(second.id) {}
        runCurrent()
        assertEquals(listOf(first.id, second.id), receipts)
        assertEquals(listOf(first.id, second.id), refreshed)
        assertEquals(second.id, holder.state.value.receiptPendingId)
        assertTrue(holder.state.value.receiptRefresh.isRunning)
        assertFalse(holder.state.value.canEdit(second.id))

        holder.retryReceiptRefresh()
        runCurrent()
        assertEquals(second.id, holder.state.value.receiptPendingId)
        assertFalse(holder.state.value.canEdit(second.id))
        releaseSecond.complete(Unit)
        runCurrent()
        assertNull(holder.state.value.receiptPendingId)
        assertTrue(holder.state.value.canEdit(second.id))
        assertEquals(CollectionEntryStatus.OWNED, holder.state.value.entry(second.id)?.status)
        assertEquals(CollectionEntryStatus.OWNED, backing.getEntry(first.id)?.status)
        assertEquals(CollectionEntryStatus.OWNED, backing.getEntry(second.id)?.status)
    }

    private fun reservedEntry(id: String) = CollectionEntry(
        id = id,
        name = id,
        category = "goods",
        status = CollectionEntryStatus.RESERVED,
        releaseDate = "2026-10-08",
        reservationStore = "Fixture store",
        reservation = ReservationDetails(orderDate = "2026-09-30", totalPrice = 12000),
        createdAt = "2026-09-30T01:00:00Z",
        updatedAt = "2026-09-30T01:00:00Z",
    )

    private val clock = object : AppClock {
        override fun currentDate(): String = "2026-10-04"
        override fun currentTimestamp(): String = "2026-10-04T03:00:00Z"
    }

    private val readOnlyIds = object : IdGenerator {
        override fun generate(prefix: String): String = error("Receipt must preserve IDs")
    }
}
