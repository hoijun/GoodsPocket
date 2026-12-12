package goods.pocket.app.data

import app.cash.sqldelight.driver.jdbc.sqlite.JdbcSqliteDriver
import goods.pocket.app.data.local.CollectionLocalDataSource
import goods.pocket.app.data.local.GoodsPocketStore
import goods.pocket.app.data.local.SettingsLocalDataSource
import goods.pocket.app.data.repository.SqlCollectionRepository
import goods.pocket.app.data.repository.SqlSettingsRepository
import goods.pocket.app.db.GoodsPocketDatabase
import goods.pocket.app.domain.collection.CollectionEntry
import goods.pocket.app.domain.collection.CollectionEntryStatus
import goods.pocket.app.domain.settings.AppPreference
import goods.pocket.app.presentation.settings.SettingsFormat
import goods.pocket.app.presentation.settings.SettingsViewModel
import java.nio.file.Files
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest

@OptIn(ExperimentalCoroutinesApi::class)
class SettingsFormatSqlTest {
    @Test
    fun selectedFormatsSurviveReopeningWithoutChangingStoredEntryCurrencyOrPrice() = runTest {
        val file = Files.createTempFile("settings-format", ".db").toFile()
        val url = "jdbc:sqlite:${file.absolutePath}"
        val dispatcher = StandardTestDispatcher(testScheduler)
        val entry = CollectionEntry(
            id = "won-entry",
            name = "Fixture",
            category = "goods",
            status = CollectionEntryStatus.OWNED,
            purchasePrice = 12000,
            currencyCode = "KRW",
            createdAt = "2026-10-01T00:00:00Z",
            updatedAt = "2026-10-01T00:00:00Z",
        )
        try {
            val driver = JdbcSqliteDriver(url)
            GoodsPocketDatabase.Schema.create(driver)
            val store = GoodsPocketStore({ driver }, dispatcher)
            try {
                SqlCollectionRepository(
                    CollectionLocalDataSource(store),
                    StandardTestDispatcher(testScheduler),
                ).createEntry(entry)
                val holder =
                    SettingsViewModel(
                        SqlSettingsRepository(SettingsLocalDataSource(store)),
                        backgroundScope,
                    )
                runCurrent()
                holder.openFormatEditor(SettingsFormat.CURRENCY)
                holder.selectFormat("USD")
                holder.saveFormat()
                runCurrent()
                holder.openFormatEditor(SettingsFormat.DATE)
                holder.selectFormat("dd/MM/yyyy")
                holder.saveFormat()
                runCurrent()
                assertNull(holder.state.value.formatEditor)
                assertEquals(
                    AppPreference(currencyCode = "USD", dateFormat = "dd/MM/yyyy"),
                    holder.state.value.preferences,
                )
            } finally {
                store.close().await()
            }
            val reopenedStore = GoodsPocketStore({ JdbcSqliteDriver(url) }, dispatcher)
            try {
                assertEquals(
                    AppPreference(currencyCode = "USD", dateFormat = "dd/MM/yyyy"),
                    SqlSettingsRepository(
                        SettingsLocalDataSource(reopenedStore),
                    ).getAppPreferences(),
                )
                assertEquals(
                    entry,
                    SqlCollectionRepository(
                        CollectionLocalDataSource(reopenedStore),
                        StandardTestDispatcher(testScheduler),
                    ).getEntry(entry.id),
                )
            } finally {
                reopenedStore.close().await()
            }
        } finally {
            file.delete()
        }
    }
}
