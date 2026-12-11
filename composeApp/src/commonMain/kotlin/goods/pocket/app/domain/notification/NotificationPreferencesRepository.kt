package goods.pocket.app.domain.notification

import kotlinx.coroutines.flow.Flow

interface NotificationPreferencesRepository {
    fun observe(): Flow<NotificationPreferences>
    suspend fun get(): NotificationPreferences
    suspend fun update(preferences: NotificationPreferences)
}
