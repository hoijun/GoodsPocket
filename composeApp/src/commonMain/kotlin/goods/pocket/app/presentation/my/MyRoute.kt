package goods.pocket.app.presentation.my

import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue

@Composable
fun MyRoute(holder: MyStateHolder, onOpenSettings: () -> Unit) {
    val state by holder.state.collectAsState()
    MyScreen(state, holder::retryLoad, onOpenSettings)
}
