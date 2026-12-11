package goods.pocket.app.data.local

import goods.pocket.app.db.App_preference
import kotlinx.coroutines.flow.Flow

class SettingsLocalDataSource(private val store: GoodsPocketStore) {
    fun observePreferences(): Flow<List<App_preference>> =
        store.observe { it.goodsPocketDatabaseQueries.selectPreferences() }

    suspend fun getPreferences(): App_preference? = store.read {
        it.goodsPocketDatabaseQueries.selectPreferences().executeAsOneOrNull()
    }

    suspend fun savePreferences(row: App_preference): Unit = store.write {
        it.goodsPocketDatabaseQueries.upsertPreferences(
            currency_code = row.currency_code,
            date_format = row.date_format,
            language_code = row.language_code,
        )
    }
}
