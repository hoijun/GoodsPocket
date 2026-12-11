package goods.pocket.app

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelStoreOwner
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import goods.pocket.app.presentation.collection.CollectionViewModel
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
    private var jobs: List<Job> = emptyList()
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
        val currentJobs = listOf(
            graph, models[ShellViewModel::class], models[CurrentDateViewModel::class],
            models[NotificationViewModel::class], models[AppPreferencesViewModel::class],
            provider(navigation.screenEntry(AppDestination.Home))[HomeViewModel::class],
            provider(navigation.screenEntry(AppDestination.Collection))[CollectionViewModel::class],
            provider(navigation.screenEntry(AppDestination.Events))[EventsViewModel::class],
            provider(navigation.screenEntry(AppDestination.My))[MyViewModel::class],
        ).map { checkNotNull(it.viewModelScope.coroutineContext[Job]) }
        if (attached) {
            check(jobs.zip(currentJobs).all { (before, after) -> before === after })
        } else {
            jobs = currentJobs
            attached = true
        }
    }

    fun assertRetained() {
        capture()
        check(attached && !cleared && !canceled && jobs.size == 9 && jobs.all { it.isActive })
    }

    fun assertCleared() {
        check(attached && cleared && canceled && jobs.size == 9 && jobs.all { it.isCancelled })
        owner = null
    }

    fun status(): String =
        "attached=$attached cleared=$cleared canceled=$canceled " +
            "activeJobs=${jobs.count { it.isActive }} totalJobs=${jobs.size}"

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
