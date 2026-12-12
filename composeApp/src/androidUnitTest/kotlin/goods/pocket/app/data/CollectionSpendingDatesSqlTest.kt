package goods.pocket.app.data

import app.cash.sqldelight.driver.jdbc.sqlite.JdbcSqliteDriver
import goods.pocket.app.data.local.CollectionLocalDataSource
import goods.pocket.app.data.local.GoodsPocketStore
import goods.pocket.app.data.repository.SqlCollectionRepository
import goods.pocket.app.db.GoodsPocketDatabase
import goods.pocket.app.domain.collection.CollectionEntry
import goods.pocket.app.domain.collection.CollectionEntryStatus
import goods.pocket.app.domain.collection.CollectionRepository
import goods.pocket.app.domain.collection.ReservationDetails
import goods.pocket.app.domain.repository.RepositoryFailure
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNull
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.runTest

class CollectionSpendingDatesSqlTest {
    @Test
    fun invalidDatesCannotCreateOrModifyRowsOrCompleteReceipt() = runTest {
        val driver = JdbcSqliteDriver(JdbcSqliteDriver.IN_MEMORY)
        val dispatcher = StandardTestDispatcher(testScheduler)
        val store = GoodsPocketStore({ driver }, dispatcher)
        try {
            GoodsPocketDatabase.Schema.create(driver)
            val repository: CollectionRepository =
                SqlCollectionRepository(CollectionLocalDataSource(store), dispatcher)
            val purchase = CollectionEntry(
                id = "purchase",
                name = "Goods",
                category = "goods",
                status = CollectionEntryStatus.OWNED,
                createdAt = "2028-02-27T00:00:00Z",
                updatedAt = "2028-02-27T00:00:00Z",
                purchaseDate = "2028-02-29",
            )
            val reservation = purchase.copy(
                id = "reservation",
                status = CollectionEntryStatus.RESERVED,
                purchaseDate = null,
                releaseDate = "2028-03-10",
                reservation = ReservationDetails(orderDate = "2028-02-27"),
            )
            val invalid = "2028-02-30"
            val invalidPurchase = purchase.copy(purchaseDate = invalid)
            val invalidOrder = reservation.copy(
                reservation = ReservationDetails(orderDate = invalid),
            )
            assertFailsWith<RepositoryFailure> { repository.createEntry(invalidPurchase) }
            assertFailsWith<RepositoryFailure> { repository.createEntry(invalidOrder) }
            assertNull(repository.getEntry(purchase.id))
            assertNull(repository.getEntry(reservation.id))

            repository.createEntry(purchase)
            repository.createEntry(reservation)
            assertFailsWith<RepositoryFailure> { repository.updateEntry(invalidPurchase) }
            assertFailsWith<RepositoryFailure> { repository.updateEntry(invalidOrder) }
            assertFailsWith<RepositoryFailure> {
                repository.receiveReservation(reservation.id, "2028-03-12T00:00:00Z", invalid)
            }
            assertEquals(purchase, repository.getEntry(purchase.id))
            assertEquals(reservation, repository.getEntry(reservation.id))

            // A legacy order date is hidden after receipt. Editing a note must remain possible.
            driver.execute(
                null,
                "UPDATE collection_entry SET order_date = '2028-02-30' WHERE id = 'reservation'",
                0,
            )
            repository.receiveReservation(reservation.id, "2028-03-12T00:00:00Z", "2028-03-12")
            val received = checkNotNull(repository.getEntry(reservation.id))
            assertEquals(CollectionEntryStatus.OWNED, received.status)
            assertEquals(invalid, received.reservation?.orderDate)
            val edited = received.copy(note = "Preserved legacy reservation")
            repository.updateEntry(edited)
            assertEquals(edited, repository.getEntry(reservation.id))
        } finally {
            store.close().await()
        }
    }
}
