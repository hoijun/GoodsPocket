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
import goods.pocket.app.domain.collection.ReceiptResult
import goods.pocket.app.domain.collection.ReservationDetails
import goods.pocket.app.domain.collection.ReservationResult
import goods.pocket.app.domain.event.Event
import goods.pocket.app.domain.event.EventRepository
import goods.pocket.app.domain.event.EventType
import goods.pocket.app.domain.service.AppClock
import goods.pocket.app.domain.service.IdGenerator
import goods.pocket.app.testing.CollectionFeatureFixture
import goods.pocket.app.testing.EventFeatureFixture
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest

class MutationReadRecoverySqlTest {
    @Test
    fun successfulEntryDeleteStaysAbsentWhenObservationFailsAndRecovers() = runTest {
        val driver = JdbcSqliteDriver(JdbcSqliteDriver.IN_MEMORY)
        try {
            GoodsPocketDatabase.Schema.create(driver)
            val store = GoodsPocketStore({ driver }, StandardTestDispatcher(testScheduler))
            val backing =
                SqlCollectionRepository(
                    CollectionLocalDataSource(store),
                    StandardTestDispatcher(testScheduler),
                )
            val events =
                SqlEventRepository(
                    EventLocalDataSource(store),
                    StandardTestDispatcher(testScheduler),
                )
            val entry = fixtureEntry().copy(status = CollectionEntryStatus.OWNED)
            backing.createEntry(entry)
            events.createEvent(fixtureEvent().copy(relatedEntryId = entry.id))
            val outage = ReadOutage(backing::observeEntries)
            var deletes = 0
            val repository = object : CollectionRepository by backing {
                override fun observeEntries(): Flow<List<CollectionEntry>> = outage.observe()
                override suspend fun deleteEntry(id: String) {
                    deletes++
                    backing.deleteEntry(id)
                }
            }
            val holder = CollectionFeatureFixture(
                repository,
                MarkPreorderReceivedUseCase(repository, clock),
                clock,
                readOnlyIds,
                backgroundScope,
            )
            runCurrent()
            assertNotNull(holder.state.value.entry(entry.id))
            assertTrue(holder.state.value.hasLoadFailure)

            var completions = 0
            holder.deleteEntry(entry.id) { completions++ }
            runCurrent()

            assertEquals(1, completions)
            assertEquals(1, deletes)
            assertTrue(holder.state.value.entries.isEmpty())
            assertNull(holder.state.value.entry(entry.id))
            assertFalse(holder.state.value.command.hasFailure)
            assertNull(backing.getEntry(entry.id))
            assertNull(events.getEvents().single().relatedEntryId)

            outage.isRecovered = true
            holder.retryLoad()
            runCurrent()
            assertTrue(holder.state.value.entries.isEmpty())
            assertNull(holder.state.value.entry(entry.id))
            assertFalse(holder.state.value.hasLoadFailure)
            assertEquals(1, deletes)
        } finally {
            driver.close()
        }
    }

    @Test
    fun successfulReservationCancelStaysHiddenWhenObservationFailsAndRecovers() = runTest {
        val driver = JdbcSqliteDriver(JdbcSqliteDriver.IN_MEMORY)
        try {
            GoodsPocketDatabase.Schema.create(driver)
            val backing =
                SqlCollectionRepository(
                    CollectionLocalDataSource(
                        GoodsPocketStore({
                            driver
                        }, StandardTestDispatcher(testScheduler)),
                    ),
                    StandardTestDispatcher(testScheduler),
                )
            val entry = fixtureEntry()
            backing.createEntry(entry)
            val outage = ReadOutage(backing::observeEntries)
            var cancellations = 0
            val repository = object : CollectionRepository by backing {
                override fun observeEntries(): Flow<List<CollectionEntry>> = outage.observe()
                override suspend fun cancelReservation(
                    id: String,
                    canceledAt: String,
                ): ReservationResult {
                    cancellations++
                    return backing.cancelReservation(id, canceledAt)
                }
            }
            val holder = CollectionFeatureFixture(
                repository,
                MarkPreorderReceivedUseCase(repository, clock),
                clock,
                readOnlyIds,
                backgroundScope,
            )
            runCurrent()
            assertNotNull(holder.state.value.entry(entry.id))

            holder.cancelReservation(entry.id) {}
            runCurrent()

            assertTrue(holder.state.value.entries.isEmpty())
            assertNull(holder.state.value.entry(entry.id))
            assertFalse(holder.state.value.command.hasFailure)
            val archived = assertNotNull(backing.getEntry(entry.id))
            assertEquals(clock.currentTimestamp(), archived.canceledAt)
            assertEquals(entry.reservation, archived.reservation)
            assertTrue(backing.getEntries().isEmpty())
            assertEquals(listOf(archived), backing.getAllEntries())

            outage.isRecovered = true
            holder.retryLoad()
            runCurrent()
            assertTrue(holder.state.value.entries.isEmpty())
            assertNull(holder.state.value.entry(entry.id))
            assertFalse(holder.state.value.hasLoadFailure)
            assertEquals(1, cancellations)
        } finally {
            driver.close()
        }
    }

    @Test
    fun successfulEventDeleteStaysAbsentWhenObservationFailsAndRecovers() = runTest {
        val driver = JdbcSqliteDriver(JdbcSqliteDriver.IN_MEMORY)
        try {
            GoodsPocketDatabase.Schema.create(driver)
            val backing =
                SqlEventRepository(
                    EventLocalDataSource(
                        GoodsPocketStore({
                            driver
                        }, StandardTestDispatcher(testScheduler)),
                    ),
                    StandardTestDispatcher(testScheduler),
                )
            val event = fixtureEvent()
            backing.createEvent(event)
            val outage = ReadOutage(backing::observeEvents)
            var deletes = 0
            val repository = object : EventRepository by backing {
                override fun observeEvents(): Flow<List<Event>> = outage.observe()
                override suspend fun deleteEvent(id: String) {
                    deletes++
                    backing.deleteEvent(id)
                }
            }
            val holder = EventFeatureFixture(repository, clock, readOnlyIds, backgroundScope)
            runCurrent()
            assertNotNull(holder.state.value.event(event.id))

            holder.delete(event.id) {}
            runCurrent()

            assertTrue(holder.state.value.events.isEmpty())
            assertNull(holder.state.value.event(event.id))
            assertFalse(holder.state.value.command.hasFailure)
            assertTrue(backing.getEvents().isEmpty())

            outage.isRecovered = true
            holder.retryLoad()
            runCurrent()
            assertTrue(holder.state.value.events.isEmpty())
            assertNull(holder.state.value.event(event.id))
            assertFalse(holder.state.value.hasLoadFailure)
            assertEquals(1, deletes)
        } finally {
            driver.close()
        }
    }

    @Test
    fun cancelAfterConcurrentReceiptKeepsTheOwnedEntryVisible() = runTest {
        val driver = JdbcSqliteDriver(JdbcSqliteDriver.IN_MEMORY)
        try {
            GoodsPocketDatabase.Schema.create(driver)
            val backing =
                SqlCollectionRepository(
                    CollectionLocalDataSource(
                        GoodsPocketStore({
                            driver
                        }, StandardTestDispatcher(testScheduler)),
                    ),
                    StandardTestDispatcher(testScheduler),
                )
            val entry = fixtureEntry()
            backing.createEntry(entry)
            val outage = ReadOutage(backing::observeEntries)
            val repository = object : CollectionRepository by backing {
                override fun observeEntries(): Flow<List<CollectionEntry>> = outage.observe()
            }
            val holder = CollectionFeatureFixture(
                repository,
                MarkPreorderReceivedUseCase(repository, clock),
                clock,
                readOnlyIds,
                backgroundScope,
            )
            runCurrent()
            assertEquals(CollectionEntryStatus.RESERVED, holder.state.value.entry(entry.id)?.status)
            assertIs<ReceiptResult.Updated>(
                backing.receiveReservation(entry.id, clock.currentTimestamp(), clock.currentDate()),
            )

            holder.cancelReservation(entry.id) {}
            runCurrent()

            assertNotNull(holder.state.value.entry(entry.id))
            assertEquals(listOf(entry.id), holder.state.value.entries.map { it.id })
            val received = assertNotNull(backing.getEntry(entry.id))
            assertEquals(CollectionEntryStatus.OWNED, received.status)
            assertNull(received.canceledAt)
            assertEquals(clock.currentTimestamp(), received.reservation?.receivedAt)

            outage.isRecovered = true
            holder.retryLoad()
            runCurrent()
            assertEquals(received, holder.state.value.entry(entry.id))
            assertEquals(listOf(received), holder.state.value.entries)
        } finally {
            driver.close()
        }
    }

    private fun fixtureEntry() = CollectionEntry(
        id = "mutation-entry",
        name = "Fixture reservation",
        category = "goods",
        status = CollectionEntryStatus.RESERVED,
        releaseDate = "2026-10-08",
        reservationStore = "Fixture store",
        reservation = ReservationDetails(orderDate = "2026-09-30", totalPrice = 12000),
        createdAt = "2026-09-30T01:00:00Z",
        updatedAt = "2026-09-30T01:00:00Z",
    )

    private fun fixtureEvent() = Event(
        id = "mutation-event",
        title = "Fixture event",
        eventType = EventType.RELEASE,
        targetDate = "2026-10-08",
        createdAt = "2026-09-30T01:00:00Z",
        updatedAt = "2026-09-30T01:00:00Z",
    )

    private val clock = object : AppClock {
        override fun currentDate(): String = "2026-10-04"
        override fun currentTimestamp(): String = "2026-10-04T03:00:00Z"
    }

    private val readOnlyIds = object : IdGenerator {
        override fun generate(prefix: String): String = error("Recovery must not generate IDs")
    }
}

private class ReadOutage<T>(private val source: () -> Flow<T>) {
    var isRecovered: Boolean = false
    private var subscriptions = 0

    fun observe(): Flow<T> = flow {
        subscriptions++
        if (subscriptions == 1) emit(source().first())
        check(isRecovered) { "Fixture observation unavailable" }
        emitAll(source())
    }
}
