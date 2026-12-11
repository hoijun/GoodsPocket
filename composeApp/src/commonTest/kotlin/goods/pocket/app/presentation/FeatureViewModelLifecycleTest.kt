package goods.pocket.app.presentation

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import goods.pocket.app.domain.settings.AppPreference
import goods.pocket.app.domain.settings.SettingsRepository
import goods.pocket.app.presentation.settings.SettingsViewModel
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain

@OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
class FeatureViewModelLifecycleTest {
    @Test
    fun clearingOneFeatureCancelsOnlyItsObservers() = runTest {
        val firstRepository = ObservedSettings()
        val secondRepository = ObservedSettings()
        Dispatchers.setMain(StandardTestDispatcher(testScheduler))
        val first = SettingsViewModel(firstRepository)
        val second = SettingsViewModel(secondRepository)
        val firstStore = ViewModelStore()
        val secondStore = ViewModelStore()
        try {
            val firstModel = assertIs<ViewModel>(first)
            val secondModel = assertIs<ViewModel>(second)
            ViewModelProvider.create(
                firstStore,
                viewModelFactory {
                    initializer { firstModel }
                },
            )[ViewModel::class]
            ViewModelProvider.create(
                secondStore,
                viewModelFactory {
                    initializer { secondModel }
                },
            )[ViewModel::class]
            runCurrent()
            assertEquals(1, firstRepository.observers)
            assertEquals(1, secondRepository.observers)
            firstStore.clear()
            runCurrent()
            assertEquals(0, firstRepository.observers)
            assertEquals(1, secondRepository.observers)
            secondStore.clear()
            runCurrent()
            assertEquals(0, secondRepository.observers)
        } finally {
            firstStore.clear()
            secondStore.clear()
            Dispatchers.resetMain()
        }
    }
}

private class ObservedSettings : SettingsRepository {
    var observers = 0
    override fun observePreferences(): Flow<AppPreference> = flow {
        observers++
        try {
            emit(AppPreference())
            awaitCancellation()
        } finally {
            observers--
        }
    }
    override suspend fun getAppPreferences(): AppPreference = AppPreference()
    override suspend fun updateAppPreferences(preferences: AppPreference) = Unit
}
