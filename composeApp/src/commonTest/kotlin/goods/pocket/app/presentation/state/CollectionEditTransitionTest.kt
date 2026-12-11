package goods.pocket.app.presentation.state

import goods.pocket.app.data.InMemoryCollectionRepository
import goods.pocket.app.domain.collection.CollectionEntry
import goods.pocket.app.domain.collection.CollectionEntryStatus
import goods.pocket.app.domain.collection.MarkPreorderReceivedUseCase
import goods.pocket.app.domain.collection.ReservationDetails
import goods.pocket.app.domain.service.AppClock
import goods.pocket.app.domain.service.IdGenerator
import goods.pocket.app.presentation.collection.CollectionViewModel
import goods.pocket.app.presentation.collection.editor.CollectionDraft
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest

@OptIn(ExperimentalCoroutinesApi::class)
class CollectionEditTransitionTest {
    @Test
    fun stateHolderRejectsReservationConversionThroughOrdinaryEditing() = runTest {
        for (original in CollectionEntryStatus.entries) {
            val entry = CollectionEntry(
                id = original.name,
                name = "Figure",
                category = "goods",
                status = original,
                releaseDate = "2026-12-01",
                reservationStore = "Store",
                reservation = ReservationDetails(orderDate = "2026-11-01"),
                createdAt = "",
                updatedAt = "",
            )
            val repository = InMemoryCollectionRepository(listOf(entry))
            val clock = object : AppClock {
                override fun currentDate() = "2026-11-29"
                override fun currentTimestamp() = "2026-11-29T03:00:00Z"
            }
            val holder = CollectionViewModel(
                repository,
                MarkPreorderReceivedUseCase(repository, clock),
                clock,
                object : IdGenerator {
                    override fun generate(prefix: String) = prefix
                },
                backgroundScope,
            )
            runCurrent()
            for (target in CollectionEntryStatus.entries) {
                if ((original == CollectionEntryStatus.RESERVED) ==
                    (target == CollectionEntryStatus.RESERVED)
                ) {
                    continue
                }
                var succeeded = false
                holder.save(
                    CollectionDraft(
                        name = entry.name,
                        category = entry.category,
                        status = target,
                        releaseDate = entry.releaseDate.orEmpty(),
                        reservationStore = entry.reservationStore.orEmpty(),
                    ),
                    entry.id,
                ) { succeeded = true }
                runCurrent()
                assertFalse(succeeded)
                assertEquals(entry, repository.getEntry(entry.id))
                assertFalse(holder.command.state.value.hasFailure)
            }
        }
    }
}
