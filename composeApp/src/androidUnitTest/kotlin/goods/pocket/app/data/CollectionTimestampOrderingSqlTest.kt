package goods.pocket.app.data

import app.cash.sqldelight.driver.jdbc.sqlite.JdbcSqliteDriver
import goods.pocket.app.data.local.CollectionLocalDataSource
import goods.pocket.app.data.local.GoodsPocketStore
import goods.pocket.app.data.repository.SqlCollectionRepository
import goods.pocket.app.db.GoodsPocketDatabase
import goods.pocket.app.domain.collection.CollectionEntry
import goods.pocket.app.domain.collection.CollectionEntryStatus
import goods.pocket.app.domain.repository.RepositoryFailure
import goods.pocket.app.domain.repository.RepositoryOperation
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest

@OptIn(ExperimentalCoroutinesApi::class)
class CollectionTimestampOrderingSqlTest {
    @Test
    fun `stored mixed precision timestamps sort chronologically with stable identity ties`() =
        runTest {
            val driver = JdbcSqliteDriver(JdbcSqliteDriver.IN_MEMORY)
            GoodsPocketDatabase.Schema.create(driver)
            val store = GoodsPocketStore({ driver }, StandardTestDispatcher(testScheduler))
            try {
                val repository =
                    SqlCollectionRepository(
                        CollectionLocalDataSource(store),
                        StandardTestDispatcher(testScheduler),
                    )
                orderingEntries().reversed().forEach { repository.createEntry(it) }

                assertEquals(activeOrder, repository.getEntries().map { it.id })
                assertEquals(allOrder, repository.getAllEntries().map { it.id })
                assertEquals(
                    "2026-11-29T03:00:00.100001001Z",
                    repository.getEntry("nano")?.updatedAt,
                )
            } finally {
                store.close().await()
            }
        }

    @Test
    fun `active and history observations keep chronological ordering after writes`() = runTest {
        val driver = JdbcSqliteDriver(JdbcSqliteDriver.IN_MEMORY)
        GoodsPocketDatabase.Schema.create(driver)
        val store = GoodsPocketStore({ driver }, StandardTestDispatcher(testScheduler))
        try {
            val repository =
                SqlCollectionRepository(
                    CollectionLocalDataSource(store),
                    StandardTestDispatcher(testScheduler),
                )
            val activeEmissions = mutableListOf<List<String>>()
            val allEmissions = mutableListOf<List<String>>()
            val activeJob = backgroundScope.launch {
                repository.observeEntries().collect {
                    activeEmissions +=
                        it.map { entry -> entry.id }
                }
            }
            val allJob = backgroundScope.launch {
                repository.observeAllEntries().collect {
                    allEmissions +=
                        it.map { entry -> entry.id }
                }
            }
            runCurrent()
            assertEquals(emptyList(), activeEmissions.single())
            assertEquals(emptyList(), allEmissions.single())

            orderingEntries().forEach { repository.createEntry(it) }
            runCurrent()
            assertEquals(activeOrder, activeEmissions.last())
            assertEquals(allOrder, allEmissions.last())

            val newest = entry("second", "2026-11-29T03:00:01Z")
            repository.updateEntry(newest)
            runCurrent()
            assertEquals(
                listOf("second") + activeOrder.filterNot {
                    it == "second"
                },
                activeEmissions.last(),
            )
            assertEquals(
                listOf("second") + allOrder.filterNot {
                    it == "second"
                },
                allEmissions.last(),
            )
            activeJob.cancel()
            allJob.cancel()
        } finally {
            store.close().await()
        }
    }

    @Test
    fun `observation ordering failures retain the repository read error boundary`() = runTest {
        val driver = JdbcSqliteDriver(JdbcSqliteDriver.IN_MEMORY)
        GoodsPocketDatabase.Schema.create(driver)
        val store = GoodsPocketStore({ driver }, StandardTestDispatcher(testScheduler))
        try {
            val repository =
                SqlCollectionRepository(
                    CollectionLocalDataSource(store),
                    StandardTestDispatcher(testScheduler),
                )
            repository.createEntry(entry("valid", "2026-11-29T03:00:00Z"))
            repository.createEntry(entry("invalid", "not-an-instant"))

            val failure = assertFailsWith<RepositoryFailure> { repository.observeEntries().first() }
            assertEquals(RepositoryOperation.READ, failure.operation)
            val historyFailure =
                assertFailsWith<RepositoryFailure> { repository.observeAllEntries().first() }
            assertEquals(RepositoryOperation.READ, historyFailure.operation)
        } finally {
            store.close().await()
        }
    }

    private fun orderingEntries(): List<CollectionEntry> = listOf(
        entry("second", "2026-11-29T03:00:00Z"),
        entry("milli", "2026-11-29T03:00:00.100Z"),
        entry("micro", "2026-11-29T03:00:00.100001Z"),
        entry("nano", "2026-11-29T03:00:00.100001001Z"),
        entry("tie-a", "2026-11-29T03:00:00.200Z"),
        entry("tie-b", "2026-11-29T03:00:00.200000Z"),
        entry("canceled", "2026-11-29T03:00:00.300Z").copy(
            canceledAt = "2026-11-29T03:00:00.300Z",
        ),
    )

    private fun entry(id: String, timestamp: String): CollectionEntry = CollectionEntry(
        id = id,
        name = id,
        category = "goods",
        status = CollectionEntryStatus.OWNED,
        createdAt = timestamp,
        updatedAt = timestamp,
    )

    private val activeOrder = listOf("tie-a", "tie-b", "nano", "micro", "milli", "second")
    private val allOrder = listOf("canceled") + activeOrder
}
