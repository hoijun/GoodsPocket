package goods.pocket.app

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import goods.pocket.app.data.local.GoodsPocketStore
import goods.pocket.app.di.GoodsPocketAppModule
import goods.pocket.app.presentation.GoodsPocketApp
import goods.pocket.app.presentation.collection.CollectionOverlays
import goods.pocket.app.presentation.collection.CollectionRoute
import goods.pocket.app.presentation.collection.CollectionViewModel
import goods.pocket.app.presentation.collection.showSavedCollectionEntry
import goods.pocket.app.presentation.component.rememberOverlayCompletionState
import goods.pocket.app.presentation.designsystem.GoodsPocketTheme
import goods.pocket.app.presentation.events.EventOverlays
import goods.pocket.app.presentation.events.EventsRoute
import goods.pocket.app.presentation.events.EventsViewModel
import goods.pocket.app.presentation.events.showSavedEvent
import goods.pocket.app.presentation.home.HomeRoute
import goods.pocket.app.presentation.home.HomeViewModel
import goods.pocket.app.presentation.home.handleHomeAction
import goods.pocket.app.presentation.i18n.ProvideLocalizedResources
import goods.pocket.app.presentation.my.MyRoute
import goods.pocket.app.presentation.my.MyViewModel
import goods.pocket.app.presentation.navigation.ActiveDetail
import goods.pocket.app.presentation.navigation.AppDestination
import goods.pocket.app.presentation.navigation.ShellViewModel
import goods.pocket.app.presentation.notifications.NotificationRoute
import goods.pocket.app.presentation.notifications.NotificationSettingsViewModel
import goods.pocket.app.presentation.notifications.NotificationViewModel
import goods.pocket.app.presentation.notifications.notificationSettingsStatus
import goods.pocket.app.presentation.preferences.AppPreferencesViewModel
import goods.pocket.app.presentation.quickadd.QuickAddRoute
import goods.pocket.app.presentation.settings.SettingsRoute
import goods.pocket.app.presentation.settings.SettingsViewModel
import goods.pocket.app.presentation.time.CurrentDateViewModel
import goods.pocket.app.presentation.tutorial.TutorialRoute
import goods.pocket.app.presentation.tutorial.TutorialStep
import goods.pocket.app.presentation.tutorial.TutorialViewModel
import org.koin.core.KoinApplication
import org.koin.core.parameter.parametersOf
import org.koin.dsl.koinApplication
import org.koin.ksp.generated.module

@Composable
fun App() {
    val owner = viewModel<AppGraphOwner> {
        createAppGraphOwner(koinApplication { modules(GoodsPocketAppModule().module) })
    }
    val preferences =
        viewModel<AppPreferencesViewModel>(viewModelStoreOwner = owner) { owner.koin.get() }
    val date = viewModel<CurrentDateViewModel>(viewModelStoreOwner = owner) { owner.koin.get() }
    val shell = viewModel<ShellViewModel>(viewModelStoreOwner = owner) { owner.koin.get() }
    val navigation by shell.state.collectAsStateWithLifecycle()
    val collection =
        viewModel<CollectionViewModel>(
            viewModelStoreOwner = shell.screenEntry(AppDestination.Collection),
        ) {
            owner.koin.get { parametersOf(preferences.currencyCode) }
        }
    val events =
        viewModel<EventsViewModel>(viewModelStoreOwner = shell.screenEntry(AppDestination.Events)) {
            owner.koin.get { parametersOf(date.date) }
        }
    val home =
        viewModel<HomeViewModel>(viewModelStoreOwner = shell.screenEntry(AppDestination.Home)) {
            owner.koin.get { parametersOf(date.date, preferences.currencyCode) }
        }
    val my = viewModel<MyViewModel>(viewModelStoreOwner = shell.screenEntry(AppDestination.My)) {
        owner.koin.get { parametersOf(date.date, preferences.currencyCode) }
    }
    val settings = if (navigation.destination == AppDestination.Settings) {
        viewModel<SettingsViewModel>(
            viewModelStoreOwner = shell.screenEntry(AppDestination.Settings),
        ) {
            owner.koin.get()
        }
    } else {
        null
    }
    val tutorialEntry = shell.tutorialEntry
    val tutorial = tutorialEntry?.let { entry ->
        viewModel<TutorialViewModel>(viewModelStoreOwner = entry) {
            owner.koin.get<TutorialViewModel>().also {
                if (navigation.tutorialReplay) it.startAgain()
            }
        }
    }
    if (tutorial != null) {
        val tutorialState by tutorial.state.collectAsStateWithLifecycle()
        LaunchedEffect(tutorialEntry.id, tutorialState) {
            if (!tutorialState.isLoading &&
                !tutorialState.hasLoadFailure &&
                !tutorialState.shouldAutoStart &&
                !tutorialState.isActive &&
                !tutorialState.isSaving &&
                !tutorialState.shouldReturnHome
            ) {
                shell.closeTutorial(tutorialEntry.id)
            }
        }
    }
    val notifications =
        viewModel<NotificationViewModel>(viewModelStoreOwner = owner) { owner.koin.get() }
    val notificationSettings = shell.notificationSettingsEntry?.let { entry ->
        viewModel<NotificationSettingsViewModel>(viewModelStoreOwner = entry) { owner.koin.get() }
    }
    val preferenceState by preferences.state.collectAsStateWithLifecycle()
    val notificationState by notifications.state.collectAsStateWithLifecycle()
    val collectionState by collection.state.collectAsStateWithLifecycle()
    val completion = rememberOverlayCompletionState(navigation, shell)
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    DisposableEffect(lifecycle, date, notifications) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                date.refresh()
                notifications.refresh()
            }
        }
        lifecycle.addObserver(observer)
        onDispose { lifecycle.removeObserver(observer) }
    }
    GoodsPocketTheme {
        ProvideLocalizedResources(
            preferenceState.preferences.languageCode,
            preferenceState.preferences.currencyCode,
            preferenceState.preferences.dateFormat,
        ) {
            TutorialRoute(tutorial, shell, preferences, home, collection, events) {
                GoodsPocketApp(
                    navigation = navigation,
                    onSelectDestination = { destination ->
                        date.refresh()
                        collection.command.cancel()
                        events.command.cancel()
                        shell.navigate(destination)
                        when (destination) {
                            AppDestination.Collection -> tutorial?.onActionCompleted(
                                TutorialStep.OpenCollection,
                            )
                            AppDestination.Events -> tutorial?.onActionCompleted(
                                TutorialStep.OpenEvents,
                            )
                            else -> Unit
                        }
                    },
                    onQuickAdd = {
                        collection.beginCreate()
                        events.beginCreate()
                        shell.openQuickAdd()
                        if (shell.state.value.isQuickAddOpen) {
                            tutorial?.onActionCompleted(TutorialStep.OpenQuickAdd)
                        }
                    },
                    screen = { destination ->
                        when (destination) {
                            AppDestination.Home -> HomeRoute(home) {
                                handleHomeAction(
                                    it,
                                    shell,
                                    collection,
                                    events,
                                )
                            }
                            AppDestination.Collection -> CollectionRoute(collection) {
                                shell.showDetail(ActiveDetail.CollectionEntryDetail(it))
                            }
                            AppDestination.Events -> EventsRoute(events) {
                                shell.showDetail(ActiveDetail.EventDetail(it))
                            }
                            AppDestination.My -> MyRoute(
                                viewModel = my,
                                notificationStatus = notificationSettingsStatus(notificationState),
                                onOpenNotifications = shell::openNotificationSettings,
                                onOpenSettings = { shell.navigate(AppDestination.Settings) },
                            )
                            AppDestination.Settings -> SettingsRoute(
                                checkNotNull(settings),
                                shell::back,
                                onReplayTutorial = {
                                    shell.openTutorial(replay = true)
                                    shell.navigate(AppDestination.Home)
                                },
                            )
                        }
                    },
                    overlays = {
                        CollectionOverlays(shell, collection, completion)
                        EventOverlays(shell, events, collectionState.entries, completion)
                        QuickAddRoute(
                            shell,
                            date,
                            collection,
                            events,
                            preferences,
                            tutorial,
                            onCollectionSaved = { showSavedCollectionEntry(shell, completion, it) },
                            onEventSaved = { showSavedEvent(shell, completion, it) },
                        )
                        NotificationRoute(
                            notifications,
                            notificationSettings,
                            shell,
                            collection,
                            events,
                        )
                    },
                )
            }
        }
    }
}

internal fun createAppGraphOwner(graph: KoinApplication): AppGraphOwner {
    val store = try {
        graph.koin.get<GoodsPocketStore>()
    } catch (error: Exception) {
        graph.close()
        throw error
    }
    return AppGraphOwner(graph) { store.close().invokeOnCompletion { graph.close() } }
}
