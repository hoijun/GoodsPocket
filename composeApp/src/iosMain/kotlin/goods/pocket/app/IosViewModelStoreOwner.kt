package goods.pocket.app

import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.ViewModelStoreOwner

/** Owned by one SwiftUI representable coordinator; close only when that host is dismantled. */
class IosViewModelStoreOwner : ViewModelStoreOwner {
    override val viewModelStore: ViewModelStore = ViewModelStore()

    fun close() {
        viewModelStore.clear()
    }
}
