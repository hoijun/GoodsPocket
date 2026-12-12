package goods.pocket.app.presentation.navigation

import android.os.SystemClock
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.LocalActivity
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import goods.pocket.app.presentation.i18n.tr
import goodspocket.composeapp.generated.resources.Res
import goodspocket.composeapp.generated.resources.back_again_to_exit

private const val EXIT_CONFIRMATION_MILLIS = 2_000L

@Composable
internal actual fun RootExitBackHandler(enabled: Boolean) {
    val activity = LocalActivity.current ?: return
    val context = LocalContext.current
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val message = tr(Res.string.back_again_to_exit)
    val toast = remember<Toast>(context, message) {
        Toast.makeText(context, message, Toast.LENGTH_SHORT)
    }
    var firstBackAt by remember(enabled) { mutableStateOf<Long?>(null) }
    DisposableEffect(enabled, lifecycle, toast) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_STOP) {
                firstBackAt = null
                toast.cancel()
            }
        }
        lifecycle.addObserver(observer)
        onDispose {
            lifecycle.removeObserver(observer)
            toast.cancel()
        }
    }
    BackHandler(enabled = enabled) {
        val now = SystemClock.elapsedRealtime()
        val previous = firstBackAt
        if (previous != null && now - previous <= EXIT_CONFIRMATION_MILLIS) {
            firstBackAt = null
            toast.cancel()
            activity.finish()
        } else {
            firstBackAt = now
            toast.show()
        }
    }
}
