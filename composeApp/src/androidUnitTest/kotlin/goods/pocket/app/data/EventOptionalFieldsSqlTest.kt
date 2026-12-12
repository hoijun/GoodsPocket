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
import goods.pocket.app.domain.event.EventType
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.runTest

class EventOptionalFieldsSqlTest {
    @Test
    fun editingReplacesAndClearsLocationMemoAndLinkedGoods() = runTest {
        val driver = JdbcSqliteDriver(JdbcSqliteDriver.IN_MEMORY)
        GoodsPocketDatabase.Schema.create(driver)
        val store = GoodsPocketStore({ driver }, StandardTestDispatcher(testScheduler))
        try {
            val entries =
                SqlCollectionRepository(
                    CollectionLocalDataSource(store),
                    StandardTestDispatcher(testScheduler),
                )
            val events =
                SqlEventRepository(
                    EventLocalDataSource(store),
                    StandardTestDispatcher(testScheduler),
                )
            val entry = CollectionEntry(
                "goods",
                "Figure",
                "goods",
                CollectionEntryStatus.OWNED,
                createdAt = "created",
                updatedAt = "updated",
            )
            entries.createEntry(entry)
            val original = Event(
                "event",
                "Visit",
                EventType.OFFLINE_EVENT,
                "2026-12-10",
                createdAt = "created",
                updatedAt = "updated",
            )
            events.createEvent(original)
            val edited = original.copy(
                relatedEntryId = entry.id,
                locationOrStore = "Convention hall",
                memo = "Bring ticket\nMeet at entrance",
            )
            assertEquals(edited, events.updateEventDetails(edited))
            assertEquals(edited, events.getEvents().single())
            val cleared = edited.copy(relatedEntryId = null, locationOrStore = null, memo = null)
            assertEquals(cleared, events.updateEventDetails(cleared))
            assertEquals(cleared, events.getEvents().single())
        } finally {
            store.close().await()
        }
    }

    @Test
    fun editingCannotRestoreADeletedGoodsLink() = runTest {
        val driver = JdbcSqliteDriver(JdbcSqliteDriver.IN_MEMORY)
        GoodsPocketDatabase.Schema.create(driver)
        val store = GoodsPocketStore({ driver }, StandardTestDispatcher(testScheduler))
        try {
            val entries =
                SqlCollectionRepository(
                    CollectionLocalDataSource(store),
                    StandardTestDispatcher(testScheduler),
                )
            val events =
                SqlEventRepository(
                    EventLocalDataSource(store),
                    StandardTestDispatcher(testScheduler),
                )
            val entry = CollectionEntry(
                "goods",
                "Figure",
                "goods",
                CollectionEntryStatus.OWNED,
                createdAt = "created",
                updatedAt = "updated",
            )
            entries.createEntry(entry)
            val original = Event(
                "event",
                "Visit",
                EventType.OFFLINE_EVENT,
                "2026-12-10",
                relatedEntryId = entry.id,
                createdAt = "created",
                updatedAt = "updated",
            )
            events.createEvent(original)
            entries.deleteEntry(entry.id)
            val edited = events.updateEventDetails(original.copy(locationOrStore = "New hall"))
            assertNull(edited?.relatedEntryId)
            assertEquals("New hall", edited?.locationOrStore)
        } finally {
            store.close().await()
        }
    }
}
