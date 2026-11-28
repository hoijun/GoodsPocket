package goods.pocket.app.presentation.settings

import androidx.activity.compose.BackHandler
import androidx.compose.runtime.Composable

@Composable
internal actual fun SettingsSystemBackHandler(onBack: () -> Unit) {
    BackHandler(onBack = onBack)
}
