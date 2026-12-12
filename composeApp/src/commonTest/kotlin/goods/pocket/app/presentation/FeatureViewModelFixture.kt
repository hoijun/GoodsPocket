package goods.pocket.app.presentation

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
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
import goods.pocket.app.presentation.collection.editor.CollectionDraft
import goods.pocket.app.presentation.collection.editor.CollectionEditorViewModel
import goods.pocket.app.presentation.events.EventsViewModel
import goods.pocket.app.presentation.events.editor.EventDraft
import goods.pocket.app.presentation.events.editor.EventEditorViewModel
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
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob

// Test-only assembly; production resolves each ViewModel independently from the host store.
class FeatureViewModelFixtureFactory(
    private val collection: CollectionRepository,
    private val events: EventRepository,
    private val settings: SettingsRepository,
    private val clock: AppClock,
    private val ids: IdGenerator,
    private val receive: MarkPreorderReceivedUseCase,
    private val dashboard: GetDashboardSummaryUseCase,
    private val activities: GetRecentActivitiesUseCase,
    private val tutorial: TutorialRepository,
    private val notificationPreferences: NotificationPreferencesRepository,
    private val notificationGateway: NotificationGateway,
) {
    fun create(
        parentScope: CoroutineScope,
        store: ViewModelStore = ViewModelStore(),
    ): FeatureViewModelFixture {
        fun featureScope() = CoroutineScope(
            parentScope.coroutineContext + SupervisorJob(parentScope.coroutineContext[Job]),
        )
        val runtime = NotificationRuntime()
        val date = own(store) { CurrentDateViewModel(clock, featureScope()) }
        val settingsHolder = own(store) { SettingsViewModel(settings, featureScope()) }
        val preferences = own(store) { AppPreferencesViewModel(settings, featureScope()) }
        val currencyCode = preferences.currencyCode
        return FeatureViewModelFixture(
            store = store,
            collectionEditorFactory = {
                CollectionEditorViewModel(collection, clock, ids, currencyCode, featureScope())
            },
            eventEditorFactory = { EventEditorViewModel(events, clock, ids, featureScope()) },
            notificationSettingsFactory = {
                NotificationSettingsViewModel(
                    notificationPreferences,
                    notificationGateway,
                    runtime,
                    featureScope(),
                )
            },
            shell = own(store) { ShellViewModel(ids) },
            date = date,
            collection = own(store) {
                CollectionViewModel(
                    collection,
                    receive,
                    clock,
                    featureScope(),
                    currencyCode,
                )
            },
            events = own(store) { EventsViewModel(events, clock, featureScope(), date.date) },
            settings = settingsHolder,
            preferences = preferences,
            tutorial = own(store) { TutorialViewModel(tutorial, featureScope()) },
            notifications = own(store) {
                NotificationViewModel(
                    notificationPreferences,
                    collection,
                    events,
                    settings,
                    notificationGateway,
                    clock,
                    runtime,
                    featureScope(),
                )
            },
            home = own(store) {
                HomeViewModel(
                    collection,
                    events,
                    clock,
                    featureScope(),
                    date.date,
                    dashboard,
                    activities,
                    currencyCode,
                )
            },
            my = own(store) {
                MyViewModel(
                    collection,
                    events,
                    clock,
                    featureScope(),
                    date.date,
                    dashboard,
                    currencyCode,
                )
            },
        )
    }
}

class FeatureViewModelFixture internal constructor(
    private val store: ViewModelStore,
    private val collectionEditorFactory: () -> CollectionEditorViewModel,
    private val eventEditorFactory: () -> EventEditorViewModel,
    private val notificationSettingsFactory: () -> NotificationSettingsViewModel,
    val shell: ShellViewModel,
    val date: CurrentDateViewModel,
    val collection: CollectionViewModel,
    val events: EventsViewModel,
    val settings: SettingsViewModel,
    val preferences: AppPreferencesViewModel,
    val tutorial: TutorialViewModel,
    val notifications: NotificationViewModel,
    val home: HomeViewModel,
    val my: MyViewModel,
) {

    fun collectionEditor(): CollectionEditorViewModel? =
        (shell.editorEntry ?: shell.quickAddEntry)?.let {
            own(it.viewModelStore, collectionEditorFactory)
        }

    fun eventEditor(): EventEditorViewModel? = (shell.editorEntry ?: shell.quickAddEntry)?.let {
        own(it.viewModelStore, eventEditorFactory)
    }

    fun saveCollection(
        draft: CollectionDraft,
        entryId: String? = null,
        onSuccess: (String) -> Unit,
    ) {
        if (shell.editorEntry == null && shell.quickAddEntry == null) shell.openQuickAdd()
        val original = entryId?.let { collection.state.value.entry(it) }
        if (entryId != null && original == null) return
        checkNotNull(collectionEditor()).save(draft, original) { saved ->
            collection.acceptSaved(saved, entryId == null)
            onSuccess(saved.id)
        }
    }

    fun saveEvent(draft: EventDraft, eventId: String? = null, onSuccess: (String) -> Unit) {
        if (shell.editorEntry == null && shell.quickAddEntry == null) shell.openQuickAdd()
        val original = eventId?.let { events.state.value.event(it) }
        if (eventId != null && original == null) return
        checkNotNull(eventEditor()).save(draft, original) { id, saved ->
            events.acceptSaved(id, saved, eventId == null)
            onSuccess(id)
        }
    }

    fun notificationSettings(): NotificationSettingsViewModel? =
        shell.notificationSettingsEntry?.let { entry ->
            own(entry.viewModelStore, notificationSettingsFactory)
        }

    fun close() {
        store.clear()
    }
}

private inline fun <reified T : ViewModel> own(
    store: ViewModelStore,
    crossinline create: () -> T,
): T = ViewModelProvider.create(store, viewModelFactory { initializer { create() } })[T::class]
