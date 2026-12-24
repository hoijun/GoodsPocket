package goods.pocket.app.data

import app.cash.sqldelight.db.QueryResult
import app.cash.sqldelight.db.SqlCursor
import app.cash.sqldelight.db.SqlDriver
import app.cash.sqldelight.db.SqlPreparedStatement
import app.cash.sqldelight.driver.jdbc.sqlite.JdbcSqliteDriver
import goods.pocket.app.data.local.CollectionLocalDataSource
import goods.pocket.app.data.local.GoodsPocketStore
import goods.pocket.app.data.repository.SqlCollectionRepository
import goods.pocket.app.db.GoodsPocketDatabase
import goods.pocket.app.domain.collection.CollectionEntry
import goods.pocket.app.domain.collection.CollectionEntryStatus
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.runTest

class CollectionSaveQueryTest {
    @Test
    fun savingNewAndExistingEntriesLooksUpTheExistingRowOnce() = runTest {
        val sqlite = JdbcSqliteDriver(JdbcSqliteDriver.IN_MEMORY)
        GoodsPocketDatabase.Schema.create(sqlite)
        var lookups = 0
        val driver = object : SqlDriver by sqlite {
            override fun <R> executeQuery(
                identifier: Int?,
                sql: String,
                mapper: (SqlCursor) -> QueryResult<R>,
                parameters: Int,
                binders: (SqlPreparedStatement.() -> Unit)?,
            ): QueryResult<R> {
                if (sql.contains("FROM collection_entry WHERE id =")) {
                    lookups++
                }
                return sqlite.executeQuery(identifier, sql, mapper, parameters, binders)
            }
        }
        val store = GoodsPocketStore({ driver }, StandardTestDispatcher(testScheduler))
        val repository =
            SqlCollectionRepository(
                CollectionLocalDataSource(store),
                StandardTestDispatcher(testScheduler),
            )
        val original = CollectionEntry(
            id = "query-count",
            name = "Figure",
            category = "goods",
            status = CollectionEntryStatus.OWNED,
            createdAt = "2026-11-01T03:00:00Z",
            updatedAt = "2026-11-01T03:00:00Z",
        )
        try {
            assertEquals(original, repository.createEntry(original))
            assertEquals(1, lookups)
            assertEquals(original, repository.getEntry(original.id))
            lookups = 0

            val retryTime = "2026-11-03T03:00:00Z"
            val retry = original.copy(createdAt = retryTime, updatedAt = retryTime)
            assertEquals(original, repository.createEntryFromDraft(retry))
            assertEquals(1, lookups)
            lookups = 0

            assertNull(repository.createEntryFromDraft(retry.copy(name = "Conflict")))
            assertEquals(1, lookups)
            assertEquals(listOf(original), repository.getAllEntries())
            lookups = 0

            val edited = original.copy(name = "Edited", createdAt = "2026-11-29T03:00:00Z")
            repository.updateEntry(edited)
            assertEquals(1, lookups)
            assertEquals(
                edited.copy(createdAt = original.createdAt),
                repository.getEntry(original.id),
            )
        } finally {
            store.close().join()
        }
    }
}
