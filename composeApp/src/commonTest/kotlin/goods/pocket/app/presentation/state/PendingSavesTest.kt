@file:OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)

package goods.pocket.app.presentation.state

import goods.pocket.app.data.InMemoryCollectionRepository
import goods.pocket.app.domain.collection.CollectionEntry
import goods.pocket.app.domain.collection.CollectionEntryStatus
import goods.pocket.app.domain.collection.CollectionRepository
import goods.pocket.app.domain.collection.MarkPreorderReceivedUseCase
import goods.pocket.app.domain.event.Event
import goods.pocket.app.domain.event.EventRepository
import goods.pocket.app.domain.event.EventType
import goods.pocket.app.domain.service.AppClock
import goods.pocket.app.domain.service.IdGenerator
import goods.pocket.app.presentation.collection.editor.collectionEditorDraft
import goods.pocket.app.presentation.events.editor.EventDraft
import goods.pocket.app.testing.CollectionFeatureFixture
import goods.pocket.app.testing.EventFeatureFixture
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest

class PendingSavesTest {
    @Test
    fun collectionRetainsBothSuccessfulEditsAfterObservationFailure() = runTest {
        val first = entry("first")
        val second = entry("second")
        val backing = InMemoryCollectionRepository(listOf(first, second))
        val reads = SaveReadStream(listOf(first, second))
        val repository = object : CollectionRepository by backing {
            override fun observeEntries(): Flow<List<CollectionEntry>> = reads.observe()
        }
        val holder = CollectionFeatureFixture(
            repository,
            MarkPreorderReceivedUseCase(repository, clock),
            clock,
            ids,
            backgroundScope,
        )
        runCurrent()
        reads.fail()
        runCurrent()
        assertTrue(holder.state.value.hasLoaded)
        assertTrue(holder.state.value.hasLoadFailure)

        holder.save(collectionEditorDraft(first).copy(name = "First saved"), first.id) {}
        runCurrent()
        holder.save(collectionEditorDraft(second).copy(name = "Second saved"), second.id) {}
        runCurrent()

        val reopened = assertNotNull(holder.state.value.entry(first.id))
        assertEquals("First saved", reopened.name)
        assertEquals("Second saved", holder.state.value.entry(second.id)?.name)
        holder.save(collectionEditorDraft(reopened).copy(note = "New note"), first.id) {}
        runCurrent()
        assertEquals("First saved", backing.getEntry(first.id)?.name)
        assertEquals("New note", backing.getEntry(first.id)?.note)
        assertEquals("Second saved", backing.getEntry(second.id)?.name)
    }

    @Test
    fun eventsRetainBothSuccessfulEditsAfterObservationFailure() = runTest {
        val first = event("first")
        val second = event("second")
        val repository = SaveEvents(listOf(first, second))
        val holder = EventFeatureFixture(repository, clock, ids, backgroundScope)
        runCurrent()
        repository.reads.fail()
        runCurrent()
        assertTrue(holder.state.value.hasLoaded)
        assertTrue(holder.state.value.hasLoadFailure)

        holder.save(EventDraft("First saved", first.targetDate), first.id) {}
        runCurrent()
        holder.save(EventDraft("Second saved", second.targetDate), second.id) {}
        runCurrent()

        val reopened = assertNotNull(holder.state.value.event(first.id))
        assertEquals("First saved", reopened.title)
        assertEquals("Second saved", holder.state.value.event(second.id)?.title)
        holder.save(EventDraft(reopened.title, "2026-12-09"), first.id) {}
        runCurrent()
        assertEquals("First saved", repository.saved(first.id).title)
        assertEquals("2026-12-09", repository.saved(first.id).targetDate)
        assertEquals(first.memo, repository.saved(first.id).memo)
        assertEquals("Second saved", repository.saved(second.id).title)
    }

    @Test
    fun receiptRefreshDoesNotReplaceAnotherSuccessfulEdit() = runTest {
        val reserved = entry("reserved").copy(status = CollectionEntryStatus.RESERVED)
        val other = entry("other")
        val backing = InMemoryCollectionRepository(listOf(reserved, other))
        val reads = SaveReadStream(listOf(reserved, other))
        var refreshFails = true
        val repository = object : CollectionRepository by backing {
            override fun observeEntries(): Flow<List<CollectionEntry>> = reads.observe()

            override suspend fun getEntry(id: String): CollectionEntry? {
                val entry = backing.getEntry(id)
                if (refreshFails && entry?.reservation?.receivedAt != null) {
                    error("receipt read unavailable")
                }
                return entry
            }
        }
        val holder = CollectionFeatureFixture(
            repository,
            MarkPreorderReceivedUseCase(repository, clock),
            clock,
            ids,
            backgroundScope,
        )
        runCurrent()
        reads.fail()
        runCurrent()
        holder.markReceived(reserved.id) {}
        runCurrent()
        assertTrue(holder.state.value.receiptRefresh.hasFailure)
        holder.save(collectionEditorDraft(other).copy(name = "Other saved"), other.id) {}
        runCurrent()

        refreshFails = false
        holder.retryReceiptRefresh()
        runCurrent()

        assertEquals(CollectionEntryStatus.OWNED, holder.state.value.entry(reserved.id)?.status)
        assertNotNull(holder.state.value.entry(reserved.id)?.reservation?.receivedAt)
        assertEquals("Other saved", holder.state.value.entry(other.id)?.name)
        assertEquals("Other saved", backing.getEntry(other.id)?.name)
    }

    @Test
    fun deletingOneCollectionEntryRetainsOtherPendingEdits() = runTest {
        val first = entry("first")
        val second = entry("second")
        val backing = InMemoryCollectionRepository(listOf(first, second))
        val reads = SaveReadStream(listOf(first, second))
        val repository = object : CollectionRepository by backing {
            override fun observeEntries(): Flow<List<CollectionEntry>> = reads.observe()
        }
        val holder = CollectionFeatureFixture(
            repository,
            MarkPreorderReceivedUseCase(repository, clock),
            clock,
            ids,
            backgroundScope,
        )
        runCurrent()
        reads.fail()
        runCurrent()
        holder.save(collectionEditorDraft(first).copy(name = "First saved"), first.id) {}
        runCurrent()
        holder.save(collectionEditorDraft(second).copy(name = "Second saved"), second.id) {}
        runCurrent()

        holder.delete(first.id, reserved = false) {}
        runCurrent()

        assertNull(holder.state.value.entry(first.id))
        assertNull(backing.getEntry(first.id))
        assertEquals("Second saved", holder.state.value.entry(second.id)?.name)
        assertEquals("Second saved", backing.getEntry(second.id)?.name)
        assertTrue(holder.state.value.hasLoadFailure)
    }

    @Test
    fun deletingOneEventRetainsOtherPendingEdits() = runTest {
        val first = event("first")
        val second = event("second")
        val repository = SaveEvents(listOf(first, second))
        val holder = EventFeatureFixture(repository, clock, ids, backgroundScope)
        runCurrent()
        repository.reads.fail()
        runCurrent()
        holder.save(EventDraft("First saved", first.targetDate), first.id) {}
        runCurrent()
        holder.save(EventDraft("Second saved", second.targetDate), second.id) {}
        runCurrent()

        holder.delete(first.id) {}
        runCurrent()

        assertNull(holder.state.value.event(first.id))
        assertEquals(listOf("Second saved"), repository.getEvents().map { it.title })
        assertEquals("Second saved", holder.state.value.event(second.id)?.title)
        assertTrue(holder.state.value.hasLoadFailure)
    }

    @Test
    fun collectionReadRecoveryReplacesPendingValuesWithAuthoritativeSnapshot() = runTest {
        val first = entry("first")
        val second = entry("second")
        val backing = InMemoryCollectionRepository(listOf(first, second))
        val reads = SaveReadStream(listOf(first, second))
        val repository = object : CollectionRepository by backing {
            override fun observeEntries(): Flow<List<CollectionEntry>> = reads.observe()
        }
        val holder = CollectionFeatureFixture(
            repository,
            MarkPreorderReceivedUseCase(repository, clock),
            clock,
            ids,
            backgroundScope,
        )
        runCurrent()
        reads.fail()
        runCurrent()
        holder.save(collectionEditorDraft(first).copy(name = "First saved"), first.id) {}
        runCurrent()
        holder.save(collectionEditorDraft(second).copy(name = "Second saved"), second.id) {}
        runCurrent()

        val latest = assertNotNull(backing.getEntry(first.id)).copy(name = "Latest from storage")
        backing.updateEntry(latest)
        backing.deleteEntry(second.id)
        reads.publish(backing.getEntries())
        holder.retryLoad()
        runCurrent()

        assertEquals(latest, holder.state.value.entry(first.id))
        assertEquals(listOf(latest), holder.state.value.entries)
        assertNull(holder.state.value.entry(second.id))
        assertEquals(listOf(latest), backing.getEntries())
    }

    @Test
    fun eventReadRecoveryReplacesPendingValuesWithAuthoritativeSnapshot() = runTest {
        val first = event("first")
        val second = event("second")
        val repository = SaveEvents(listOf(first, second))
        val holder = EventFeatureFixture(repository, clock, ids, backgroundScope)
        runCurrent()
        repository.reads.fail()
        runCurrent()
        holder.save(EventDraft("First saved", first.targetDate), first.id) {}
        runCurrent()
        holder.save(EventDraft("Second saved", second.targetDate), second.id) {}
        runCurrent()

        val latest = repository.saved(first.id).copy(title = "Latest from storage")
        repository.updateEventDetails(latest)
        repository.deleteEvent(second.id)
        repository.reads.publish(repository.getEvents())
        holder.retryLoad()
        runCurrent()

        assertEquals(latest, holder.state.value.event(first.id))
        assertEquals(listOf(latest), holder.state.value.events)
        assertNull(holder.state.value.event(second.id))
        assertEquals(listOf(latest), repository.getEvents())
    }

    private val clock = object : AppClock {
        override fun currentDate(): String = "2026-11-29"

        override fun currentTimestamp(): String = "2026-11-29T03:00:00Z"
    }
    private val ids = object : IdGenerator {
        override fun generate(prefix: String): String = "$prefix-test"
    }

    private fun entry(id: String): CollectionEntry = CollectionEntry(
        id,
        id,
        "goods",
        CollectionEntryStatus.OWNED,
        createdAt = clock.currentTimestamp(),
        updatedAt = clock.currentTimestamp(),
    )

    private fun event(id: String): Event = Event(
        id,
        id,
        EventType.RELEASE,
        "2026-12-08",
        memo = "Preserved memo",
        createdAt = clock.currentTimestamp(),
        updatedAt = clock.currentTimestamp(),
    )
}

private class SaveReadStream<T>(initial: List<T>) {
    private val snapshots = MutableStateFlow(Result.success(initial))

    fun observe(): Flow<List<T>> = snapshots.map { it.getOrThrow() }

    fun fail() {
        snapshots.value = Result.failure(IllegalStateException("read unavailable"))
    }

    fun publish(values: List<T>) {
        snapshots.value = Result.success(values)
    }
}

private class SaveEvents(initial: List<Event>) : EventRepository {
    val reads = SaveReadStream(initial)
    private val events = initial.associateBy { it.id }.toMutableMap()

    fun saved(id: String): Event = events.getValue(id)

    override fun observeEvents(): Flow<List<Event>> = reads.observe()

    override suspend fun getEvents(): List<Event> = events.values.toList()

    override suspend fun createEvent(event: Event): Event? {
        val stored = events[event.id]
        if (stored != null) return stored.takeIf { it.matchesCreation(event) }
        storeEvent(event)
        return event
    }

    private fun storeEvent(event: Event) {
        events[event.id] = event
    }

    override suspend fun updateEventDetails(event: Event): Event? {
        val existing = events[event.id] ?: return null
        val updated = existing.copy(
            title = event.title,
            targetDate = event.targetDate,
            eventType = event.eventType,
            updatedAt = event.updatedAt,
        )
        storeEvent(updated)
        return updated
    }

    override suspend fun deleteEvent(id: String) {
        events.remove(id)
    }
}
