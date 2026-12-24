package goods.pocket.app.data

import app.cash.sqldelight.driver.jdbc.sqlite.JdbcSqliteDriver
import goods.pocket.app.data.local.CollectionLocalDataSource
import goods.pocket.app.data.local.GoodsPocketStore
import goods.pocket.app.data.repository.SqlCollectionRepository
import goods.pocket.app.db.GoodsPocketDatabase
import goods.pocket.app.domain.collection.CollectionEntry
import goods.pocket.app.domain.collection.CollectionEntryStatus
import goods.pocket.app.domain.collection.CollectionRepository
import goods.pocket.app.domain.collection.ReceiptResult
import goods.pocket.app.domain.collection.ReservationDetails
import goods.pocket.app.domain.collection.ReservationResult
import goods.pocket.app.domain.repository.RepositoryFailure
import goods.pocket.app.domain.repository.RepositoryOperation
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.runTest

@OptIn(ExperimentalCoroutinesApi::class)
class CollectionEditTransitionSqlTest {
    @Test
    fun staleEditsCannotRecreateDeletedItemsOrReactivateCanceledReservations() = runTest {
        val driver = JdbcSqliteDriver(JdbcSqliteDriver.IN_MEMORY)
        val dispatcher = StandardTestDispatcher(testScheduler)
        GoodsPocketDatabase.Schema.create(driver)
        val store = GoodsPocketStore({ driver }, dispatcher)
        try {
            val repository: CollectionRepository =
                SqlCollectionRepository(CollectionLocalDataSource(store), dispatcher)
            val item = entry(CollectionEntryStatus.OWNED)
            val reserved = entry(CollectionEntryStatus.RESERVED)
            val timestamp = "2026-11-02T03:00:00Z"
            repository.createEntry(item)
            val retry = item.copy(createdAt = timestamp, updatedAt = timestamp)
            assertEquals(item, repository.createEntry(retry))
            val conflict = assertFailsWith<RepositoryFailure> {
                repository.createEntry(item.copy(name = "Collision"))
            }

            assertEquals(RepositoryOperation.WRITE, conflict.operation)
            assertIs<IllegalArgumentException>(conflict.cause)
            assertEquals(listOf(item), repository.getAllEntries())

            repository.deleteEntry(item.id)
            assertFailsWith<RepositoryFailure> {
                repository.updateEntry(item.copy(note = "Stale edit"))
            }
            assertEquals(emptyList(), repository.getAllEntries())

            repository.createEntry(reserved)
            assertEquals(
                ReservationResult.UPDATED,
                repository.cancelReservation(reserved.id, timestamp),
            )
            assertFailsWith<RepositoryFailure> {
                repository.updateEntry(reserved.copy(note = "Stale edit"))
            }
            assertFailsWith<RepositoryFailure> { repository.createEntry(reserved) }
            assertEquals(emptyList(), repository.getEntries())
            assertEquals(
                listOf(reserved.copy(canceledAt = timestamp, updatedAt = timestamp)),
                repository.getAllEntries(),
            )
        } finally {
            store.close().await()
        }
    }

    @Test
    fun ordinaryEditingCannotChangeBetweenReservationAndOwnedStates() = runTest {
        val driver = JdbcSqliteDriver(JdbcSqliteDriver.IN_MEMORY)
        try {
            GoodsPocketDatabase.Schema.create(driver)
            val repository =
                SqlCollectionRepository(
                    CollectionLocalDataSource(
                        GoodsPocketStore({
                            driver
                        }, StandardTestDispatcher(testScheduler)),
                    ),
                    StandardTestDispatcher(testScheduler),
                )
            for (original in CollectionEntryStatus.entries) {
                val entry = entry(original)
                repository.createEntry(entry)
                for (target in CollectionEntryStatus.entries) {
                    val draft = entry.copy(status = target, note = "Changed")
                    val crossingReservation = (original == CollectionEntryStatus.RESERVED) !=
                        (target == CollectionEntryStatus.RESERVED)
                    if (crossingReservation) {
                        assertFailsWith<RepositoryFailure> { repository.updateEntry(draft) }
                        assertEquals(entry, repository.getEntry(entry.id))
                    } else {
                        repository.updateEntry(draft)
                        assertEquals(draft, repository.getEntry(entry.id))
                        repository.updateEntry(entry)
                    }
                }
            }
        } finally {
            driver.close()
        }
    }

    @Test
    fun staleReservationDraftCannotUndoReceiptAndMetadataSurvivesOwnedEditing() = runTest {
        val driver = JdbcSqliteDriver(JdbcSqliteDriver.IN_MEMORY)
        try {
            GoodsPocketDatabase.Schema.create(driver)
            val repository =
                SqlCollectionRepository(
                    CollectionLocalDataSource(
                        GoodsPocketStore({
                            driver
                        }, StandardTestDispatcher(testScheduler)),
                    ),
                    StandardTestDispatcher(testScheduler),
                )
            val original = entry(CollectionEntryStatus.RESERVED)
            repository.createEntry(original)
            assertIs<ReceiptResult.Updated>(
                repository.receiveReservation(original.id, "2026-11-29T03:00:00Z", "2026-11-29"),
            )
            val received = assertNotNull(repository.getEntry(original.id))
            assertFailsWith<RepositoryFailure> {
                repository.updateEntry(original.copy(note = "Stale edit"))
            }
            assertEquals(received, repository.getEntry(original.id))
            val edited = received.copy(
                status = CollectionEntryStatus.PLANNED_CLEANUP,
                note = "Ready to clean up",
            )
            repository.updateEntry(edited)
            assertEquals(edited, repository.getEntry(original.id))
            assertEquals("2026-11-29T03:00:00Z", edited.reservation?.receivedAt)
        } finally {
            driver.close()
        }
    }

    private fun entry(status: CollectionEntryStatus) = CollectionEntry(
        id = status.name,
        name = "Figure",
        category = "goods",
        status = status,
        releaseDate = "2026-12-01",
        reservationStore = "Store",
        reservation = ReservationDetails(orderDate = "2026-11-01", totalPrice = 30000),
        createdAt = "2026-11-01T03:00:00Z",
        updatedAt = "2026-11-01T03:00:00Z",
    )
}
