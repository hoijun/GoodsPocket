package goods.pocket.app.data

import app.cash.sqldelight.driver.jdbc.sqlite.JdbcSqliteDriver
import goods.pocket.app.data.local.CollectionLocalDataSource
import goods.pocket.app.data.local.EventLocalDataSource
import goods.pocket.app.data.local.GoodsPocketStore
import goods.pocket.app.data.local.NotificationPreferencesLocalDataSource
import goods.pocket.app.data.local.SettingsLocalDataSource
import goods.pocket.app.data.local.TutorialLocalDataSource
import goods.pocket.app.data.repository.SqlCollectionRepository
import goods.pocket.app.data.repository.SqlEventRepository
import goods.pocket.app.data.repository.SqlNotificationPreferencesRepository
import goods.pocket.app.data.repository.SqlSettingsRepository
import goods.pocket.app.data.repository.SqlTutorialRepository
import goods.pocket.app.db.GoodsPocketDatabase
import goods.pocket.app.domain.collection.CollectionEntry
import goods.pocket.app.domain.collection.CollectionEntryStatus
import goods.pocket.app.domain.collection.ReservationDetails
import goods.pocket.app.domain.event.Event
import goods.pocket.app.domain.event.EventType
import goods.pocket.app.domain.notification.NotificationPreferences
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
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.runTest

class NotificationPreferencesSqlTest {
    @Test
    fun preferencesStartDisabledAndSurviveReopeningWithoutChangingTutorialHistory() = runTest {
        val file = Files.createTempFile("notification-preferences", ".db").toFile()
        val url = "jdbc:sqlite:${file.absolutePath}"
        val dispatcher = StandardTestDispatcher(testScheduler)
        val saved = NotificationPreferences(true, true, dayBefore = false, hour = 18, minute = 25)
        try {
            val driver = JdbcSqliteDriver(url)
            GoodsPocketDatabase.Schema.create(driver)
            val store = GoodsPocketStore({ driver }, dispatcher)
            try {
                val repository =
                    SqlNotificationPreferencesRepository(
                        NotificationPreferencesLocalDataSource(store),
                    )
                assertEquals(NotificationPreferences(), repository.get())
                assertFalse(SqlTutorialRepository(TutorialLocalDataSource(store)).hasSeenIntro())
                SqlTutorialRepository(TutorialLocalDataSource(store)).markIntroSeen()
                repository.update(saved)
                assertEquals(saved, repository.get())
                assertEquals(saved, repository.observe().first())
            } finally {
                store.close().await()
            }
            val reopened = GoodsPocketStore({ JdbcSqliteDriver(url) }, dispatcher)
            try {
                assertEquals(
                    saved,
                    SqlNotificationPreferencesRepository(
                        NotificationPreferencesLocalDataSource(reopened),
                    ).get(),
                )
                assertTrue(SqlTutorialRepository(TutorialLocalDataSource(reopened)).hasSeenIntro())
            } finally {
                reopened.close().await()
            }
        } finally {
            file.delete()
        }
    }

    @Test
    fun migrationFromVersionThreePreservesPreferencesAndIntroHistory() = runTest {
        val driver = JdbcSqliteDriver(JdbcSqliteDriver.IN_MEMORY)
        driver.execute(
            null,
            "CREATE TABLE app_preference (id INTEGER PRIMARY KEY, currency_code TEXT NOT NULL, " +
                "date_format TEXT NOT NULL, language_code TEXT NOT NULL)",
            0,
        )
        driver.execute(null, "INSERT INTO app_preference VALUES(1,'USD','dd/MM/yyyy','en')", 0)
        driver.execute(
            null,
            "CREATE TABLE app_tutorial (id INTEGER NOT NULL PRIMARY KEY CHECK(id = 1), " +
                "has_seen_intro INTEGER NOT NULL DEFAULT 0)",
            0,
        )
        driver.execute(null, "INSERT INTO app_tutorial VALUES(1,1)", 0)
        GoodsPocketDatabase.Schema.migrate(driver, 3, GoodsPocketDatabase.Schema.version)
        val store = GoodsPocketStore({ driver }, StandardTestDispatcher(testScheduler))
        try {
            assertEquals(4L, GoodsPocketDatabase.Schema.version)
            assertEquals(
                NotificationPreferences(),
                SqlNotificationPreferencesRepository(
                    NotificationPreferencesLocalDataSource(store),
                ).get(),
            )
            assertTrue(SqlTutorialRepository(TutorialLocalDataSource(store)).hasSeenIntro())
            val row = store.read {
                it.goodsPocketDatabaseQueries.selectPreferences().executeAsOne()
            }
            assertEquals("USD", row.currency_code)
            assertEquals("dd/MM/yyyy", row.date_format)
            assertEquals("en", row.language_code)
        } finally {
            store.close().await()
        }
    }

    @Test
    fun rejectsInvalidTimesBeforeWriting() = runTest {
        val driver = JdbcSqliteDriver(JdbcSqliteDriver.IN_MEMORY)
        GoodsPocketDatabase.Schema.create(driver)
        val store = GoodsPocketStore({ driver }, StandardTestDispatcher(testScheduler))
        try {
            val repository =
                SqlNotificationPreferencesRepository(NotificationPreferencesLocalDataSource(store))
            assertFailsWith<IllegalArgumentException> {
                repository.update(NotificationPreferences(hour = 24))
            }
            assertEquals(NotificationPreferences(), repository.get())
        } finally {
            store.close().await()
        }
    }

    @Test
    fun versionThreeUpgradePreservesLinkedRecordsPricesAndEveryExistingSetting() = runTest {
        val driver = JdbcSqliteDriver(JdbcSqliteDriver.IN_MEMORY)
        GoodsPocketDatabase.Schema.create(driver)
        val store = GoodsPocketStore({ driver }, StandardTestDispatcher(testScheduler))
        val reserved = CollectionEntry(
            "preserved", "Original", "goods", CollectionEntryStatus.RESERVED,
            purchasePrice = 17000, releaseDate = "2030-05-01", note = "Original memo",
            currencyCode = "USD",
            reservation = ReservationDetails(
                totalPrice = 25000,
                shippingFee = 3000,
            ),
            createdAt = "2029-01-01T00:00:00Z", updatedAt = "2029-01-01T00:00:00Z",
        )
        val event = Event(
            "linked",
            "Visit",
            EventType.OFFLINE_EVENT,
            "2030-04-25",
            relatedEntryId = reserved.id,
            memo = "Event memo",
            createdAt = reserved.createdAt,
            updatedAt = reserved.updatedAt,
        )
        val settings = AppPreference("USD", "MM/dd/yyyy", "en")
        try {
            SqlCollectionRepository(
                CollectionLocalDataSource(store),
                StandardTestDispatcher(testScheduler),
            ).createEntry(reserved)
            SqlEventRepository(
                EventLocalDataSource(store),
                StandardTestDispatcher(testScheduler),
            ).createEvent(event)
            SqlSettingsRepository(SettingsLocalDataSource(store)).updateAppPreferences(settings)
            SqlTutorialRepository(TutorialLocalDataSource(store)).markIntroSeen()
            // Version 4 adds only this table; removing it reproduces the released v3 structure.
            store.write {
                driver.execute(null, "DROP TABLE app_notification_preference", 0)
                GoodsPocketDatabase.Schema.migrate(driver, 3, 4)
            }
            assertEquals(
                listOf(reserved),
                SqlCollectionRepository(
                    CollectionLocalDataSource(store),
                    StandardTestDispatcher(testScheduler),
                ).getAllEntries(),
            )
            assertEquals(
                listOf(event),
                SqlEventRepository(
                    EventLocalDataSource(store),
                    StandardTestDispatcher(testScheduler),
                ).getEvents(),
            )
            assertEquals(
                settings,
                SqlSettingsRepository(SettingsLocalDataSource(store)).getAppPreferences(),
            )
            assertTrue(SqlTutorialRepository(TutorialLocalDataSource(store)).hasSeenIntro())
            assertEquals(
                NotificationPreferences(),
                SqlNotificationPreferencesRepository(
                    NotificationPreferencesLocalDataSource(store),
                ).get(),
            )
        } finally {
            store.close().await()
        }
    }

    @Test
    fun persistenceFailuresAndCancellationKeepTheirOriginalMeaning() = runTest {
        val cause = IllegalStateException("Isolated unavailable database")
        val store = GoodsPocketStore({ throw cause }, StandardTestDispatcher(testScheduler))
        try {
            val repository =
                SqlNotificationPreferencesRepository(NotificationPreferencesLocalDataSource(store))
            val read = assertFailsWith<RepositoryFailure> { repository.get() }
            assertEquals(RepositoryOperation.READ, read.operation)
            assertSame(cause, read.cause)
            val write =
                assertFailsWith<RepositoryFailure> { repository.update(NotificationPreferences()) }
            assertEquals(RepositoryOperation.WRITE, write.operation)
            assertSame(cause, write.cause)
        } finally {
            store.close().await()
        }
        val cancellation = CancellationException("Canceled isolated operation")
        val canceled =
            GoodsPocketStore({ throw cancellation }, StandardTestDispatcher(testScheduler))
        try {
            val thrown = assertFailsWith<CancellationException> {
                SqlNotificationPreferencesRepository(
                    NotificationPreferencesLocalDataSource(canceled),
                ).get()
            }
            // JVM coroutine stack recovery may copy CancellationException across withContext.
            assertEquals(cancellation.message, thrown.message)
            assertTrue(thrown === cancellation || thrown.cause === cancellation)
        } finally {
            canceled.close().await()
        }
    }
}
