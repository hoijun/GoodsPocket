package goods.pocket.app

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.ViewModelStoreOwner
import org.koin.core.Koin
import org.koin.core.KoinApplication

/** Retains the DI graph and lifecycle store, without owning feature state or constructing features. */
class AppGraphOwner(private val graph: KoinApplication, private val closeResources: () -> Unit) :
    ViewModel(),
    ViewModelStoreOwner {
    override val viewModelStore: ViewModelStore = ViewModelStore()
    val koin: Koin get() = graph.koin

    override fun onCleared() {
        // Cancel every feature before closing the shared database; store iteration order is irrelevant.
        viewModelStore.clear()
        closeResources()
    }
}
