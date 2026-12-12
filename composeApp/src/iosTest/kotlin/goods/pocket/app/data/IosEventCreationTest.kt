package goods.pocket.app.data

import app.cash.sqldelight.driver.native.inMemoryDriver
import goods.pocket.app.data.local.EventLocalDataSource
import goods.pocket.app.data.local.GoodsPocketStore
import goods.pocket.app.data.repository.SqlEventRepository
import goods.pocket.app.db.GoodsPocketDatabase
import goods.pocket.app.domain.event.Event
import goods.pocket.app.domain.event.EventRepository
import goods.pocket.app.domain.event.EventType
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.runTest

class IosEventCreationTest {
    @Test
    fun missingDraftLinkIsClearedBeforeInsertAndRetryComparison() = runTest {
        val driver = inMemoryDriver(GoodsPocketDatabase.Schema)
        val dispatcher = StandardTestDispatcher(testScheduler)
        val store = GoodsPocketStore({ driver }, dispatcher)
        try {
            val events: EventRepository =
                SqlEventRepository(EventLocalDataSource(store), dispatcher)
            val stale = Event(
                id = "restored",
                title = "Delivery",
                eventType = EventType.DELIVERY,
                targetDate = "2028-03-01",
                relatedEntryId = "deleted",
                createdAt = "2028-01-01T00:00:00Z",
                updatedAt = "2028-01-01T00:00:00Z",
            )
            val stored = stale.copy(relatedEntryId = null)
            assertEquals(stored, events.createEventFromDraft(stale))
            val later = "2028-01-02T00:00:00Z"
            val retry = stale.copy(createdAt = later, updatedAt = later)
            assertEquals(stored, events.createEventFromDraft(retry))
            assertNull(events.createEventFromDraft(retry.copy(title = "Edited")))
            assertEquals(listOf(stored), events.getEvents())
        } finally {
            store.close().await()
        }
    }

    @Test
    fun restoredEventCreationPreservesTheCommittedRowUntilExplicitEdit() = runTest {
        val driver = inMemoryDriver(GoodsPocketDatabase.Schema)
        val dispatcher = StandardTestDispatcher(testScheduler)
        val store = GoodsPocketStore({ driver }, dispatcher)
        try {
            val events: EventRepository =
                SqlEventRepository(EventLocalDataSource(store), dispatcher)
            val original = Event(
                id = "checkpoint-id",
                title = "Release",
                eventType = EventType.RELEASE,
                targetDate = "2028-02-29",
                memo = "Updated schedule",
                createdAt = "2028-01-01T00:00:00Z",
                updatedAt = "2028-01-01T00:00:00Z",
            )
            val later = "2028-01-02T00:00:00Z"
            val retry = original.copy(createdAt = later, updatedAt = later)
            val restored = retry.copy(title = "Old draft", memo = null)
            assertEquals(original, events.createEvent(original))
            assertEquals(original, events.createEvent(retry))
            assertNull(events.createEvent(restored))
            assertEquals(listOf(original), events.getEvents())

            val separate = restored.copy(id = "new-id")
            assertEquals(separate, events.createEvent(separate))
            val edited = original.copy(title = "Edited", updatedAt = later)
            assertEquals(edited, events.updateEventDetails(edited))
            assertNull(events.createEvent(original))
            assertEquals(setOf(edited, separate), events.getEvents().toSet())
        } finally {
            store.close().await()
        }
    }
}
