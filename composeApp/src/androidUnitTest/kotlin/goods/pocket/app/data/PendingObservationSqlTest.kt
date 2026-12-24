@file:OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)

package goods.pocket.app.data

import app.cash.sqldelight.driver.jdbc.sqlite.JdbcSqliteDriver
import goods.pocket.app.data.local.CollectionLocalDataSource
import goods.pocket.app.data.local.EventLocalDataSource
import goods.pocket.app.data.local.GoodsPocketStore
import goods.pocket.app.data.repository.SqlCollectionRepository
import goods.pocket.app.data.repository.SqlEventRepository
import goods.pocket.app.db.GoodsPocketDatabase
import goods.pocket.app.domain.collection.CollectionEntry
import goods.pocket.app.domain.collection.CollectionEntryStatus
import goods.pocket.app.domain.collection.CollectionRepository
import goods.pocket.app.domain.collection.MarkPreorderReceivedUseCase
import goods.pocket.app.domain.collection.ReservationDetails
import goods.pocket.app.domain.event.Event
import goods.pocket.app.domain.event.EventRepository
import goods.pocket.app.domain.event.EventType
import goods.pocket.app.domain.service.AppClock
import goods.pocket.app.domain.service.IdGenerator
import goods.pocket.app.presentation.collection.editor.CollectionDraft
import goods.pocket.app.presentation.collection.editor.collectionEditorDraft
import goods.pocket.app.presentation.events.editor.EventDraft
import goods.pocket.app.testing.CollectionFeatureFixture
import goods.pocket.app.testing.EventFeatureFixture
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertTrue
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest

class PendingObservationSqlTest {
    @Test
    fun createdCollectionRemainsAvailableAfterAnOlderSnapshotWasQueued() = runTest {
        withDatabase { collections, _ ->
            val other = entry("other")
            collections.createEntry(other)
            val delivery = PendingSnapshotDelivery<CollectionEntry>()
            val repository = observingCollections(collections, delivery)
            val holder = collectionHolder(repository)
            runCurrent()

            delivery.arm()
            holder.save(collectionEditorDraft(other).copy(note = "Queued"), other.id) {}
            runCurrent()
            assertTrue(delivery.captured.isCompleted)
            var savedId: String? = null
            holder.save(CollectionDraft(name = "Created", category = "goods")) { savedId = it }
            runCurrent()
            val id = assertNotNull(savedId)
            val persisted = assertNotNull(collections.getEntry(id))
            assertEquals("Created", persisted.name)
            assertEquals(persisted, holder.state.value.entry(id))

            delivery.release.complete(Unit)
            runCurrent()

            assertEquals(persisted, holder.state.value.entry(id))
            delivery.assertFreshSnapshot()
        }
    }

    @Test
    fun collectionReeditingPreservesTheNameSavedAfterAnOlderSnapshotWasQueued() = runTest {
        withDatabase { collections, _ ->
            val first = entry("first")
            val other = entry("other")
            collections.createEntry(first)
            collections.createEntry(other)
            val delivery = PendingSnapshotDelivery<CollectionEntry>()
            val repository = observingCollections(collections, delivery)
            val holder = collectionHolder(repository)
            runCurrent()

            delivery.arm()
            holder.save(collectionEditorDraft(other).copy(note = "Queued"), other.id) {}
            runCurrent()
            assertTrue(delivery.captured.isCompleted)
            holder.save(collectionEditorDraft(first).copy(name = "Saved name"), first.id) {}
            runCurrent()
            assertEquals("Saved name", collections.getEntry(first.id)?.name)
            assertEquals("Saved name", holder.state.value.entry(first.id)?.name)

            delivery.release.complete(Unit)
            runCurrent()
            val reopened = assertNotNull(holder.state.value.entry(first.id))
            holder.save(collectionEditorDraft(reopened).copy(note = "Next edit"), first.id) {}
            runCurrent()

            val persisted = assertNotNull(collections.getEntry(first.id))
            assertEquals("Next edit", persisted.note)
            assertEquals("Saved name", persisted.name)
            assertEquals(persisted, holder.state.value.entry(first.id))
            delivery.assertFreshSnapshot()
        }
    }

    @Test
    fun eventReeditingPreservesTheTitleSavedAfterAnOlderSnapshotWasQueued() = runTest {
        withDatabase { _, events ->
            val first = event("first")
            val other = event("other")
            events.createEvent(first)
            events.createEvent(other)
            val delivery = PendingSnapshotDelivery<Event>()
            val repository = observingEvents(events, delivery)
            val holder = EventFeatureFixture(repository, clock, ids, backgroundScope)
            runCurrent()

            delivery.arm()
            holder.save(EventDraft("Other saved", other.targetDate), other.id) {}
            runCurrent()
            assertTrue(delivery.captured.isCompleted)
            holder.save(EventDraft("Saved title", first.targetDate), first.id) {}
            runCurrent()
            assertEquals("Saved title", events.getEvents().first { it.id == first.id }.title)
            assertEquals("Saved title", holder.state.value.event(first.id)?.title)

            delivery.release.complete(Unit)
            runCurrent()
            val reopened = assertNotNull(holder.state.value.event(first.id))
            holder.save(EventDraft(reopened.title, "2026-12-10"), first.id) {}
            runCurrent()

            val persisted = events.getEvents().first { it.id == first.id }
            assertEquals("2026-12-10", persisted.targetDate)
            assertEquals("Saved title", persisted.title)
            assertEquals(persisted, holder.state.value.event(first.id))
            delivery.assertFreshSnapshot()
        }
    }

    @Test
    fun receivedCollectionKeepsItsOwnedStatusAfterAnOlderSnapshotWasQueued() = runTest {
        withDatabase { collections, _ ->
            val reserved = entry("reserved").copy(
                status = CollectionEntryStatus.RESERVED,
                releaseDate = "2026-12-01",
                reservationStore = "Reservation shop",
                reservation = ReservationDetails(orderDate = "2026-11-01", totalPrice = 12000),
            )
            val other = entry("other")
            collections.createEntry(reserved)
            collections.createEntry(other)
            val delivery = PendingSnapshotDelivery<CollectionEntry>()
            val repository = observingCollections(collections, delivery)
            val holder = collectionHolder(repository)
            runCurrent()

            delivery.arm()
            holder.save(collectionEditorDraft(other).copy(note = "Queued"), other.id) {}
            runCurrent()
            assertTrue(delivery.captured.isCompleted)
            delivery.failNewSubscriptions = true
            holder.markReceived(reserved.id) {}
            runCurrent()
            val persisted = assertNotNull(collections.getEntry(reserved.id))
            assertEquals(CollectionEntryStatus.OWNED, persisted.status)
            assertEquals(clock.currentTimestamp(), persisted.reservation?.receivedAt)
            assertEquals(persisted, holder.state.value.entry(reserved.id))
            assertTrue(holder.state.value.hasLoadFailure)
            assertEquals(persisted, holder.state.value.entries.single { it.id == reserved.id })
            assertEquals("Queued", holder.state.value.entries.single { it.id == other.id }.note)

            delivery.release.complete(Unit)
            delivery.failNewSubscriptions = false
            holder.retryLoad()
            runCurrent()

            assertEquals(persisted, holder.state.value.entry(reserved.id))
            assertEquals(collections.getEntries(), holder.state.value.entries)
            assertEquals(reserved.reservation?.totalPrice, persisted.reservation?.totalPrice)
            delivery.assertFreshSnapshot()
        }
    }

    @Test
    fun failedFreshCollectionObservationKeepsTheSuccessfulSaveWithoutRepeatingItsWrite() = runTest {
        withDatabase { collections, _ ->
            val other = entry("other")
            collections.createEntry(other)
            val delivery = PendingSnapshotDelivery<CollectionEntry>()
            var saves = 0
            val repository = object : CollectionRepository by collections {
                override fun observeEntries(): Flow<List<CollectionEntry>> =
                    delivery.observe(collections.observeEntries())

                override suspend fun createEntryFromDraft(
                    entry: CollectionEntry,
                ): CollectionEntry? {
                    saves++
                    return collections.createEntryFromDraft(entry)
                }

                override suspend fun updateEntry(entry: CollectionEntry) {
                    saves++
                    collections.updateEntry(entry)
                }
            }
            val holder = collectionHolder(repository)
            runCurrent()
            delivery.arm()
            holder.save(collectionEditorDraft(other).copy(note = "Queued"), other.id) {}
            runCurrent()
            assertTrue(delivery.captured.isCompleted)
            delivery.failNewSubscriptions = true
            var savedId: String? = null
            holder.save(CollectionDraft(name = "Created", category = "goods")) { savedId = it }
            runCurrent()
            val id = assertNotNull(savedId)
            val persisted = assertNotNull(collections.getEntry(id))

            delivery.release.complete(Unit)
            runCurrent()
            assertEquals(persisted, holder.state.value.entry(id))
            assertEquals(persisted, holder.state.value.entries.single { it.id == id })
            assertTrue(holder.state.value.hasLoadFailure)
            assertFalse(holder.command.state.value.hasFailure)
            delivery.assertFreshSubscription()

            holder.retryLoad()
            holder.command.retry()
            runCurrent()

            assertEquals(2, saves)
            assertEquals(persisted, collections.getEntry(id))
            assertEquals(persisted, holder.state.value.entry(id))
            assertEquals(persisted, holder.state.value.entries.single { it.id == id })
            assertTrue(holder.state.value.hasLoadFailure)

            delivery.failNewSubscriptions = false
            holder.retryLoad()
            runCurrent()
            assertEquals(2, saves)
            assertEquals(persisted, holder.state.value.entry(id))
            assertEquals(collections.getEntries(), holder.state.value.entries)
            assertFalse(holder.state.value.hasLoadFailure)
        }
    }

    @Test
    fun failedFreshEventObservationKeepsTheSuccessfulEditWithoutRepeatingItsWrite() = runTest {
        withDatabase { _, events ->
            val first = event("first")
            val other = event("other")
            events.createEvent(first)
            events.createEvent(other)
            val delivery = PendingSnapshotDelivery<Event>()
            var edits = 0
            val repository = object : EventRepository by events {
                override fun observeEvents(): Flow<List<Event>> =
                    delivery.observe(events.observeEvents())

                override suspend fun updateEventDetails(event: Event): Event? {
                    edits++
                    return events.updateEventDetails(event)
                }
            }
            val holder = EventFeatureFixture(repository, clock, ids, backgroundScope)
            runCurrent()
            delivery.arm()
            holder.save(EventDraft("Other saved", other.targetDate), other.id) {}
            runCurrent()
            assertTrue(delivery.captured.isCompleted)
            delivery.failNewSubscriptions = true
            holder.save(EventDraft("Saved title", first.targetDate), first.id) {}
            runCurrent()
            val persisted = events.getEvents().first { it.id == first.id }
            assertEquals("Saved title", persisted.title)

            delivery.release.complete(Unit)
            runCurrent()
            assertEquals(persisted, holder.state.value.event(first.id))
            assertEquals(persisted, holder.state.value.events.single { it.id == first.id })
            assertTrue(holder.state.value.hasLoadFailure)
            assertFalse(holder.command.state.value.hasFailure)
            delivery.assertFreshSubscription()

            holder.retryLoad()
            holder.command.retry()
            runCurrent()

            assertEquals(2, edits)
            assertEquals(persisted, events.getEvents().first { it.id == first.id })
            assertEquals(persisted, holder.state.value.event(first.id))
            assertEquals(persisted, holder.state.value.events.single { it.id == first.id })
            assertTrue(holder.state.value.hasLoadFailure)

            delivery.failNewSubscriptions = false
            holder.retryLoad()
            runCurrent()
            assertEquals(2, edits)
            assertEquals(persisted, holder.state.value.event(first.id))
            assertEquals(events.getEvents(), holder.state.value.events)
            assertFalse(holder.state.value.hasLoadFailure)
        }
    }
}

private class PendingSnapshotDelivery<T> {
    val captured = CompletableDeferred<Unit>()
    val release = CompletableDeferred<Unit>()
    private val oldReadCanceled = CompletableDeferred<Unit>()
    private var isArmed = false
    private var subscriptions = 0
    private var blockedSubscription = 0
    private var deliveredSubscription = 0
    var failNewSubscriptions = false

    fun arm() {
        isArmed = true
    }

    fun observe(source: Flow<List<T>>): Flow<List<T>> = flow {
        val subscription = ++subscriptions
        if (failNewSubscriptions && captured.isCompleted) {
            error("Injected fresh observation failure")
        }
        source.collect { snapshot ->
            if (isArmed) {
                // The one queued read can belong to either the original or a restarted source.
                isArmed = false
                blockedSubscription = subscription
                captured.complete(Unit)
                try {
                    release.await()
                } catch (cancelled: CancellationException) {
                    oldReadCanceled.complete(Unit)
                    throw cancelled
                }
                emit(snapshot)
                error("Injected observation failure after the queued snapshot")
            }
            emit(snapshot)
            deliveredSubscription = subscription
        }
    }

    fun assertFreshSnapshot() {
        assertFreshSubscription()
        assertTrue(
            deliveredSubscription > blockedSubscription,
            "A post-write subscription must deliver a database snapshot",
        )
    }

    fun assertFreshSubscription() {
        assertTrue(oldReadCanceled.isCompleted, "The queued pre-write read must be canceled")
        assertTrue(subscriptions > blockedSubscription, "A post-write read subscription must start")
    }
}

private fun observingCollections(
    collections: SqlCollectionRepository,
    delivery: PendingSnapshotDelivery<CollectionEntry>,
): CollectionRepository = object : CollectionRepository by collections {
    override fun observeEntries(): Flow<List<CollectionEntry>> =
        delivery.observe(collections.observeEntries())
}

private fun observingEvents(
    events: SqlEventRepository,
    delivery: PendingSnapshotDelivery<Event>,
): EventRepository = object : EventRepository by events {
    override fun observeEvents(): Flow<List<Event>> = delivery.observe(events.observeEvents())
}

private fun TestScope.collectionHolder(repository: CollectionRepository): CollectionFeatureFixture =
    CollectionFeatureFixture(
        repository,
        MarkPreorderReceivedUseCase(repository, clock),
        clock,
        ids,
        backgroundScope,
    )

private suspend fun TestScope.withDatabase(
    block: suspend TestScope.(SqlCollectionRepository, SqlEventRepository) -> Unit,
) {
    val driver = JdbcSqliteDriver(JdbcSqliteDriver.IN_MEMORY)
    GoodsPocketDatabase.Schema.create(driver)
    val store = GoodsPocketStore({ driver }, StandardTestDispatcher(testScheduler))
    try {
        block(
            SqlCollectionRepository(
                CollectionLocalDataSource(store),
                StandardTestDispatcher(testScheduler),
            ),
            SqlEventRepository(EventLocalDataSource(store), StandardTestDispatcher(testScheduler)),
        )
    } finally {
        store.close().await()
    }
}

private fun entry(id: String): CollectionEntry = CollectionEntry(
    id = id,
    name = id,
    category = "goods",
    status = CollectionEntryStatus.OWNED,
    createdAt = clock.currentTimestamp(),
    updatedAt = clock.currentTimestamp(),
)

private fun event(id: String): Event = Event(
    id = id,
    title = id,
    targetDate = "2026-12-01",
    eventType = EventType.RELEASE,
    createdAt = clock.currentTimestamp(),
    updatedAt = clock.currentTimestamp(),
)

private val clock = object : AppClock {
    override fun currentDate(): String = "2026-11-29"
    override fun currentTimestamp(): String = "2026-11-29T09:00:00Z"
}

private val ids = object : IdGenerator {
    override fun generate(prefix: String): String = "$prefix-created"
}
