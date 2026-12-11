package goods.pocket.app.presentation

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.ui.Modifier
import goods.pocket.app.presentation.designsystem.GoodsPocketImageLockedBottomBar
import goods.pocket.app.presentation.designsystem.goodsPocketChromeFor
import goods.pocket.app.presentation.navigation.AppDestination
import goods.pocket.app.presentation.navigation.RootExitBackHandler
import goods.pocket.app.presentation.navigation.ShellUiState
import goods.pocket.app.presentation.tutorial.LocalTutorialInteraction
import goods.pocket.app.presentation.tutorial.TutorialStep
import goods.pocket.app.presentation.tutorial.tutorialSemantics

@Composable
fun GoodsPocketApp(
    navigation: ShellUiState,
    onSelectDestination: (AppDestination) -> Unit,
    onQuickAdd: () -> Unit,
    screen: @Composable (AppDestination) -> Unit,
    overlays: @Composable () -> Unit,
) {
    val shell = navigation
    val tutorial = LocalTutorialInteraction.current
    key(shell.destination) {
        RootExitBackHandler(
            enabled = tutorial?.state?.isActive != true &&
                shell.destination != AppDestination.Settings &&
                !shell.isNotificationSettingsOpen &&
                !shell.isQuickAddOpen &&
                shell.detail == null &&
                shell.editor == null &&
                shell.pendingDelete == null,
        )
    }
    val chrome = goodsPocketChromeFor(shell.destination)
    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        contentWindowInsets = WindowInsets.safeDrawing,
        bottomBar = {
            if (chrome.showBottomBar) {
                GoodsPocketImageLockedBottomBar(
                    selectedPrimaryDestination = shell.primaryDestination,
                    onSelectDestination = onSelectDestination,
                    onQuickAdd = onQuickAdd,
                )
            }
        },
    ) { innerPadding ->
        Box(
            Modifier.fillMaxSize()
                .padding(innerPadding)
                .consumeWindowInsets(innerPadding)
                .then(
                    if (tutorial?.state?.step ==
                        TutorialStep.ChooseReservedFilter
                    ) {
                        Modifier
                    } else {
                        Modifier.tutorialSemantics()
                    },
                ),
        ) {
            screen(shell.destination)
        }
    }
    overlays()
}
