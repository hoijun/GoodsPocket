package goods.pocket.app.presentation.navigation

import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.ViewModelStoreOwner

/** A navigation entry owns its ViewModels even while its UI is temporarily absent. */
class ScreenEntry internal constructor(val id: Long) : ViewModelStoreOwner {
    override val viewModelStore: ViewModelStore = ViewModelStore()

    internal fun close() {
        viewModelStore.clear()
    }
}
