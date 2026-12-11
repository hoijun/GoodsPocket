package goods.pocket.app.data.repository

import goods.pocket.app.data.local.SettingsLocalDataSource
import goods.pocket.app.db.App_preference
import goods.pocket.app.domain.settings.AppPreference
import goods.pocket.app.domain.settings.SettingsRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

class SqlSettingsRepository(private val local: SettingsLocalDataSource) : SettingsRepository {
    override fun observePreferences(): Flow<AppPreference> = local.observePreferences()
        .map { rows -> rows.firstOrNull()?.let(::toDomain) ?: AppPreference() }
        .repositoryReads()

    override suspend fun getAppPreferences(): AppPreference = repositoryRead {
        local.getPreferences()?.let(::toDomain) ?: AppPreference()
    }

    override suspend fun updateAppPreferences(preferences: AppPreference): Unit = repositoryWrite {
        local.savePreferences(
            App_preference(
                1L,
                preferences.currencyCode,
                preferences.dateFormat,
                preferences.languageCode,
            ),
        )
    }
}

private fun toDomain(row: App_preference): AppPreference =
    AppPreference(row.currency_code, row.date_format, row.language_code)
