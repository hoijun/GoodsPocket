package goods.pocket.app.data

import app.cash.sqldelight.driver.jdbc.sqlite.JdbcSqliteDriver
import goods.pocket.app.data.local.CollectionLocalDataSource
import goods.pocket.app.data.local.GoodsPocketStore
import goods.pocket.app.data.repository.SqlCollectionRepository
import goods.pocket.app.db.GoodsPocketDatabase
import goods.pocket.app.domain.collection.CollectionEntry
import goods.pocket.app.domain.collection.CollectionEntryStatus
import goods.pocket.app.domain.collection.ReservationDetails
import goods.pocket.app.domain.collection.ReservationResult
import goods.pocket.app.domain.repository.RepositoryFailure
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNotNull
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.runTest

@OptIn(ExperimentalCoroutinesApi::class)
class CollectionEditTransitionSqlTest {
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
                repository.saveEntry(entry)
                for (target in CollectionEntryStatus.entries) {
                    val draft = entry.copy(status = target, note = "Changed")
                    val crossingReservation = (original == CollectionEntryStatus.RESERVED) !=
                        (target == CollectionEntryStatus.RESERVED)
                    if (crossingReservation) {
                        assertFailsWith<RepositoryFailure> { repository.saveEntry(draft) }
                        assertEquals(entry, repository.getEntry(entry.id))
                    } else {
                        repository.saveEntry(draft)
                        assertEquals(draft, repository.getEntry(entry.id))
                        repository.saveEntry(entry)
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
            repository.saveEntry(original)
            assertEquals(
                ReservationResult.UPDATED,
                repository.receiveReservation(original.id, "2026-11-29T03:00:00Z", "2026-11-29"),
            )
            val received = assertNotNull(repository.getEntry(original.id))
            assertFailsWith<RepositoryFailure> {
                repository.saveEntry(original.copy(note = "Stale edit"))
            }
            assertEquals(received, repository.getEntry(original.id))
            val edited = received.copy(
                status = CollectionEntryStatus.PLANNED_CLEANUP,
                note = "Ready to clean up",
            )
            repository.saveEntry(edited)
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
