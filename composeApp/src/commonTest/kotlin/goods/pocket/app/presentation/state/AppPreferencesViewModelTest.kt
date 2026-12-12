@file:OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)

package goods.pocket.app.presentation.state

import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import goods.pocket.app.domain.settings.AppPreference
import goods.pocket.app.domain.settings.SettingsRepository
import goods.pocket.app.presentation.preferences.AppPreferencesViewModel
import goods.pocket.app.presentation.settings.SettingsViewModel
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain

class AppPreferencesViewModelTest {
    @Test
    fun savingLanguageRestartsFailedAppObservationWithoutRepeatingTheWrite() = runTest {
        val repository = ObservedPreferencesRepository()
        repository.values.value = AppPreference()
        var subscriptions = 0
        val appReader = object : SettingsRepository by repository {
            override fun observePreferences(): Flow<AppPreference> = flow {
                if (++subscriptions == 1) {
                    emit(repository.getAppPreferences())
                    error("Interrupted settings read")
                }
                emitAll(repository.observePreferences())
            }
        }
        val app = AppPreferencesViewModel(appReader, backgroundScope)
        val settings = SettingsViewModel(repository, backgroundScope)
        runCurrent()
        assertTrue(app.state.value.hasLoaded)
        assertTrue(app.state.value.hasLoadFailure)

        settings.updateLanguage("en", app::retryLoad)
        runCurrent()
        assertEquals("en", repository.getAppPreferences().languageCode)
        assertEquals("en", app.state.value.preferences.languageCode)
        assertFalse(app.state.value.hasLoadFailure)
        assertEquals(1, repository.writes)

        settings.updateLanguage("ko", app::retryLoad)
        runCurrent()
        assertEquals("ko", app.state.value.preferences.languageCode)
        assertEquals(2, subscriptions)
        assertEquals(2, repository.writes)
    }

    @Test
    fun closingSettingsKeepsSharedPreferencesObservingUntilAppCloses() = runTest {
        Dispatchers.setMain(StandardTestDispatcher(testScheduler))
        val appStore = ViewModelStore()
        val screenStore = ViewModelStore()
        val repository = ObservedPreferencesRepository()
        try {
            val preferences = ViewModelProvider.create(
                appStore,
                viewModelFactory { initializer { AppPreferencesViewModel(repository) } },
            )[AppPreferencesViewModel::class]
            ViewModelProvider.create(
                screenStore,
                viewModelFactory { initializer { SettingsViewModel(repository) } },
            )[SettingsViewModel::class]
            runCurrent()
            assertNull(preferences.currencyCode.value)
            assertEquals(2, repository.observers)

            screenStore.clear()
            runCurrent()
            assertEquals(1, repository.observers)
            repository.values.value = AppPreference(currencyCode = "USD", languageCode = "en")
            runCurrent()

            assertEquals("USD", preferences.currencyCode.value)
            assertEquals("en", preferences.state.value.preferences.languageCode)
            appStore.clear()
            runCurrent()
            assertEquals(0, repository.observers)
        } finally {
            screenStore.clear()
            appStore.clear()
            Dispatchers.resetMain()
        }
    }
}

private class ObservedPreferencesRepository : SettingsRepository {
    var writes = 0
        private set
    val values = MutableStateFlow<AppPreference?>(null)
    var observers = 0
        private set

    override fun observePreferences(): Flow<AppPreference> = flow {
        observers++
        try {
            emitAll(values.filterNotNull())
        } finally {
            observers--
        }
    }

    override suspend fun getAppPreferences(): AppPreference = checkNotNull(values.value)

    override suspend fun updateAppPreferences(preferences: AppPreference) {
        writes++
        values.value = preferences
    }
}
