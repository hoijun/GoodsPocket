@file:OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)

package goods.pocket.app.presentation.state

import goods.pocket.app.data.InMemoryCollectionRepository
import goods.pocket.app.domain.collection.CollectionEntry
import goods.pocket.app.domain.collection.CollectionEntryStatus
import goods.pocket.app.domain.collection.CollectionRepository
import goods.pocket.app.domain.collection.MarkPreorderReceivedUseCase
import goods.pocket.app.domain.collection.ReservationDetails
import goods.pocket.app.domain.service.AppClock
import goods.pocket.app.presentation.collection.CollectionViewModel
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest

class ReceiptRefreshOwnershipTest {
    @Test
    fun receivingAnotherReservationDoesNotDependOnReadingTheFirstOneAgain() = runTest {
        val first = reservedEntry("receipt-first")
        val second = reservedEntry("receipt-second")
        val entries = listOf(first, second)
        val backing = InMemoryCollectionRepository(entries)
        val repository = object : CollectionRepository by backing {
            override fun observeEntries(): Flow<List<CollectionEntry>> = flow {
                if (backing.getEntries() != entries) error("List unavailable after receipt")
                emit(entries)
            }

            override suspend fun getEntry(id: String): CollectionEntry? {
                val entry = backing.getEntry(id)
                if (entry?.reservation?.receivedAt != null) error("Detail unavailable")
                return entry
            }
        }
        val holder = CollectionViewModel(
            repository,
            MarkPreorderReceivedUseCase(repository, clock),
            clock,
            backgroundScope,
        )
        runCurrent()

        val completed = mutableListOf<String>()
        holder.markReceived(first.id) { completed += first.id }
        runCurrent()
        holder.markReceived(second.id) { completed += second.id }
        runCurrent()

        assertEquals(listOf(first.id, second.id), completed)
        assertTrue(holder.state.value.hasLoadFailure)
        for (entry in entries) {
            val received = assertNotNull(backing.getEntry(entry.id))
            assertEquals(CollectionEntryStatus.OWNED, received.status)
            assertEquals(clock.currentTimestamp(), received.reservation?.receivedAt)
            assertEquals(received, holder.state.value.entry(entry.id))
        }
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
}
