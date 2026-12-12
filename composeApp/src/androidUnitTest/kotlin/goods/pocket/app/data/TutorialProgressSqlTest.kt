package goods.pocket.app.data

import app.cash.sqldelight.driver.jdbc.sqlite.JdbcSqliteDriver
import goods.pocket.app.data.local.CollectionLocalDataSource
import goods.pocket.app.data.local.EventLocalDataSource
import goods.pocket.app.data.local.GoodsPocketStore
import goods.pocket.app.data.local.SettingsLocalDataSource
import goods.pocket.app.data.local.TutorialLocalDataSource
import goods.pocket.app.data.repository.SqlCollectionRepository
import goods.pocket.app.data.repository.SqlEventRepository
import goods.pocket.app.data.repository.SqlSettingsRepository
import goods.pocket.app.data.repository.SqlTutorialRepository
import goods.pocket.app.db.GoodsPocketDatabase
import goods.pocket.app.domain.collection.CollectionEntry
import goods.pocket.app.domain.collection.CollectionEntryStatus
import goods.pocket.app.domain.collection.ReservationDetails
import goods.pocket.app.domain.event.Event
import goods.pocket.app.domain.event.EventType
import goods.pocket.app.domain.repository.RepositoryFailure
import goods.pocket.app.domain.repository.RepositoryOperation
import goods.pocket.app.domain.settings.AppPreference
import java.nio.file.Files
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertSame
import kotlin.test.assertTrue
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.runTest

class TutorialProgressSqlTest {
    @Test
    fun freshStorageStartsUnseenWithoutCreatingCollectionOrEventData() = runTest {
        val driver = JdbcSqliteDriver(JdbcSqliteDriver.IN_MEMORY)
        GoodsPocketDatabase.Schema.create(driver)
        val store = GoodsPocketStore({ driver }, StandardTestDispatcher(testScheduler))
        try {
            assertFalse(SqlTutorialRepository(TutorialLocalDataSource(store)).hasSeenIntro())
            assertTrue(
                SqlCollectionRepository(
                    CollectionLocalDataSource(store),
                    StandardTestDispatcher(testScheduler),
                ).getAllEntries().isEmpty(),
            )
            assertTrue(
                SqlEventRepository(
                    EventLocalDataSource(store),
                    StandardTestDispatcher(testScheduler),
                ).getEvents().isEmpty(),
            )
            assertEquals(
                AppPreference(),
                SqlSettingsRepository(SettingsLocalDataSource(store)).getAppPreferences(),
            )
        } finally {
            store.close().await()
        }
    }

    @Test
    fun markingIntroSeenIsIdempotentAndSurvivesPreferenceChangesAndReopening() = runTest {
        val file = Files.createTempFile("tutorial-progress", ".db").toFile()
        val url = "jdbc:sqlite:${file.absolutePath}"
        val dispatcher = StandardTestDispatcher(testScheduler)
        val preferences = AppPreference("USD", "dd/MM/yyyy", "en")
        try {
            val driver = JdbcSqliteDriver(url)
            GoodsPocketDatabase.Schema.create(driver)
            val store = GoodsPocketStore({ driver }, dispatcher)
            try {
                val tutorial = SqlTutorialRepository(TutorialLocalDataSource(store))
                assertFalse(tutorial.hasSeenIntro())
                tutorial.markIntroSeen()
                tutorial.markIntroSeen()
                SqlSettingsRepository(
                    SettingsLocalDataSource(store),
                ).updateAppPreferences(preferences)
                assertTrue(tutorial.hasSeenIntro())
            } finally {
                store.close().await()
            }
            val reopened = GoodsPocketStore({ JdbcSqliteDriver(url) }, dispatcher)
            try {
                assertTrue(SqlTutorialRepository(TutorialLocalDataSource(reopened)).hasSeenIntro())
                assertEquals(
                    preferences,
                    SqlSettingsRepository(SettingsLocalDataSource(reopened)).getAppPreferences(),
                )
            } finally {
                reopened.close().await()
            }
        } finally {
            file.delete()
        }
    }

    @Test
    fun versionTwoUpgradeAddsUnseenIntroAndPreservesAllExistingRecords() = runTest {
        val file = Files.createTempFile("tutorial-migration", ".db").toFile()
        val url = "jdbc:sqlite:${file.absolutePath}"
        val dispatcher = StandardTestDispatcher(testScheduler)
        val preferences = AppPreference("USD", "dd/MM/yyyy", "en")
        val entries = listOf(
            reservedEntry(),
            reservedEntry().copy(
                id = "owned",
                status = CollectionEntryStatus.OWNED,
                purchaseDate = "2026-11-02",
                purchaseStore = "Purchased shop",
                reservation = reservedEntry().reservation?.copy(
                    receivedAt = "2026-11-02T09:00:00Z",
                ),
            ),
            reservedEntry().copy(id = "canceled", canceledAt = "2026-11-03T09:00:00Z"),
        )
        val event = Event(
            id = "event", title = "Linked event", eventType = EventType.RELEASE,
            targetDate = "2026-12-20", relatedEntryId = "reserved",
            locationOrStore = "Event store", memo = "Event memo",
            createdAt = "2026-11-01T09:00:00Z", updatedAt = "2026-11-01T09:00:00Z",
        )
        try {
            val oldDriver = JdbcSqliteDriver(url)
            createVersionTwoSchema(oldDriver)
            val oldStore = GoodsPocketStore({ oldDriver }, dispatcher)
            try {
                entries.forEach {
                    SqlCollectionRepository(
                        CollectionLocalDataSource(oldStore),
                        StandardTestDispatcher(testScheduler),
                    ).createEntry(it)
                }
                SqlEventRepository(
                    EventLocalDataSource(oldStore),
                    StandardTestDispatcher(testScheduler),
                ).createEvent(event)
                SqlSettingsRepository(
                    SettingsLocalDataSource(oldStore),
                ).updateAppPreferences(preferences)
                oldDriver.execute(
                    null,
                    "UPDATE collection_entry SET deposit_price = 7000, remaining_price = 18000 " +
                        "WHERE id = 'reserved'",
                    0,
                )
            } finally {
                oldStore.close().await()
            }
            val driver = JdbcSqliteDriver(url)
            GoodsPocketDatabase.Schema.migrate(driver, 2, GoodsPocketDatabase.Schema.version)
            driver.execute(null, "PRAGMA user_version = 4", 0)
            val store = GoodsPocketStore({ driver }, dispatcher)
            try {
                assertEquals(4L, GoodsPocketDatabase.Schema.version)
                assertFalse(SqlTutorialRepository(TutorialLocalDataSource(store)).hasSeenIntro())
                assertEquals(
                    entries.sortedBy { it.id },
                    SqlCollectionRepository(
                        CollectionLocalDataSource(store),
                        StandardTestDispatcher(testScheduler),
                    ).getAllEntries().sortedBy {
                        it.id
                    },
                )
                assertEquals(
                    listOf(event),
                    SqlEventRepository(
                        EventLocalDataSource(store),
                        StandardTestDispatcher(testScheduler),
                    ).getEvents(),
                )
                assertEquals(
                    preferences,
                    SqlSettingsRepository(SettingsLocalDataSource(store)).getAppPreferences(),
                )
                val legacy = store.read {
                    it.goodsPocketDatabaseQueries.selectEntry("reserved").executeAsOne()
                }
                assertEquals(7000L, legacy.deposit_price)
                assertEquals(18000L, legacy.remaining_price)
                SqlTutorialRepository(TutorialLocalDataSource(store)).markIntroSeen()
            } finally {
                store.close().await()
            }
            val reopenedDriver = JdbcSqliteDriver(url)
            GoodsPocketDatabase.Schema.migrate(
                reopenedDriver,
                4,
                GoodsPocketDatabase.Schema.version,
            )
            val reopened = GoodsPocketStore({ reopenedDriver }, dispatcher)
            try {
                assertTrue(SqlTutorialRepository(TutorialLocalDataSource(reopened)).hasSeenIntro())
                assertEquals(
                    entries.sortedBy { it.id },
                    SqlCollectionRepository(
                        CollectionLocalDataSource(reopened),
                        StandardTestDispatcher(testScheduler),
                    ).getAllEntries().sortedBy {
                        it.id
                    },
                )
                assertEquals(
                    listOf(event),
                    SqlEventRepository(
                        EventLocalDataSource(reopened),
                        StandardTestDispatcher(testScheduler),
                    ).getEvents(),
                )
                assertEquals(
                    preferences,
                    SqlSettingsRepository(SettingsLocalDataSource(reopened)).getAppPreferences(),
                )
            } finally {
                reopened.close().await()
            }
        } finally {
            file.delete()
        }
    }

    @Test
    fun failedReadsAndWritesKeepRepositoryFailureOperation() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        val cause = IllegalStateException("Unavailable test database")
        val store = GoodsPocketStore({ throw cause }, dispatcher)
        try {
            val repository = SqlTutorialRepository(TutorialLocalDataSource(store))
            val readFailure = assertFailsWith<RepositoryFailure> { repository.hasSeenIntro() }
            assertEquals(RepositoryOperation.READ, readFailure.operation)
            assertSame(cause, readFailure.cause)
            val writeFailure = assertFailsWith<RepositoryFailure> { repository.markIntroSeen() }
            assertEquals(RepositoryOperation.WRITE, writeFailure.operation)
            assertSame(cause, writeFailure.cause)
        } finally {
            store.close().await()
        }
    }

    @Test
    fun cancellationIsNotTranslatedIntoPersistenceFailure() = runTest {
        val cancellation = CancellationException("Canceled test read")
        val store = GoodsPocketStore({ throw cancellation }, StandardTestDispatcher(testScheduler))
        try {
            val repository = SqlTutorialRepository(TutorialLocalDataSource(store))
            val read = assertFailsWith<CancellationException> { repository.hasSeenIntro() }
            val write = assertFailsWith<CancellationException> { repository.markIntroSeen() }
            assertEquals(cancellation.message, read.message)
            assertEquals(cancellation.message, write.message)
        } finally {
            store.close().await()
        }
    }

    private fun reservedEntry() = CollectionEntry(
        id = "reserved", name = "Fixture goods", category = "reserved",
        status = CollectionEntryStatus.RESERVED, seriesName = "Series", characterName = "Character",
        quantity = 2, purchasePrice = 15000,
        purchaseDate = "2026-10-01", purchaseStore = "Original shop",
        storageLocationId = "Shelf A", releaseDate = "2026-12-20",
        reservationStore = "Reservation shop",
        relatedLink = "https://example.com/goods", note = "Original memo",
        createdAt = "2026-10-01T09:00:00Z", updatedAt = "2026-11-01T09:00:00Z",
        reservation = ReservationDetails("2026-10-01", 25000, 3000, "R-1"), currencyCode = "USD",
    )

    private fun createVersionTwoSchema(driver: JdbcSqliteDriver) {
        val schema = """
            CREATE TABLE collection_entry (
                id TEXT NOT NULL PRIMARY KEY, name TEXT NOT NULL, category TEXT NOT NULL,
                status TEXT NOT NULL CHECK (status IN ('RESERVED', 'OWNED', 'PLANNED_CLEANUP')),
                series_name TEXT, character_name TEXT,
                quantity INTEGER NOT NULL DEFAULT 1 CHECK (quantity > 0),
                purchase_price INTEGER, purchase_date TEXT, purchase_store TEXT,
                storage_location_id TEXT, release_date TEXT, reservation_store TEXT,
                related_link TEXT, note TEXT, created_at TEXT NOT NULL, updated_at TEXT NOT NULL,
                currency_code TEXT NOT NULL DEFAULT 'KRW', canceled_at TEXT,
                has_reservation INTEGER NOT NULL DEFAULT 0, order_date TEXT, total_price INTEGER,
                deposit_price INTEGER, remaining_price INTEGER, shipping_fee INTEGER,
                reservation_number TEXT, received_at TEXT
            );
            CREATE INDEX collection_status_updated ON collection_entry(status, updated_at);
            CREATE TABLE event (
                id TEXT NOT NULL PRIMARY KEY, title TEXT NOT NULL, event_type TEXT NOT NULL,
                target_date TEXT NOT NULL,
                related_entry_id TEXT REFERENCES collection_entry(id) ON DELETE SET NULL,
                location_or_store TEXT, memo TEXT,
                created_at TEXT NOT NULL, updated_at TEXT NOT NULL
            );
            CREATE INDEX event_date ON event(target_date);
            CREATE INDEX event_entry ON event(related_entry_id);
            CREATE TABLE app_preference (
                id INTEGER NOT NULL PRIMARY KEY CHECK (id = 1), currency_code TEXT NOT NULL,
                date_format TEXT NOT NULL, language_code TEXT NOT NULL
            );
            PRAGMA user_version = 2;
        """.trimIndent()
        schema.split(';').map(String::trim).filter(String::isNotEmpty).forEach { sql ->
            driver.execute(null, sql, 0)
        }
    }
}
