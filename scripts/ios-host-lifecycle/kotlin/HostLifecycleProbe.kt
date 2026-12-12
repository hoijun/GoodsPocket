package goods.pocket.app

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelStoreOwner
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import goods.pocket.app.presentation.collection.CollectionViewModel
import goods.pocket.app.presentation.collection.editor.CollectionEditorViewModel
import goods.pocket.app.presentation.events.editor.EventEditorViewModel
import goods.pocket.app.presentation.navigation.ActiveEditor
import goods.pocket.app.presentation.navigation.QuickAddTarget
import goods.pocket.app.presentation.events.EventsViewModel
import goods.pocket.app.presentation.home.HomeViewModel
import goods.pocket.app.presentation.my.MyViewModel
import goods.pocket.app.presentation.navigation.ShellViewModel
import goods.pocket.app.presentation.navigation.AppDestination
import goods.pocket.app.presentation.preferences.AppPreferencesViewModel
import goods.pocket.app.presentation.notifications.NotificationSettingsViewModel
import goods.pocket.app.presentation.notifications.NotificationViewModel
import goods.pocket.app.presentation.settings.SettingsViewModel
import goods.pocket.app.presentation.time.CurrentDateViewModel
import goods.pocket.app.presentation.tutorial.TutorialViewModel
import kotlinx.coroutines.Job
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.launch

object HostLifecycleProbe {
    private var attached = false
    private var cleared = false
    private var canceled = false
    private var jobs: Map<String, Job> = emptyMap()
    private val transientJobs = mutableListOf<Job>()
    private var lastEditorJob: Job? = null
    private var quickEntryId: Long? = null
    private var quickCollectionJob: Job? = null
    private var savedCreationId: String? = null
    private var previousRootJob: Job? = null
    private var quickEventJob: Job? = null
    private var owner: IosViewModelStoreOwner? = null

    fun bind(owner: IosViewModelStoreOwner) {
        this.owner = owner
    }

    private fun provider(owner: ViewModelStoreOwner): ViewModelProvider =
        ViewModelProvider.create(owner, viewModelFactory {
            initializer<ViewModel> { error("Production App must create the ViewModel before lookup") }
        })

    private fun shell(): ShellViewModel =
        provider(provider(checkNotNull(owner))[AppGraphOwner::class])[ShellViewModel::class]

    private var lastSettingsJob: Job? = null
    private var lastTutorialJob: Job? = null

    fun assertInitiallyLazy() {
        check(shell().peekScreenEntry(AppDestination.Collection) == null)
        check(shell().peekScreenEntry(AppDestination.Events) == null)
        check(shell().peekScreenEntry(AppDestination.My) == null)
        assertRetained()
        check(jobs.size == 6)
    }

    fun assertAllTabsCreated() {
        assertRetained()
        check(jobs.size == 9)
    }

    fun openCollectionEditor() {
        shell().showEditor(ActiveEditor.CollectionEntryEditor("lifecycle-missing-entry"))
    }

    fun captureCollectionEditor() {
        val vm = provider(checkNotNull(shell().editorEntry))[CollectionEditorViewModel::class]
        lastEditorJob = checkNotNull(vm.viewModelScope.coroutineContext[Job]).also {
            check(it.isActive)
            transientJobs += it
        }
    }

    fun openEventEditor() {
        shell().showEditor(ActiveEditor.EventEditor("lifecycle-missing-event"))
    }

    fun captureEventEditor() {
        val vm = provider(checkNotNull(shell().editorEntry))[EventEditorViewModel::class]
        lastEditorJob = checkNotNull(vm.viewModelScope.coroutineContext[Job]).also {
            check(it.isActive)
            transientJobs += it
        }
    }

    fun closeEditor() { shell().closeEditor() }

    fun assertEditorClosed() {
        check(shell().editorEntry == null)
        check(checkNotNull(lastEditorJob).isCancelled)
        assertRetained()
    }

    fun openQuickAdd() { shell().openQuickAdd() }

    fun captureQuickCollection() {
        val entry = checkNotNull(shell().quickAddEntry)
        if (quickEntryId != entry.id) {
            check(quickCollectionJob?.isCancelled != false)
            check(quickEventJob?.isCancelled != false)
            quickEntryId = entry.id
            quickEventJob = null
        }
        val vm = provider(entry)[CollectionEditorViewModel::class]
        savedCreationId = vm.creationId
        quickCollectionJob = checkNotNull(vm.viewModelScope.coroutineContext[Job]).also {
            check(it.isActive)
            transientJobs += it
        }
    }

    fun prepareForRestoredHost() {
        check(cleared && canceled && jobs.values.all { it.isCancelled })
        previousRootJob = jobs["graph"]
        jobs = emptyMap()
        attached = false
        cleared = false
        canceled = false
    }

    fun assertRestoredQuick() {
        check(shell().tutorialEntry == null)
        val graph = provider(checkNotNull(owner))[AppGraphOwner::class]
        val notifications = provider(graph)[NotificationViewModel::class]
        check(notifications.state.value.hasLoaded)
        check(notifications.state.value.preferences.hour == 18)
        check(notifications.state.value.preferences.minute == 30)
        check(shell().state.value.isQuickAddOpen)
        val entry = checkNotNull(shell().quickAddEntry)
        val vm = provider(entry)[CollectionEditorViewModel::class]
        check(vm.creationId == savedCreationId)
        check(checkNotNull(quickCollectionJob).isCancelled)
        check(vm.viewModelScope.coroutineContext[Job] !== quickCollectionJob)
        captureQuickCollection()
        assertRetained()
        check(jobs["graph"] !== previousRootJob)
        check(checkNotNull(previousRootJob).isCancelled)
    }

    fun switchQuickToEvent() { shell().selectQuickAddTarget(QuickAddTarget.EVENT) }

    fun captureQuickEvent() {
        val vm = provider(checkNotNull(shell().quickAddEntry))[EventEditorViewModel::class]
        quickEventJob = checkNotNull(vm.viewModelScope.coroutineContext[Job]).also {
            check(it.isActive)
            transientJobs += it
        }
        assertQuickRetained()
    }

    fun assertQuickRetained() {
        val entry = checkNotNull(shell().quickAddEntry)
        check(entry.id == quickEntryId)
        val collection = provider(entry)[CollectionEditorViewModel::class]
        check(collection.viewModelScope.coroutineContext[Job] === quickCollectionJob)
        check(checkNotNull(quickCollectionJob).isActive)
        quickEventJob?.let { expected ->
            val event = provider(entry)[EventEditorViewModel::class]
            check(event.viewModelScope.coroutineContext[Job] === expected && expected.isActive)
        }
    }

    fun closeQuickAdd() { shell().closeQuickAdd() }

    fun assertQuickClosed() {
        check(shell().quickAddEntry == null)
        check(checkNotNull(quickCollectionJob).isCancelled)
        check(quickEventJob?.isCancelled != false)
        assertRetained()
    }

    fun switchTab(index: Int) { shell().navigate(AppDestination.primaryDestinations[index]) }

    fun setQuery() {
        provider(shell().screenEntry(AppDestination.Collection))[CollectionViewModel::class]
            .updateQuery("retained query")
    }

    fun assertQueryRetained() {
        check(provider(shell().screenEntry(AppDestination.Collection))[CollectionViewModel::class]
            .state.value.query == "retained query")
        assertRetained()
    }

    fun openSettings() { shell().navigate(AppDestination.Settings) }

    fun captureSettings() {
        val vm = provider(shell().screenEntry(AppDestination.Settings))[SettingsViewModel::class]
        val job = checkNotNull(vm.viewModelScope.coroutineContext[Job])
        check(job.isActive && job !== lastSettingsJob)
        check(lastSettingsJob?.isCancelled != false)
        lastSettingsJob = job
    }

    fun closeSettings() { shell().back() }

    fun assertSettingsClosed() {
        check(shell().state.value.settingsEntryId == null)
        check(checkNotNull(lastSettingsJob).isCancelled)
        assertRetained()
    }

    private var lastNotificationSettingsJob: Job? = null

    fun openNotificationSettings() { shell().openNotificationSettings() }

    fun captureNotificationSettings() {
        val vm = provider(checkNotNull(shell().notificationSettingsEntry))[NotificationSettingsViewModel::class]
        val job = checkNotNull(vm.viewModelScope.coroutineContext[Job])
        check(job.isActive && job !== lastNotificationSettingsJob)
        check(lastNotificationSettingsJob?.isCancelled != false)
        lastNotificationSettingsJob = job
    }

    fun saveNotificationTime() {
        val entry = checkNotNull(shell().notificationSettingsEntry)
        val vm = provider(entry)[NotificationSettingsViewModel::class]
        check(vm.state.value.hasLoaded && vm.state.value.saveRevision == 0)
        vm.savePreferences(vm.state.value.preferences.copy(hour = 18, minute = 30))
    }

    fun closeNotificationSettings() { shell().back() }

    fun assertNotificationSettingsClosed() {
        check(shell().notificationSettingsEntry == null)
        check(checkNotNull(lastNotificationSettingsJob).isCancelled)
        assertRetained()
    }

    fun openTutorial() {
        shell().navigate(AppDestination.Home)
        shell().openTutorial(replay = true)
    }

    fun skipTutorial() {
        val vm = provider(checkNotNull(shell().tutorialEntry))[TutorialViewModel::class]
        check(vm.state.value.isActive)
        val job = checkNotNull(vm.viewModelScope.coroutineContext[Job])
        check(job.isActive && job !== lastTutorialJob)
        lastTutorialJob = job
        vm.skip()
    }

    fun assertTutorialClosed() {
        check(shell().tutorialEntry == null)
        check(checkNotNull(lastTutorialJob).isCancelled)
        assertRetained()
    }

    private fun capture() {
        val root = ViewModelProvider.create(checkNotNull(owner), viewModelFactory {
            initializer<ViewModel> { error("Production App must create its graph before capture") }
        })
        val graph = root[AppGraphOwner::class]
        ViewModelProvider.create(checkNotNull(owner), viewModelFactory {
            initializer { ProbeViewModel() }
        })[ProbeViewModel::class]
        val models = ViewModelProvider.create(graph, viewModelFactory {
            initializer<ViewModel> { error("Probe must retrieve existing feature ViewModels") }
        })
        val navigation = models[ShellViewModel::class]
        val current = linkedMapOf<String, ViewModel>(
            "graph" to graph,
            "shell" to models[ShellViewModel::class],
            "date" to models[CurrentDateViewModel::class],
            "notifications" to models[NotificationViewModel::class],
            "preferences" to models[AppPreferencesViewModel::class],
        )
        navigation.peekScreenEntry(AppDestination.Home)?.let {
            current["home"] = provider(it)[HomeViewModel::class]
        }
        navigation.peekScreenEntry(AppDestination.Collection)?.let {
            current["collection"] = provider(it)[CollectionViewModel::class]
        }
        navigation.peekScreenEntry(AppDestination.Events)?.let {
            current["events"] = provider(it)[EventsViewModel::class]
        }
        navigation.peekScreenEntry(AppDestination.My)?.let {
            current["my"] = provider(it)[MyViewModel::class]
        }
        val currentJobs = current.mapValues { checkNotNull(it.value.viewModelScope.coroutineContext[Job]) }
        check(jobs.all { (key, before) -> currentJobs[key] === before })
        jobs = currentJobs
        attached = true
    }

    fun assertRetained() {
        capture()
        check(attached && !cleared && !canceled && jobs.size in 6..9 && jobs.values.all { it.isActive })
    }

    fun assertCleared() {
        check(attached && cleared && canceled && jobs.size in 6..9 && jobs.values.all { it.isCancelled }
            && transientJobs.all { it.isCancelled })
        owner = null
    }

    fun status(): String =
        "attached=$attached cleared=$cleared canceled=$canceled " +
            "activeJobs=${jobs.values.count { it.isActive }} totalJobs=${jobs.size}"

    private class ProbeViewModel : ViewModel() {
        init {
            viewModelScope.launch {
                try {
                    awaitCancellation()
                } finally {
                    canceled = true
                }
            }
        }

        override fun onCleared() {
            cleared = true
        }
    }
}
