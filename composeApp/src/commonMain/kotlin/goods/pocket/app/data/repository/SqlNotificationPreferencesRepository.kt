package goods.pocket.app.data.repository

import goods.pocket.app.data.local.NotificationPreferencesLocalDataSource
import goods.pocket.app.db.App_notification_preference
import goods.pocket.app.domain.notification.NotificationPreferences
import goods.pocket.app.domain.notification.NotificationPreferencesRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

class SqlNotificationPreferencesRepository(
    private val local: NotificationPreferencesLocalDataSource,
) : NotificationPreferencesRepository {
    override fun observe(): Flow<NotificationPreferences> = local.observe()
        .map { rows -> rows.firstOrNull()?.let(::toDomain) ?: NotificationPreferences() }
        .repositoryReads()

    override suspend fun get(): NotificationPreferences = repositoryRead {
        local.get()?.let(::toDomain) ?: NotificationPreferences()
    }

    override suspend fun update(preferences: NotificationPreferences) {
        require(preferences.hour in 0..23 && preferences.minute in 0..59)
        require(
            !preferences.reservationsEnabled &&
                !preferences.eventsEnabled ||
                preferences.dayBefore ||
                preferences.dayOf,
        )
        repositoryWrite {
            local.save(
                App_notification_preference(
                    id = 1L,
                    reservations_enabled = if (preferences.reservationsEnabled) 1L else 0L,
                    events_enabled = if (preferences.eventsEnabled) 1L else 0L,
                    day_before = if (preferences.dayBefore) 1L else 0L,
                    day_of = if (preferences.dayOf) 1L else 0L,
                    hour = preferences.hour.toLong(),
                    minute = preferences.minute.toLong(),
                ),
            )
        }
    }
}

private fun toDomain(row: App_notification_preference): NotificationPreferences =
    NotificationPreferences(
        reservationsEnabled = row.reservations_enabled == 1L,
        eventsEnabled = row.events_enabled == 1L,
        dayBefore = row.day_before == 1L,
        dayOf = row.day_of == 1L,
        hour = row.hour.toInt(),
        minute = row.minute.toInt(),
    )
