@file:OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)

package goods.pocket.app

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.koin.dsl.koinApplication

class IosViewModelStoreOwnerTest {
    @Test
    fun closingHostCancelsFeaturesBeforeClosingResourcesAndCanBeRepeated() = runTest {
        Dispatchers.setMain(StandardTestDispatcher(testScheduler))
        val host = IosViewModelStoreOwner()
        var closes = 0
        var canceled = false
        val graph = koinApplication { }
        val feature = ProbeViewModel()
        val job = feature.viewModelScope.launch {
            try {
                awaitCancellation()
            } finally {
                canceled = true
            }
        }
        try {
            val owner = ViewModelProvider.create(
                host,
                viewModelFactory {
                    initializer {
                        AppGraphOwner(graph) {
                            assertTrue(job.isCancelled)
                            closes++
                            graph.close()
                        }
                    }
                },
            )[AppGraphOwner::class]
            ViewModelProvider.create(
                owner,
                viewModelFactory {
                    initializer { feature }
                },
            )[ProbeViewModel::class]
            runCurrent()
            assertTrue(job.isActive)

            host.close()
            host.close()
            runCurrent()

            assertTrue(canceled)
            assertEquals(1, closes)
        } finally {
            host.close()
            Dispatchers.resetMain()
        }
    }
    private class ProbeViewModel : ViewModel()
}
