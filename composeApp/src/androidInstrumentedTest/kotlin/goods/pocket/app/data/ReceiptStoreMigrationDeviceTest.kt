package goods.pocket.app.data

import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import app.cash.sqldelight.db.QueryResult
import app.cash.sqldelight.db.SqlDriver
import app.cash.sqldelight.db.SqlSchema
import app.cash.sqldelight.driver.android.AndroidSqliteDriver
import goods.pocket.app.data.local.CollectionLocalDataSource
import goods.pocket.app.data.local.EventLocalDataSource
import goods.pocket.app.data.local.GoodsPocketStore
import goods.pocket.app.data.local.SettingsLocalDataSource
import goods.pocket.app.data.repository.SqlCollectionRepository
import goods.pocket.app.data.repository.SqlEventRepository
import goods.pocket.app.data.repository.SqlSettingsRepository
import goods.pocket.app.db.GoodsPocketDatabase
import goods.pocket.app.domain.collection.CollectionEntry
import goods.pocket.app.domain.collection.CollectionEntryStatus
import goods.pocket.app.domain.collection.ReservationDetails
import goods.pocket.app.domain.event.Event
import goods.pocket.app.domain.event.EventType
import goods.pocket.app.domain.settings.AppPreference
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class ReceiptStoreMigrationDeviceTest {
    @Test
    fun platformMigrationBackfillsStoreOnceAndPreservesLinkedData() = runBlocking {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        check(context.packageName == "goods.pocket.app.qa")
        val name = "instrumentation-receipt-store-migration.db"
        val legacySchema =
            object : SqlSchema<QueryResult.Value<Unit>> by GoodsPocketDatabase.Schema {
                override val version: Long = 1L

                override fun create(driver: SqlDriver): QueryResult.Value<Unit> {
                    val created = GoodsPocketDatabase.Schema.create(driver)
                    // Version 1 predates these tables; their migrations must create them.
                    driver.execute(null, "DROP TABLE app_tutorial", 0)
                    driver.execute(null, "DROP TABLE app_notification_preference", 0)
                    return created
                }
            }
        fun open(schema: SqlSchema<QueryResult.Value<Unit>>): GoodsPocketStore {
            val driver = AndroidSqliteDriver(
                schema,
                context,
                name,
                callback = object : AndroidSqliteDriver.Callback(schema) {
                    override fun onConfigure(db: SupportSQLiteDatabase) {
                        db.setForeignKeyConstraintsEnabled(true)
                    }
                },
            )
            return GoodsPocketStore({ driver }, Dispatchers.IO)
        }
        val original = CollectionEntry(
            id = "legacy-received",
            name = "Figure",
            category = "goods",
            status = CollectionEntryStatus.OWNED,
            purchaseDate = "2026-11-01",
            reservationStore = "Reservation shop",
            releaseDate = "2026-12-01",
            note = "Keep note",
            reservation = ReservationDetails(
                orderDate = "2026-10-01",
                totalPrice = 12000,
                receivedAt = "2026-11-01T09:00:00Z",
            ),
            createdAt = "2026-10-01T09:00:00Z", updatedAt = "2026-11-01T09:00:00Z",
        )
        val event = Event(
            id = "linked-event",
            title = "Delivery",
            eventType = EventType.DELIVERY,
            targetDate = "2026-12-01",
            relatedEntryId = original.id,
            createdAt = original.createdAt,
            updatedAt = original.updatedAt,
        )
        val preferences =
            AppPreference(currencyCode = "JPY", dateFormat = "yyyy.MM.dd", languageCode = "en")
        context.deleteDatabase(name)
        try {
            val before = open(legacySchema)
            try {
                SqlCollectionRepository(
                    CollectionLocalDataSource(before),
                    Dispatchers.IO,
                ).createEntry(original)
                SqlEventRepository(EventLocalDataSource(before), Dispatchers.IO).createEvent(event)
                SqlSettingsRepository(
                    SettingsLocalDataSource(before),
                ).updateAppPreferences(preferences)
            } finally {
                before.close().await()
            }
            val upgraded = open(GoodsPocketDatabase.Schema)
            try {
                val collections =
                    SqlCollectionRepository(CollectionLocalDataSource(upgraded), Dispatchers.IO)
                val received = assertNotNull(collections.getEntry(original.id))
                assertEquals(original.copy(purchaseStore = original.reservationStore), received)
                assertEquals(
                    listOf(event),
                    SqlEventRepository(EventLocalDataSource(upgraded), Dispatchers.IO).getEvents(),
                )
                assertEquals(
                    preferences,
                    SqlSettingsRepository(SettingsLocalDataSource(upgraded)).getAppPreferences(),
                )
                collections.updateEntry(received.copy(purchaseStore = null))
            } finally {
                upgraded.close().await()
            }
            val reopened = open(GoodsPocketDatabase.Schema)
            try {
                val received =
                    assertNotNull(
                        SqlCollectionRepository(
                            CollectionLocalDataSource(reopened),
                            Dispatchers.IO,
                        ).getEntry(original.id),
                    )
                assertNull(received.purchaseStore)
                assertEquals(original, received)
                assertEquals(
                    listOf(event),
                    SqlEventRepository(EventLocalDataSource(reopened), Dispatchers.IO).getEvents(),
                )
                assertEquals(
                    preferences,
                    SqlSettingsRepository(SettingsLocalDataSource(reopened)).getAppPreferences(),
                )
            } finally {
                reopened.close().await()
            }
        } finally {
            context.deleteDatabase(name)
        }
    }
}
