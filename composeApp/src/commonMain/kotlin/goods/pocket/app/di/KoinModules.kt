package goods.pocket.app.di

import goods.pocket.app.data.di.GoodsPocketDataModule
import goods.pocket.app.data.di.PlatformDataModule
import goods.pocket.app.di.GoodsPocketUseCaseModule
import goods.pocket.app.domain.collection.CollectionRepository
import goods.pocket.app.domain.collection.MarkPreorderReceivedUseCase
import goods.pocket.app.domain.dashboard.GetDashboardSummaryUseCase
import goods.pocket.app.domain.dashboard.GetRecentActivitiesUseCase
import goods.pocket.app.domain.event.EventRepository
import goods.pocket.app.domain.notification.NotificationGateway
import goods.pocket.app.domain.notification.NotificationPreferencesRepository
import goods.pocket.app.domain.service.AppClock
import goods.pocket.app.domain.service.IdGenerator
import goods.pocket.app.domain.settings.SettingsRepository
import goods.pocket.app.domain.tutorial.TutorialRepository
import goods.pocket.app.presentation.collection.CollectionViewModel
import goods.pocket.app.presentation.events.EventsViewModel
import goods.pocket.app.presentation.home.HomeViewModel
import goods.pocket.app.presentation.my.MyViewModel
import goods.pocket.app.presentation.navigation.ShellViewModel
import goods.pocket.app.presentation.notifications.NotificationRuntime
import goods.pocket.app.presentation.notifications.NotificationSettingsViewModel
import goods.pocket.app.presentation.notifications.NotificationViewModel
import goods.pocket.app.presentation.preferences.AppPreferencesViewModel
import goods.pocket.app.presentation.settings.SettingsViewModel
import goods.pocket.app.presentation.time.CurrentDateViewModel
import goods.pocket.app.presentation.tutorial.TutorialViewModel
import kotlinx.coroutines.flow.StateFlow
import org.koin.core.annotation.Factory
import org.koin.core.annotation.InjectedParam
import org.koin.core.annotation.Module
import org.koin.core.annotation.Single

@Module(
    includes = [
        PlatformDataModule::class,
        GoodsPocketDataModule::class,
        GoodsPocketUseCaseModule::class,
        GoodsPocketPresentationModule::class,
    ],
)
class GoodsPocketAppModule

@Module
class GoodsPocketPresentationModule {
    @Single
    fun notificationRuntime(): NotificationRuntime = NotificationRuntime()

    @Factory
    fun notificationSettingsViewModel(
        preferences: NotificationPreferencesRepository,
        gateway: NotificationGateway,
        runtime: NotificationRuntime,
    ): NotificationSettingsViewModel = NotificationSettingsViewModel(preferences, gateway, runtime)

    @Factory
    fun shellViewModel(): ShellViewModel = ShellViewModel()

    @Factory
    fun currentDateViewModel(clock: AppClock): CurrentDateViewModel = CurrentDateViewModel(clock)

    @Factory
    fun appPreferencesViewModel(repository: SettingsRepository): AppPreferencesViewModel =
        AppPreferencesViewModel(repository)

    @Factory
    fun settingsViewModel(repository: SettingsRepository): SettingsViewModel =
        SettingsViewModel(repository)

    @Factory
    fun collectionViewModel(
        repository: CollectionRepository,
        receive: MarkPreorderReceivedUseCase,
        clock: AppClock,
        ids: IdGenerator,
        @InjectedParam currencyCode: StateFlow<String?>,
    ): CollectionViewModel =
        CollectionViewModel(repository, receive, clock, ids, currencyCode = currencyCode)

    @Factory
    fun eventsViewModel(
        repository: EventRepository,
        clock: AppClock,
        ids: IdGenerator,
        @InjectedParam date: StateFlow<String>,
    ): EventsViewModel = EventsViewModel(repository, clock, ids, date = date)

    @Factory
    fun homeViewModel(
        collection: CollectionRepository,
        events: EventRepository,
        clock: AppClock,
        dashboard: GetDashboardSummaryUseCase,
        activities: GetRecentActivitiesUseCase,
        @InjectedParam date: StateFlow<String>,
        @InjectedParam currencyCode: StateFlow<String?>,
    ): HomeViewModel = HomeViewModel(
        collection,
        events,
        clock,
        date = date,
        dashboard = dashboard,
        activities = activities,
        currencyCode = currencyCode,
    )

    @Factory
    fun myViewModel(
        collection: CollectionRepository,
        events: EventRepository,
        clock: AppClock,
        dashboard: GetDashboardSummaryUseCase,
        @InjectedParam date: StateFlow<String>,
        @InjectedParam currencyCode: StateFlow<String?>,
    ): MyViewModel = MyViewModel(
        collection,
        events,
        clock,
        date = date,
        dashboard = dashboard,
        currencyCode = currencyCode,
    )

    @Factory
    fun tutorialViewModel(repository: TutorialRepository): TutorialViewModel =
        TutorialViewModel(repository)

    @Factory
    fun notificationViewModel(
        preferences: NotificationPreferencesRepository,
        collection: CollectionRepository,
        events: EventRepository,
        settings: SettingsRepository,
        gateway: NotificationGateway,
        clock: AppClock,
        runtime: NotificationRuntime,
    ): NotificationViewModel =
        NotificationViewModel(preferences, collection, events, settings, gateway, clock, runtime)
}
