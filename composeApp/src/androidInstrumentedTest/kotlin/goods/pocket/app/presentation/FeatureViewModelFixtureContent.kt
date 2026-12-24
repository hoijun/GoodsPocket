package goods.pocket.app.presentation

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import goods.pocket.app.domain.notification.ReminderKind
import goods.pocket.app.presentation.GoodsPocketApp
import goods.pocket.app.presentation.collection.CollectionOverlays
import goods.pocket.app.presentation.collection.CollectionRoute
import goods.pocket.app.presentation.collection.CollectionSegment
import goods.pocket.app.presentation.collection.showSavedCollectionEntry
import goods.pocket.app.presentation.component.rememberOverlayCompletionState
import goods.pocket.app.presentation.designsystem.GoodsPocketTheme
import goods.pocket.app.presentation.events.EventOverlays
import goods.pocket.app.presentation.events.EventsRoute
import goods.pocket.app.presentation.events.showSavedEvent
import goods.pocket.app.presentation.home.HomeRoute
import goods.pocket.app.presentation.home.handleHomeAction
import goods.pocket.app.presentation.i18n.ProvideLocalizedResources
import goods.pocket.app.presentation.my.MyRoute
import goods.pocket.app.presentation.navigation.ActiveDetail
import goods.pocket.app.presentation.navigation.AppDestination
import goods.pocket.app.presentation.notifications.NotificationRoute
import goods.pocket.app.presentation.notifications.notificationSettingsStatus
import goods.pocket.app.presentation.quickadd.QuickAddRoute
import goods.pocket.app.presentation.settings.SettingsRoute
import goods.pocket.app.presentation.tutorial.TutorialRoute
import goods.pocket.app.presentation.tutorial.TutorialStep

@Composable
fun GoodsPocketApp(fixture: FeatureViewModelFixture) {
    val shell = fixture.shell
    val date = fixture.date
    val collection = fixture.collection
    val events = fixture.events
    val settings = fixture.settings
    val tutorial = fixture.tutorial
    val notifications = fixture.notifications
    val home = fixture.home
    val my = fixture.my
    val preferences = fixture.preferences
    val navigation by shell.state.collectAsStateWithLifecycle()
    val notificationSettings = fixture.notificationSettings()
    LaunchedEffect(navigation.tutorialEntryId, navigation.tutorialReplay) {
        if (navigation.tutorialReplay) tutorial.startAgain()
    }
    val preferenceState by preferences.state.collectAsStateWithLifecycle()
    val notificationState by notifications.state.collectAsStateWithLifecycle()
    val completion = rememberOverlayCompletionState(navigation, shell)
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    DisposableEffect(lifecycle, date, notifications, preferences) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                date.refresh()
                preferences.retryLoad()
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
            val homeState by home.state.collectAsStateWithLifecycle()
            TutorialRoute(tutorial, shell, preferences, homeState.hasLoaded, onReturnHome = {
                collection.resetFilters()
            }) {
                GoodsPocketApp(
                    navigation = navigation,
                    onSelectDestination = { destination ->
                        date.refresh()
                        collection.command.cancel()
                        events.command.cancel()
                        shell.navigate(destination)
                        when (destination) {
                            AppDestination.Collection -> tutorial.onActionCompleted(
                                TutorialStep.OpenCollection,
                            )
                            AppDestination.Events -> tutorial.onActionCompleted(
                                TutorialStep.OpenEvents,
                            )
                            else -> Unit
                        }
                    },
                    onQuickAdd = {
                        shell.openQuickAdd()
                        if (shell.state.value.isQuickAddOpen) {
                            tutorial.onActionCompleted(TutorialStep.OpenQuickAdd)
                        }
                    },
                    screen = { destination ->
                        when (destination) {
                            AppDestination.Home -> HomeRoute(home) {
                                handleHomeAction(
                                    it,
                                    shell,
                                    { collection },
                                    { events },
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
                                onPreferencesSaved = preferences::retryLoad,
                                onReplayTutorial = {
                                    shell.openTutorial(replay = true)
                                    shell.navigate(AppDestination.Home)
                                },
                            )
                        }
                    },
                    overlays = {
                        CollectionOverlays(
                            shell,
                            collection,
                            completion,
                            fixture.collectionEditor(),
                        )
                        EventOverlays(
                            shell,
                            events,
                            { collection },
                            completion,
                            fixture.eventEditor(),
                        )
                        shell.quickAddEntry?.let { entry ->
                            QuickAddRoute(
                                shell,
                                navigation.quickAddTarget,
                                entry.id,
                                date,
                                { collection },
                                preferences,
                                tutorial,
                                checkNotNull(fixture.collectionEditor()),
                                checkNotNull(fixture.eventEditor()),
                                onCollectionSaved = {
                                    collection.acceptSaved(it, isNew = true)
                                    showSavedCollectionEntry(shell, completion, it.id)
                                },
                                onEventSaved = { id, saved ->
                                    events.acceptSaved(id, saved, isNew = true)
                                    showSavedEvent(shell, completion, id)
                                },
                            )
                        }
                        val settingsState by settings.state.collectAsStateWithLifecycle()
                        NotificationRoute(
                            notifications,
                            notificationSettings,
                            shell,
                            isEditingSettings = settingsState.hasActiveEdit,
                        ) { target ->
                            when (target.kind) {
                                ReminderKind.EVENT -> {
                                    events.updateType(null)
                                    shell.navigate(AppDestination.Events)
                                    shell.showDetail(ActiveDetail.EventDetail(target.id))
                                }
                                ReminderKind.RESERVATION -> {
                                    collection.resetFilters(
                                        CollectionSegment.ALL,
                                    )
                                    shell.navigate(AppDestination.Collection)
                                    shell.showDetail(ActiveDetail.CollectionEntryDetail(target.id))
                                }
                            }
                        }
                    },
                )
            }
        }
    }
}
