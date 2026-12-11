package goods.pocket.app.presentation

import androidx.activity.ComponentActivity
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import goods.pocket.app.presentation.common.async.CommandState
import goods.pocket.app.presentation.designsystem.GoodsPocketTheme
import goods.pocket.app.presentation.i18n.ProvideLocalizedResources
import goods.pocket.app.presentation.settings.SettingsScreen
import goods.pocket.app.presentation.settings.SettingsUiState
import kotlin.test.assertEquals
import org.junit.Rule
import org.junit.Test

class SettingsTutorialReplayTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()

    @Test
    fun replayIsUnavailableDuringSavingAndReenabledAfterward() {
        val state = mutableStateOf(
            SettingsUiState(
                isLoading = false,
                hasLoaded = true,
                command = CommandState(isRunning = true),
            ),
        )
        var replays = 0
        compose.setContent {
            GoodsPocketTheme {
                ProvideLocalizedResources("ko", "KRW", "yyyy-MM-dd") {
                    SettingsScreen(
                        state = state.value,
                        appVersion = "1.0",
                        onOpenLicenses = {},
                        onLanguageChange = {},
                        onBack = {},
                        onRetryLoad = {},
                        onRetrySave = {},
                        onReplayTutorial = { replays++ },
                    )
                }
            }
        }
        val replay = compose.onNodeWithText("사용 방법 다시 보기")
        replay.performScrollTo().assertIsNotEnabled().performClick()
        compose.runOnIdle {
            assertEquals(0, replays)
            state.value = state.value.copy(command = CommandState())
        }
        replay.performScrollTo().assertIsEnabled().performClick()
        compose.runOnIdle { assertEquals(1, replays) }
    }

    @Test
    fun replayIsLocalizedAndAvailableWithoutLoadingPreferences() {
        var replays = 0
        compose.setContent {
            GoodsPocketTheme {
                ProvideLocalizedResources("en", "USD", "MM/dd/yyyy") {
                    SettingsScreen(
                        state = SettingsUiState(),
                        appVersion = "1.0",
                        onOpenLicenses = {},
                        onLanguageChange = {},
                        onBack = {},
                        onRetryLoad = {},
                        onRetrySave = {},
                        onReplayTutorial = { replays++ },
                    )
                }
            }
        }
        compose.onNodeWithText("Replay tutorial")
            .performScrollTo().assertIsEnabled().performClick()
        compose.runOnIdle { assertEquals(1, replays) }
    }
}
