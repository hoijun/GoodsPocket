package goods.pocket.app

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.LocalSaveableStateRegistry
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelStoreOwner
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import goods.pocket.app.data.local.GoodsPocketStore
import goods.pocket.app.di.GoodsPocketAppModule
import goods.pocket.app.domain.notification.ReminderKind
import goods.pocket.app.domain.service.IdGenerator
import goods.pocket.app.presentation.GoodsPocketApp
import goods.pocket.app.presentation.collection.CollectionOverlays
import goods.pocket.app.presentation.collection.CollectionRoute
import goods.pocket.app.presentation.collection.CollectionSegment
import goods.pocket.app.presentation.collection.CollectionViewModel
import goods.pocket.app.presentation.collection.editor.CollectionEditorViewModel
import goods.pocket.app.presentation.collection.showSavedCollectionEntry
import goods.pocket.app.presentation.component.rememberOverlayCompletionState
import goods.pocket.app.presentation.designsystem.GoodsPocketTheme
import goods.pocket.app.presentation.events.EventOverlays
import goods.pocket.app.presentation.events.EventsRoute
import goods.pocket.app.presentation.events.EventsViewModel
import goods.pocket.app.presentation.events.editor.EventEditorViewModel
import goods.pocket.app.presentation.events.showSavedEvent
import goods.pocket.app.presentation.home.HomeAction
import goods.pocket.app.presentation.home.HomeRoute
import goods.pocket.app.presentation.home.HomeViewModel
import goods.pocket.app.presentation.home.handleHomeAction
import goods.pocket.app.presentation.i18n.ProvideLocalizedResources
import goods.pocket.app.presentation.my.MyRoute
import goods.pocket.app.presentation.my.MyViewModel
import goods.pocket.app.presentation.navigation.ActiveDetail
import goods.pocket.app.presentation.navigation.ActiveEditor
import goods.pocket.app.presentation.navigation.AppDestination
import goods.pocket.app.presentation.navigation.PendingDelete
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
import goods.pocket.app.restoration.ProvideAppRestoration
import org.koin.core.KoinApplication
import org.koin.core.parameter.parametersOf
import org.koin.dsl.koinApplication
import org.koin.ksp.generated.module

@Composable
fun App() {
    ProvideAppRestoration { AppContent() }
}

@Composable
private fun AppContent() {
    val owner = viewModel<AppGraphOwner> {
        createAppGraphOwner(koinApplication { modules(GoodsPocketAppModule().module) })
    }
    val preferences =
        viewModel<AppPreferencesViewModel>(viewModelStoreOwner = owner) { owner.koin.get() }
    val date = viewModel<CurrentDateViewModel>(viewModelStoreOwner = owner) { owner.koin.get() }
    val registry = LocalSaveableStateRegistry.current
    val restoredNavigation = remember(registry) { registry?.consumeRestored("navigation") }
    val shell = viewModel<ShellViewModel>(viewModelStoreOwner = owner) {
        owner.koin.get<ShellViewModel>().also { model ->
            (restoredNavigation as? List<*>)
                ?.takeIf { values -> values.all { it is String } }
                ?.map { it as String }
                ?.let(model::restore)
        }
    }
    DisposableEffect(registry, shell) {
        val registration = registry?.registerProvider("navigation") { shell.snapshot() }
        onDispose { registration?.unregister() }
    }
    val navigation by shell.state.collectAsStateWithLifecycle()
    fun collection(): CollectionViewModel = screenModel(
        shell.screenEntry(AppDestination.Collection),
    ) { owner.koin.get { parametersOf(preferences.currencyCode) } }
    fun events(): EventsViewModel = screenModel(shell.screenEntry(AppDestination.Events)) {
        owner.koin.get { parametersOf(date.date) }
    }
    fun home(): HomeViewModel = screenModel(shell.screenEntry(AppDestination.Home)) {
        owner.koin.get { parametersOf(date.date, preferences.currencyCode) }
    }
    fun my(): MyViewModel = screenModel(shell.screenEntry(AppDestination.My)) {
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
            val homeReady = if (navigation.destination == AppDestination.Home) {
                val state by home().state.collectAsStateWithLifecycle()
                state.hasLoaded
            } else {
                false
            }
            TutorialRoute(tutorial, shell, preferences, homeReady, onReturnHome = {
                shell.peekScreenEntry(AppDestination.Collection)?.let {
                    collection().resetFilters()
                }
            }) {
                GoodsPocketApp(
                    navigation = navigation,
                    onSelectDestination = { destination ->
                        date.refresh()
                        shell.peekScreenEntry(AppDestination.Collection)?.let {
                            collection().command.cancel()
                        }
                        shell.peekScreenEntry(AppDestination.Events)?.let {
                            events().command.cancel()
                        }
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
                        shell.openQuickAdd()
                        if (shell.state.value.isQuickAddOpen) {
                            tutorial?.onActionCompleted(TutorialStep.OpenQuickAdd)
                        }
                    },
                    screen = { destination ->
                        when (destination) {
                            AppDestination.Home -> HomeRoute(home()) {
                                handleHomeAction(
                                    it,
                                    shell,
                                    ::collection,
                                    ::events,
                                )
                            }
                            AppDestination.Collection -> CollectionRoute(collection()) {
                                shell.showDetail(ActiveDetail.CollectionEntryDetail(it))
                            }
                            AppDestination.Events -> EventsRoute(events()) {
                                shell.showDetail(ActiveDetail.EventDetail(it))
                            }
                            AppDestination.My -> MyRoute(
                                viewModel = my(),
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
                        if (navigation.detail is ActiveDetail.CollectionEntryDetail ||
                            navigation.editor is ActiveEditor.CollectionEntryEditor ||
                            navigation.pendingDelete is PendingDelete.ItemDelete ||
                            navigation.pendingDelete is PendingDelete.PreorderCancel
                        ) {
                            val editor = shell.editorEntry?.let { entry ->
                                screenModel<CollectionEditorViewModel>(entry) {
                                    owner.koin.get { parametersOf(preferences.currencyCode, null) }
                                }
                            }
                            CollectionOverlays(shell, collection(), completion, editor)
                        }
                        if (navigation.detail is ActiveDetail.EventDetail ||
                            navigation.editor is ActiveEditor.EventEditor ||
                            navigation.pendingDelete is PendingDelete.EventDelete
                        ) {
                            val entries by collection().state.collectAsStateWithLifecycle()
                            val editor = shell.editorEntry?.let { entry ->
                                screenModel<EventEditorViewModel>(entry) {
                                    owner.koin.get { parametersOf(null) }
                                }
                            }
                            EventOverlays(shell, events(), entries.entries, completion, editor)
                        }
                        shell.quickAddEntry?.let { entry ->
                            key(navigation.quickAddSaveKey) {
                                val ids = owner.koin.get<IdGenerator>()
                                val collectionId = rememberSaveable(saver = CreationIdSaver) {
                                    mutableStateOf(ids.generate("entry"))
                                }
                                val eventId = rememberSaveable(saver = CreationIdSaver) {
                                    mutableStateOf(ids.generate("event"))
                                }
                                val collectionEditor =
                                    screenModel<CollectionEditorViewModel>(entry) {
                                        owner.koin.get {
                                            parametersOf(
                                                preferences.currencyCode,
                                                collectionId.value,
                                            )
                                        }
                                    }
                                val eventEditor = screenModel<EventEditorViewModel>(entry) {
                                    owner.koin.get { parametersOf(eventId.value) }
                                }
                                val entries by collection().state.collectAsStateWithLifecycle()
                                QuickAddRoute(
                                    shell, date, entries.entries, preferences, tutorial,
                                    collectionEditor, eventEditor,
                                    onCollectionIdChanged = { collectionId.value = it },
                                    onEventIdChanged = { eventId.value = it },
                                    onCollectionSaved = {
                                        collection().acceptSaved(it, isNew = true)
                                        showSavedCollectionEntry(shell, completion, it.id)
                                    },
                                    onEventSaved = { id, event ->
                                        events().acceptSaved(id, event, isNew = true)
                                        showSavedEvent(shell, completion, id)
                                    },
                                )
                            }
                        }
                        val settingsState = settings?.state?.collectAsStateWithLifecycle()?.value
                        NotificationRoute(
                            notifications,
                            notificationSettings,
                            shell,
                            isEditingSettings = settingsState?.hasActiveEdit == true,
                        ) { target ->
                            handleHomeAction(
                                when (target.kind) {
                                    ReminderKind.EVENT ->
                                        HomeAction.OpenEvent(
                                            target.id,
                                        )
                                    ReminderKind.RESERVATION ->
                                        HomeAction.OpenRecentEntry(
                                            target.id,
                                            CollectionSegment.ALL,
                                        )
                                },
                                shell,
                                ::collection,
                                ::events,
                            )
                        }
                    },
                )
            }
        }
    }
}

// Keep the original string checkpoint format when a user opts to save a separate item.
private val CreationIdSaver = Saver<MutableState<String>, String>(
    save = { it.value },
    restore = { mutableStateOf(it) },
)

internal fun createAppGraphOwner(graph: KoinApplication): AppGraphOwner {
    val store = try {
        graph.koin.get<GoodsPocketStore>()
    } catch (error: Exception) {
        graph.close()
        throw error
    }
    return AppGraphOwner(graph) { store.close().invokeOnCompletion { graph.close() } }
}

private inline fun <reified T : ViewModel> screenModel(
    owner: ViewModelStoreOwner,
    crossinline factory: () -> T,
): T = ViewModelProvider.create(owner, viewModelFactory { initializer { factory() } })[T::class]
