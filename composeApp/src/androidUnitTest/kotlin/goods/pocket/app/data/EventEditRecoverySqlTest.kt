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
import goods.pocket.app.domain.event.Event
import goods.pocket.app.domain.event.EventRepository
import goods.pocket.app.domain.event.EventType
import goods.pocket.app.domain.service.AppClock
import goods.pocket.app.domain.service.IdGenerator
import goods.pocket.app.presentation.events.editor.EventDraft
import goods.pocket.app.presentation.events.editor.EventEditorViewModel
import goods.pocket.app.testing.EventFeatureFixture
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest

class EventEditRecoverySqlTest {
    @Test
    fun savingRestoredDraftAsNewDropsOnlyTheDeletedLink() = runTest {
        withFailedEventObservation { fixture ->
            val draft = fixture.draft
            fixture.collections.deleteEntry(fixture.entry.id)
            val original = fixture.event.copy(relatedEntryId = null)
            val editor = EventEditorViewModel(
                fixture.events,
                clock,
                object : IdGenerator {
                    override fun generate(prefix: String): String = "new-event"
                },
                backgroundScope,
                restoredCreationId = original.id,
            )
            val saved = mutableListOf<Event>()
            editor.save(draft) { _, event -> saved += checkNotNull(event) }
            runCurrent()
            assertEquals(draft.title, editor.creationConflict.value?.title)
            assertTrue(saved.isEmpty())
            assertEquals(listOf(original), fixture.events.getEvents())

            editor.saveAsNew { _, event -> saved += checkNotNull(event) }
            runCurrent()
            val separate = original.copy(id = "new-event", title = draft.title)
            assertFalse(editor.state.value.hasFailure)
            assertEquals(listOf(separate), saved)
            assertNull(fixture.collections.getEntry(fixture.entry.id))
            assertEquals(setOf(original, separate), fixture.events.getEvents().toSet())

            editor.save(draft) { _, event -> saved += checkNotNull(event) }
            runCurrent()
            assertEquals(listOf(separate, separate), saved)
            assertEquals(setOf(original, separate), fixture.events.getEvents().toSet())
        }
    }

    @Test
    fun restoredEventCreationNeverReplacesTheCommittedRowOrItsLink() = runTest {
        withFailedEventObservation { fixture ->
            val original = fixture.event
            val editor = EventEditorViewModel(
                fixture.events,
                clock,
                ids,
                backgroundScope,
                restoredCreationId = original.id,
            )
            val draft = EventDraft.fromEvent(original).copy(
                title = "Older title",
                targetDate = "2026-11-29",
                memo = "Older memo",
                relatedEntryId = null,
            )
            val completed = mutableListOf<String>()
            editor.save(draft) { id, _ -> completed += id }
            runCurrent()
            assertEquals(draft.title, editor.creationConflict.value?.title)
            assertTrue(completed.isEmpty())
            assertEquals(listOf(original), fixture.events.getEvents())
            assertEquals(fixture.entry, fixture.collections.getEntry(fixture.entry.id))

            val later = "2026-11-30T00:00:00Z"
            val retry = original.copy(createdAt = later, updatedAt = later)
            assertEquals(original, fixture.events.createEvent(retry))
            assertNull(fixture.events.createEvent(retry.copy(relatedEntryId = null)))
            assertEquals(listOf(original), fixture.events.getEvents())
        }
    }

    @Test
    fun editingAfterLinkedItemDeletionPreservesTheClearedDatabaseLink() = runTest {
        withFailedEventObservation { fixture ->
            fixture.collections.deleteEntry(fixture.entry.id)
            assertNull(fixture.events.getEvents().single().relatedEntryId)
            assertEquals(
                fixture.entry.id,
                fixture.holder.state.value.event(fixture.event.id)?.relatedEntryId,
            )

            var completed = false
            fixture.holder.save(fixture.draft, fixture.event.id) { completed = true }
            runCurrent()

            val saved = fixture.events.getEvents().single()
            assertTrue(completed)
            assertFalse(fixture.holder.command.state.value.hasFailure)
            assertEquals(fixture.event.copy(title = "Edited title", relatedEntryId = null), saved)
            assertEquals(saved, fixture.holder.state.value.event(saved.id))
        }
    }

    @Test
    fun editingSavesTheExplicitDraftWhenPersistedDetailsChangedAfterTheCachedRead() = runTest {
        withFailedEventObservation { fixture ->
            val newer = fixture.event.copy(locationOrStore = "Updated store", memo = "Updated memo")
            fixture.events.updateEventDetails(newer)

            fixture.holder.save(fixture.draft, fixture.event.id) {}
            runCurrent()

            val saved = fixture.events.getEvents().single()
            assertEquals(fixture.event.copy(title = "Edited title"), saved)
            assertEquals(saved, fixture.holder.state.value.event(saved.id))
        }
    }

    @Test
    fun editingAnEventDeletedAfterTheCachedReadDoesNotRecreateIt() = runTest {
        withFailedEventObservation { fixture ->
            fixture.events.deleteEvent(fixture.event.id)

            fixture.holder.save(fixture.draft, fixture.event.id) {}
            runCurrent()

            assertTrue(fixture.events.getEvents().isEmpty())
            assertNull(fixture.holder.state.value.event(fixture.event.id))
            assertFalse(fixture.holder.command.state.value.hasFailure)
        }
    }

    @Test
    fun failedPartialUpdateRollsBackAndRetrySavesTheCurrentDraftWithTheSameId() = runTest {
        withFailedEventObservation { fixture ->
            fixture.driver.execute(
                null,
                "CREATE TRIGGER reject_event_edit BEFORE UPDATE ON event " +
                    "BEGIN SELECT RAISE(ABORT, 'Injected event edit failure'); END",
                0,
            )
            var completed = false
            fixture.holder.save(fixture.draft, fixture.event.id) { completed = true }
            runCurrent()
            assertFalse(completed)
            assertTrue(fixture.holder.command.state.value.hasFailure)
            assertEquals(listOf(fixture.event), fixture.events.getEvents())
            assertEquals(1, fixture.attempts.size)

            fixture.driver.execute(null, "DROP TRIGGER reject_event_edit", 0)
            val currentDraft = EventDraft.fromEvent(fixture.event).copy(
                title = "Latest title",
                targetDate = "2026-12-01",
                eventType = EventType.PAYMENT_DUE,
            )
            fixture.holder.save(currentDraft, fixture.event.id) { completed = true }
            runCurrent()

            val saved = fixture.events.getEvents().single()
            assertTrue(completed)
            assertFalse(fixture.holder.command.state.value.hasFailure)
            assertEquals(
                fixture.event.copy(
                    title = currentDraft.title,
                    targetDate = currentDraft.targetDate,
                    eventType = currentDraft.eventType,
                ),
                saved,
            )
            assertEquals(saved, fixture.holder.state.value.event(saved.id))
            assertEquals(2, fixture.attempts.size)
            assertEquals(listOf(fixture.event.id, fixture.event.id), fixture.attempts.map { it.id })
            assertEquals(currentDraft.title, fixture.attempts.last().title)
        }
    }
}

private suspend fun TestScope.withFailedEventObservation(
    block: suspend TestScope.(EventFixture) -> Unit,
) {
    val driver = JdbcSqliteDriver(JdbcSqliteDriver.IN_MEMORY)
    GoodsPocketDatabase.Schema.create(driver)
    val store = GoodsPocketStore({ driver }, StandardTestDispatcher(testScheduler))
    val collections =
        SqlCollectionRepository(
            CollectionLocalDataSource(store),
            StandardTestDispatcher(testScheduler),
        )
    val events =
        SqlEventRepository(EventLocalDataSource(store), StandardTestDispatcher(testScheduler))
    val failObservation = Channel<Unit>(Channel.CONFLATED)
    val attempts = mutableListOf<Event>()
    val entry = CollectionEntry(
        id = "linked-item",
        name = "Linked fixture",
        category = "goods",
        status = CollectionEntryStatus.OWNED,
        createdAt = clock.currentTimestamp(),
        updatedAt = clock.currentTimestamp(),
    )
    val event = Event(
        id = "linked-event", title = "Original title", eventType = EventType.DELIVERY,
        targetDate = "2026-11-30", relatedEntryId = entry.id,
        locationOrStore = "Original store", memo = "Original memo",
        createdAt = clock.currentTimestamp(), updatedAt = clock.currentTimestamp(),
    )
    try {
        collections.createEntry(entry)
        events.createEvent(event)
        val observedEvents = object : EventRepository by events {
            override fun observeEvents(): Flow<List<Event>> = flow {
                emit(events.getEvents())
                failObservation.receive()
                error("Injected event observation failure")
            }

            override suspend fun updateEventDetails(event: Event): Event? {
                attempts.add(event)
                return events.updateEventDetails(event)
            }
        }
        val holder = EventFeatureFixture(observedEvents, clock, ids, backgroundScope)
        runCurrent()
        assertEquals(event, holder.state.value.event(event.id))
        failObservation.send(Unit)
        runCurrent()
        assertTrue(holder.state.value.hasLoadFailure)
        block(EventFixture(collections, events, holder, entry, event, driver, attempts))
    } finally {
        failObservation.close()
        store.close().await()
    }
}

private data class EventFixture(
    val collections: SqlCollectionRepository,
    val events: SqlEventRepository,
    val holder: EventFeatureFixture,
    val entry: CollectionEntry,
    val event: Event,
    val driver: JdbcSqliteDriver,
    val attempts: List<Event>,
) {
    val draft: EventDraft
        get() = EventDraft.fromEvent(event).copy(title = "Edited title")
}

private val clock = object : AppClock {
    override fun currentDate(): String = "2026-11-29"
    override fun currentTimestamp(): String = "2026-11-29T09:00:00Z"
}

private val ids = object : IdGenerator {
    override fun generate(prefix: String): String = error("Editing retains the existing event ID")
}
