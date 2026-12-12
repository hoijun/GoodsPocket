package goods.pocket.app.data

import app.cash.sqldelight.driver.jdbc.sqlite.JdbcSqliteDriver
import goods.pocket.app.data.local.CollectionLocalDataSource
import goods.pocket.app.data.local.GoodsPocketStore
import goods.pocket.app.data.repository.SqlCollectionRepository
import goods.pocket.app.db.GoodsPocketDatabase
import goods.pocket.app.domain.collection.CollectionEntry
import goods.pocket.app.domain.collection.CollectionEntryStatus
import goods.pocket.app.domain.collection.MarkPreorderReceivedUseCase
import goods.pocket.app.domain.collection.ReservationDetails
import goods.pocket.app.domain.collection.ReservationResult
import goods.pocket.app.domain.service.AppClock
import goods.pocket.app.domain.service.IdGenerator
import goods.pocket.app.presentation.collection.editor.collectionEditorDraft
import goods.pocket.app.testing.CollectionFeatureFixture
import java.nio.file.Files
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest

@OptIn(ExperimentalCoroutinesApi::class)
class ReceiptPurchaseStoreSqlTest {
    @Test
    fun receiptDefaultsPurchaseStoreWithoutOverwritingAnExistingValueAndSurvivesReopening() =
        runTest {
            val file = Files.createTempFile("receipt-store", ".db").toFile()
            val url = "jdbc:sqlite:${file.absolutePath}"
            val dispatcher = StandardTestDispatcher(testScheduler)
            val expected = mutableListOf<CollectionEntry>()
            try {
                val driver = JdbcSqliteDriver(url)
                GoodsPocketDatabase.Schema.create(driver)
                val store = GoodsPocketStore({ driver }, dispatcher)
                try {
                    val repository =
                        SqlCollectionRepository(
                            CollectionLocalDataSource(store),
                            StandardTestDispatcher(testScheduler),
                        )
                    val receive = MarkPreorderReceivedUseCase(repository, clock)
                    val purchaseStores = listOf(null, "Separate purchase shop", "")
                    purchaseStores.forEachIndexed { index, purchaseStore ->
                        val original = reserved(
                            "receipt-$index",
                        ).copy(purchaseStore = purchaseStore)
                        repository.createEntry(original)

                        assertEquals(ReservationResult.UPDATED, receive(original.id))
                        val received = assertNotNull(repository.getEntry(original.id))
                        val wanted = original.copy(
                            status = CollectionEntryStatus.OWNED,
                            purchaseDate = clock.currentDate(),
                            purchaseStore = purchaseStore ?: original.reservationStore,
                            reservation = original.reservation?.copy(
                                receivedAt = clock.currentTimestamp(),
                            ),
                            updatedAt = clock.currentTimestamp(),
                        )
                        assertEquals(wanted, received)
                        assertEquals(ReservationResult.ALREADY_RECEIVED, receive(original.id))
                        assertEquals(wanted, repository.getEntry(original.id))
                        expected += wanted
                    }
                } finally {
                    store.close().await()
                }
                val reopened = JdbcSqliteDriver(url)
                val reopenedStore = GoodsPocketStore({ reopened }, dispatcher)
                try {
                    val repository =
                        SqlCollectionRepository(
                            CollectionLocalDataSource(reopenedStore),
                            StandardTestDispatcher(testScheduler),
                        )
                    assertEquals(
                        expected.sortedBy {
                            it.id
                        },
                        repository.getAllEntries().sortedBy { it.id },
                    )
                } finally {
                    reopenedStore.close().await()
                }
            } finally {
                file.delete()
            }
        }

    @Test
    fun receivedPurchaseStoreCanBeChangedAndExplicitlyClearedThroughTheEditor() = runTest {
        val file = Files.createTempFile("receipt-store-edit", ".db").toFile()
        val url = "jdbc:sqlite:${file.absolutePath}"
        val dispatcher = StandardTestDispatcher(testScheduler)
        val scope = CoroutineScope(SupervisorJob() + dispatcher)
        var expected: CollectionEntry? = null
        try {
            val driver = JdbcSqliteDriver(url)
            GoodsPocketDatabase.Schema.create(driver)
            val store = GoodsPocketStore({ driver }, dispatcher)
            try {
                val repository =
                    SqlCollectionRepository(
                        CollectionLocalDataSource(store),
                        StandardTestDispatcher(testScheduler),
                    )
                val original = reserved("edit-store")
                repository.createEntry(original)
                val receive = MarkPreorderReceivedUseCase(repository, clock)
                assertEquals(ReservationResult.UPDATED, receive(original.id))
                val received = assertNotNull(repository.getEntry(original.id))
                assertEquals(
                    original.reservationStore,
                    collectionEditorDraft(received).purchaseStore,
                )
                val holder = CollectionFeatureFixture(
                    repository,
                    receive,
                    clock,
                    object : IdGenerator {
                        override fun generate(prefix: String): String =
                            error("Existing editor must retain its ID")
                    },
                    scope,
                )
                runCurrent()
                var completed = false
                holder.save(
                    collectionEditorDraft(received).copy(purchaseStore = "Edited purchase shop"),
                    original.id,
                ) { completed = true }
                runCurrent()
                assertTrue(completed)
                val edited = assertNotNull(repository.getEntry(original.id))
                assertEquals(received.copy(purchaseStore = "Edited purchase shop"), edited)

                completed = false
                holder.save(
                    collectionEditorDraft(edited).copy(purchaseStore = "", note = "Edited memo"),
                    original.id,
                ) { completed = true }
                runCurrent()
                assertTrue(completed)
                val cleared = assertNotNull(repository.getEntry(original.id))
                assertNull(cleared.purchaseStore)
                assertEquals("", collectionEditorDraft(cleared).purchaseStore)
                assertEquals(original.reservationStore, cleared.reservationStore)
                assertEquals(edited.copy(purchaseStore = null, note = "Edited memo"), cleared)
                expected = cleared
            } finally {
                scope.cancel()
                runCurrent()
                store.close().await()
            }
            val reopened = JdbcSqliteDriver(url)
            val reopenedStore = GoodsPocketStore({ reopened }, dispatcher)
            try {
                val restored =
                    assertNotNull(
                        SqlCollectionRepository(
                            CollectionLocalDataSource(reopenedStore),
                            StandardTestDispatcher(testScheduler),
                        ).getEntry("edit-store"),
                    )
                assertEquals(expected, restored)
                assertEquals("", collectionEditorDraft(restored).purchaseStore)
            } finally {
                reopenedStore.close().await()
            }
        } finally {
            scope.cancel()
            file.delete()
        }
    }

    @Test
    fun migrationBackfillsOnlyMissingStoresOnAlreadyReceivedEntriesAndDoesNotRunAgain() = runTest {
        val file = Files.createTempFile("receipt-store-migrate", ".db").toFile()
        val url = "jdbc:sqlite:${file.absolutePath}"
        val dispatcher = StandardTestDispatcher(testScheduler)
        val received = reserved("received").copy(
            status = CollectionEntryStatus.OWNED,
            purchaseDate = "2026-11-01",
            reservation = reserved(
                "received",
            ).reservation?.copy(receivedAt = "2026-11-01T09:00:00Z"),
        )
        val originals = listOf(
            received,
            received.copy(id = "cleanup", status = CollectionEntryStatus.PLANNED_CLEANUP),
            received.copy(id = "override", purchaseStore = "Existing purchase shop"),
            received.copy(id = "blank-override", purchaseStore = ""),
            received.copy(id = "no-reservation-shop", reservationStore = null),
            reserved("active"),
            reserved("canceled").copy(canceledAt = "2026-11-01T09:00:00Z"),
            received.copy(id = "ordinary-owned", reservation = null),
        )
        val expected = originals.map { entry ->
            if (entry.id in setOf("received", "cleanup")) {
                entry.copy(purchaseStore = entry.reservationStore)
            } else {
                entry
            }
        }
        try {
            val driver = JdbcSqliteDriver(url)
            GoodsPocketDatabase.Schema.create(driver)
            val store = GoodsPocketStore({ driver }, dispatcher)
            try {
                val repository =
                    SqlCollectionRepository(
                        CollectionLocalDataSource(store),
                        StandardTestDispatcher(testScheduler),
                    )
                originals.forEach { repository.createEntry(it) }
                // Version 1 has the same table layout; this upgrade changes received-row data only.
                driver.execute(null, "PRAGMA user_version = 1", 0)
                GoodsPocketDatabase.Schema.migrate(driver, 1, 2)
                driver.execute(null, "PRAGMA user_version = 2", 0)

                assertEquals(4L, GoodsPocketDatabase.Schema.version)
                assertEquals(
                    expected.sortedBy {
                        it.id
                    },
                    repository.getAllEntries().sortedBy { it.id },
                )
                repository.updateEntry(
                    assertNotNull(repository.getEntry("received")).copy(purchaseStore = null),
                )
            } finally {
                store.close().await()
            }
            val reopened = JdbcSqliteDriver(url)
            val reopenedStore = GoodsPocketStore({ reopened }, dispatcher)
            try {
                GoodsPocketDatabase.Schema.migrate(reopened, 2, 2)
                val restored = SqlCollectionRepository(
                    CollectionLocalDataSource(reopenedStore),
                    StandardTestDispatcher(testScheduler),
                ).getAllEntries()
                val wanted = expected.map {
                    if (it.id ==
                        "received"
                    ) {
                        it.copy(purchaseStore = null)
                    } else {
                        it
                    }
                }
                assertEquals(wanted.sortedBy { it.id }, restored.sortedBy { it.id })
            } finally {
                reopenedStore.close().await()
            }
        } finally {
            file.delete()
        }
    }

    @Test
    fun retiredPaymentFieldsStayInertWithoutLosingLegacyStorageOrTotalPrice() = runTest {
        val driver = JdbcSqliteDriver(JdbcSqliteDriver.IN_MEMORY)
        GoodsPocketDatabase.Schema.create(driver)
        val store = GoodsPocketStore({ driver }, StandardTestDispatcher(testScheduler))
        try {
            val repository =
                SqlCollectionRepository(
                    CollectionLocalDataSource(store),
                    StandardTestDispatcher(testScheduler),
                )
            val original = reserved("legacy")
            repository.createEntry(original)
            driver.execute(
                null,
                "UPDATE collection_entry SET deposit_price = 3000, remaining_price = 9000",
                0,
            )
            val loaded = assertNotNull(repository.getEntry("legacy"))
            assertEquals(original, loaded)
            val edited = loaded.copy(name = "Edited legacy item")
            repository.updateEntry(edited)
            assertEquals(edited, repository.getEntry("legacy"))
            val row = GoodsPocketDatabase(driver).goodsPocketDatabaseQueries
                .selectEntry("legacy").executeAsOne()
            assertEquals(3000L, row.deposit_price)
            assertEquals(9000L, row.remaining_price)
            assertEquals(original.reservation?.totalPrice, row.total_price)
        } finally {
            store.close().await()
        }
    }

    private fun reserved(id: String): CollectionEntry = CollectionEntry(
        id = id,
        name = "Figure",
        category = "goods",
        status = CollectionEntryStatus.RESERVED,
        quantity = 2,
        releaseDate = "2026-12-01",
        reservationStore = "Reservation shop",
        note = "Keep packaging",
        reservation = ReservationDetails(
            orderDate = "2026-10-01",
            totalPrice = 12000,
            reservationNumber = "test-reservation",
        ),
        createdAt = "2026-10-01T09:00:00Z",
        updatedAt = "2026-10-01T09:00:00Z",
    )

    private val clock = object : AppClock {
        override fun currentDate(): String = "2026-11-29"
        override fun currentTimestamp(): String = "2026-11-29T09:00:00Z"
    }
}
