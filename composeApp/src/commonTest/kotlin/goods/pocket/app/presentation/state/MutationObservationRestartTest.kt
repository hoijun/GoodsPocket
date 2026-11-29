@file:OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)

package goods.pocket.app.presentation.state

import goods.pocket.app.data.InMemoryCollectionRepository
import goods.pocket.app.domain.collection.CollectionEntry
import goods.pocket.app.domain.collection.CollectionEntryStatus
import goods.pocket.app.domain.collection.CollectionRepository
import goods.pocket.app.domain.collection.MarkPreorderReceivedUseCase
import goods.pocket.app.domain.service.AppClock
import goods.pocket.app.domain.service.IdGenerator
import goods.pocket.app.presentation.collection.CollectionStateHolder
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest

class MutationObservationRestartTest {
    @Test
    fun successfulDeleteCancelsTheOldReadBeforeItCanPublishItsDelayedSnapshot() = runTest {
        val entry = CollectionEntry(
            id = "delayed-entry",
            name = "Fixture entry",
            category = "goods",
            status = CollectionEntryStatus.OWNED,
            createdAt = clock.currentTimestamp(),
            updatedAt = clock.currentTimestamp(),
        )
        val backing = InMemoryCollectionRepository(listOf(entry))
        val releaseOldSnapshot = CompletableDeferred<Unit>()
        var subscriptions = 0
        var oldReadCancelled = false
        val repository = object : CollectionRepository by backing {
            override fun observeEntries(): Flow<List<CollectionEntry>> = flow {
                val subscription = ++subscriptions
                val snapshot = backing.getEntries()
                emit(snapshot)
                if (subscription == 1) {
                    try {
                        releaseOldSnapshot.await()
                        emit(snapshot)
                    } finally {
                        oldReadCancelled = true
                    }
                } else {
                    awaitCancellation()
                }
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
        assertEquals(listOf(entry), holder.state.value.entries)

        holder.delete(entry.id, reserved = false) {}
        runCurrent()

        assertTrue(oldReadCancelled)
        assertEquals(2, subscriptions)
        assertTrue(holder.state.value.entries.isEmpty())
        assertNull(holder.state.value.entry(entry.id))
        releaseOldSnapshot.complete(Unit)
        runCurrent()
        assertTrue(holder.state.value.entries.isEmpty())
        assertNull(holder.state.value.entry(entry.id))
        assertNull(backing.getEntry(entry.id))
    }

    private val clock = object : AppClock {
        override fun currentDate(): String = "2026-10-04"
        override fun currentTimestamp(): String = "2026-10-04T03:00:00Z"
    }

    private val readOnlyIds = object : IdGenerator {
        override fun generate(prefix: String): String = error("Deletion must not generate IDs")
    }
}
