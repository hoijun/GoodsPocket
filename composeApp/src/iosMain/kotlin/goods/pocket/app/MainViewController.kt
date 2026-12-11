package goods.pocket.app

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.window.ComposeUIViewController
import androidx.lifecycle.viewmodel.compose.LocalViewModelStoreOwner
import platform.UIKit.UIViewController

// Keep the established exported factory name used by the Swift host.
@Suppress("ktlint:standard:function-naming")
fun MainViewController(owner: IosViewModelStoreOwner): UIViewController = ComposeUIViewController {
    CompositionLocalProvider(LocalViewModelStoreOwner provides owner) {
        App()
    }
}
