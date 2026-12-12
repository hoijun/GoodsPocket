package goods.pocket.app.data

import app.cash.sqldelight.driver.native.inMemoryDriver
import goods.pocket.app.data.local.CollectionLocalDataSource
import goods.pocket.app.data.local.GoodsPocketStore
import goods.pocket.app.data.repository.SqlCollectionRepository
import goods.pocket.app.db.GoodsPocketDatabase
import goods.pocket.app.domain.collection.CollectionEntry
import goods.pocket.app.domain.collection.CollectionEntryStatus
import goods.pocket.app.domain.collection.CollectionRepository
import goods.pocket.app.domain.collection.ReservationDetails
import goods.pocket.app.domain.collection.ReservationResult
import goods.pocket.app.domain.dashboard.GetDashboardSummaryUseCase
import goods.pocket.app.domain.repository.RepositoryFailure
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNull
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.runTest

class IosCollectionIntegrityTest {
    @Test
    fun nativeDatabaseRejectsStaleWritesAndKeepsValidSpendingVisible() = runTest {
        val driver = inMemoryDriver(GoodsPocketDatabase.Schema)
        val dispatcher = StandardTestDispatcher(testScheduler)
        val store = GoodsPocketStore({ driver }, dispatcher)
        try {
            val repository: CollectionRepository =
                SqlCollectionRepository(CollectionLocalDataSource(store), dispatcher)
            val timestamp = "2028-02-29T00:00:00Z"
            val paid = CollectionEntry(
                id = "paid",
                name = "Album",
                category = "goods",
                status = CollectionEntryStatus.OWNED,
                purchasePrice = 9000L,
                purchaseDate = "2028-02-29",
                createdAt = timestamp,
                updatedAt = timestamp,
            )
            val reservation = paid.copy(
                id = "reserved",
                status = CollectionEntryStatus.RESERVED,
                releaseDate = "2028-03-15",
                purchaseDate = null,
                purchasePrice = null,
                reservation = ReservationDetails(orderDate = "2028-02-25", totalPrice = 5000L),
            )
            repository.createEntry(paid)
            repository.createEntry(reservation)
            assertFailsWith<RepositoryFailure> {
                repository.updateEntry(paid.copy(purchaseDate = "2028-02-30"))
            }
            assertEquals(paid, repository.getEntry(paid.id))
            driver.execute(
                null,
                "UPDATE collection_entry SET order_date = '2028-02-30' WHERE id = 'reserved'",
                0,
            )
            val summary = GetDashboardSummaryUseCase()(repository.getAllEntries(), "2028-02")
            assertEquals(9000L, summary.monthlySpend)
            assertEquals(1, summary.activePreorderCount)
            repository.deleteEntry(paid.id)
            assertEquals(
                ReservationResult.UPDATED,
                repository.cancelReservation(reservation.id, timestamp),
            )
            assertFailsWith<RepositoryFailure> { repository.updateEntry(paid) }
            assertFailsWith<RepositoryFailure> { repository.updateEntry(reservation) }
            assertNull(repository.getEntry(paid.id))
            assertEquals(timestamp, repository.getAllEntries().single().canceledAt)
            assertEquals(emptyList(), repository.getEntries())
        } finally {
            store.close().await()
        }
    }
}
