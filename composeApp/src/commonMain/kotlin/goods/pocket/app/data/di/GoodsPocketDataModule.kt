package goods.pocket.app.data.di

import goods.pocket.app.data.DatabaseDriverFactory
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
import goods.pocket.app.data.runtime.RandomIdGenerator
import goods.pocket.app.data.runtime.SystemAppClock
import goods.pocket.app.domain.collection.CollectionRepository
import goods.pocket.app.domain.event.EventRepository
import goods.pocket.app.domain.notification.NotificationGateway
import goods.pocket.app.domain.notification.NotificationPreferencesRepository
import goods.pocket.app.domain.service.AppClock
import goods.pocket.app.domain.service.IdGenerator
import goods.pocket.app.domain.settings.SettingsRepository
import goods.pocket.app.domain.tutorial.TutorialRepository
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO
import org.koin.core.annotation.Module
import org.koin.core.annotation.Single

@Module
class GoodsPocketDataModule {
    @Single(binds = [AppClock::class])
    fun appClock(): SystemAppClock = SystemAppClock()

    @Single(binds = [IdGenerator::class])
    fun idGenerator(): RandomIdGenerator = RandomIdGenerator()

    @Single
    fun databaseDispatcher(): CoroutineDispatcher = Dispatchers.IO

    @Single
    fun goodsPocketStore(
        driverFactory: DatabaseDriverFactory,
        dispatcher: CoroutineDispatcher,
    ): GoodsPocketStore = GoodsPocketStore(driverFactory::createDriver, dispatcher)

    @Single
    fun collectionLocalDataSource(store: GoodsPocketStore): CollectionLocalDataSource =
        CollectionLocalDataSource(store)

    @Single
    fun eventLocalDataSource(store: GoodsPocketStore): EventLocalDataSource =
        EventLocalDataSource(store)

    @Single
    fun settingsLocalDataSource(store: GoodsPocketStore): SettingsLocalDataSource =
        SettingsLocalDataSource(store)

    @Single
    fun tutorialLocalDataSource(store: GoodsPocketStore): TutorialLocalDataSource =
        TutorialLocalDataSource(store)

    @Single
    fun notificationPreferencesLocalDataSource(
        store: GoodsPocketStore,
    ): NotificationPreferencesLocalDataSource = NotificationPreferencesLocalDataSource(store)

    @Single(binds = [CollectionRepository::class])
    fun collectionRepository(
        local: CollectionLocalDataSource,
        dispatcher: CoroutineDispatcher,
    ): SqlCollectionRepository = SqlCollectionRepository(local, dispatcher)

    @Single(binds = [EventRepository::class])
    fun eventRepository(
        local: EventLocalDataSource,
        dispatcher: CoroutineDispatcher,
    ): SqlEventRepository = SqlEventRepository(local, dispatcher)

    @Single(binds = [SettingsRepository::class])
    fun settingsRepository(local: SettingsLocalDataSource): SqlSettingsRepository =
        SqlSettingsRepository(local)

    @Single(binds = [TutorialRepository::class])
    fun tutorialRepository(local: TutorialLocalDataSource): SqlTutorialRepository =
        SqlTutorialRepository(local)

    @Single(binds = [NotificationPreferencesRepository::class])
    fun notificationPreferencesRepository(
        local: NotificationPreferencesLocalDataSource,
    ): SqlNotificationPreferencesRepository = SqlNotificationPreferencesRepository(local)

    // KSP cannot match an interface-returning expect module method during platform validation.
    // Register the shared binding here; native construction stays in the platform provider.
    @Single
    fun notificationGateway(dispatcher: CoroutineDispatcher): NotificationGateway =
        PlatformDataModule().notificationGateway(dispatcher)
}
