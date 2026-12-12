package goods.pocket.app.data

import app.cash.sqldelight.driver.jdbc.sqlite.JdbcSqliteDriver
import goods.pocket.app.data.local.EventLocalDataSource
import goods.pocket.app.data.local.GoodsPocketStore
import goods.pocket.app.data.local.LocalStorageFailure
import goods.pocket.app.data.repository.SqlEventRepository
import goods.pocket.app.db.GoodsPocketDatabase
import goods.pocket.app.domain.repository.RepositoryFailure
import goods.pocket.app.domain.repository.RepositoryOperation
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertIs
import kotlin.test.assertSame
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.runTest

class RepositoryBoundaryTest {
    @Test
    fun storageLeavesFailureTranslationToRepositories() = runTest {
        val cause = IllegalStateException("Unavailable database")
        val store = GoodsPocketStore({ throw cause }, StandardTestDispatcher(testScheduler))
        try {
            assertSame(cause, assertFailsWith<LocalStorageFailure> { store.read { } }.cause)
            assertSame(cause, assertFailsWith<LocalStorageFailure> { store.write { } }.cause)
            val repository =
                SqlEventRepository(
                    EventLocalDataSource(store),
                    StandardTestDispatcher(testScheduler),
                )
            val failure = assertFailsWith<RepositoryFailure> { repository.getEvents() }
            assertEquals(RepositoryOperation.READ, failure.operation)
            assertSame(cause, failure.cause)
        } finally {
            store.close().join()
        }
    }

    @Test
    fun invalidStoredModelsAreTranslatedForReadsAndObservation() = runTest {
        val driver = JdbcSqliteDriver(JdbcSqliteDriver.IN_MEMORY)
        GoodsPocketDatabase.Schema.create(driver)
        val store = GoodsPocketStore({ driver }, StandardTestDispatcher(testScheduler))
        try {
            store.write {
                it.goodsPocketDatabaseQueries.insertEvent(
                    goods.pocket.app.db.Event(
                        id = "invalid", title = "Invalid type", event_type = "UNKNOWN",
                        target_date = "2026-10-04", related_entry_id = null,
                        location_or_store = null, memo = null,
                        created_at = "2026-10-01T00:00:00Z", updated_at = "2026-10-01T00:00:00Z",
                    ),
                )
            }
            val repository =
                SqlEventRepository(
                    EventLocalDataSource(store),
                    StandardTestDispatcher(testScheduler),
                )
            val read = assertFailsWith<RepositoryFailure> { repository.getEvents() }
            val observation =
                assertFailsWith<RepositoryFailure> { repository.observeEvents().first() }
            assertEquals(RepositoryOperation.READ, read.operation)
            assertEquals(RepositoryOperation.READ, observation.operation)
            assertIs<IllegalArgumentException>(read.cause)
            assertIs<IllegalArgumentException>(observation.cause)
        } finally {
            store.close().join()
        }
    }
}
