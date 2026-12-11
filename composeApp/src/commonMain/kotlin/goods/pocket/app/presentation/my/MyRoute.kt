package goods.pocket.app.presentation.my

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle

@Composable
fun MyRoute(
    viewModel: MyViewModel,
    notificationStatus: String? = null,
    onOpenNotifications: (() -> Unit)? = null,
    onOpenSettings: () -> Unit,
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    MyScreen(
        state = state,
        onRetry = viewModel::retryLoad,
        notificationStatus = notificationStatus,
        onOpenNotifications = onOpenNotifications,
        onOpenSettings = onOpenSettings,
    )
}
