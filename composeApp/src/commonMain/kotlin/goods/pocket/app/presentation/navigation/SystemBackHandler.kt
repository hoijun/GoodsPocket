package goods.pocket.app.presentation.navigation

import androidx.compose.runtime.Composable

@Composable
internal expect fun SystemBackHandler(enabled: Boolean = true, onBack: () -> Unit)
