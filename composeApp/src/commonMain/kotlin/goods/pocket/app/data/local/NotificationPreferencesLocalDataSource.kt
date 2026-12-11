package goods.pocket.app.data.local

import goods.pocket.app.db.App_notification_preference
import kotlinx.coroutines.flow.Flow

class NotificationPreferencesLocalDataSource(private val store: GoodsPocketStore) {
    fun observe(): Flow<List<App_notification_preference>> = store.observe {
        it.notificationPreferencesQueries.selectNotificationPreferences()
    }

    suspend fun get(): App_notification_preference? = store.read {
        it.notificationPreferencesQueries.selectNotificationPreferences().executeAsOneOrNull()
    }

    suspend fun save(row: App_notification_preference): Unit = store.write {
        it.notificationPreferencesQueries.upsertNotificationPreferences(
            reservations_enabled = row.reservations_enabled,
            events_enabled = row.events_enabled,
            day_before = row.day_before,
            day_of = row.day_of,
            hour = row.hour,
            minute = row.minute,
        )
    }
}
