package goods.pocket.app

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.material3.Scaffold
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.Preview
import goods.pocket.app.presentation.designsystem.GoodsPocketImageLockedBottomBar
import goods.pocket.app.presentation.designsystem.GoodsPocketTheme
import goods.pocket.app.presentation.home.HomeScreen
import goods.pocket.app.presentation.home.HomeUiState
import goods.pocket.app.presentation.i18n.ProvideLocalizedResources
import goods.pocket.app.presentation.navigation.AppDestination

@Preview(showBackground = true, widthDp = 393, heightDp = 852)
@Composable
fun AppAndroidPreview() {
    GoodsPocketTheme {
        ProvideLocalizedResources("ko", "KRW", "yyyy-MM-dd") {
            Scaffold(
                contentWindowInsets = WindowInsets.safeDrawing,
                bottomBar = {
                    GoodsPocketImageLockedBottomBar(
                        selectedPrimaryDestination = AppDestination.Home,
                        onSelectDestination = {},
                        onQuickAdd = {},
                    )
                },
            ) { innerPadding ->
                Box(
                    Modifier.fillMaxSize()
                        .padding(innerPadding)
                        .consumeWindowInsets(innerPadding),
                ) {
                    HomeScreen(
                        state = HomeUiState(
                            currentDate = "2026-01-01",
                            isLoading = false,
                            hasLoaded = true,
                        ),
                        onAction = {},
                        onRetry = {},
                    )
                }
            }
        }
    }
}
