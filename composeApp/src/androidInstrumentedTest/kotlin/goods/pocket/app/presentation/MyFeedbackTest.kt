package goods.pocket.app.presentation

import androidx.activity.ComponentActivity
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import goods.pocket.app.presentation.designsystem.GoodsPocketTheme
import goods.pocket.app.presentation.i18n.ProvideLocalizedResources
import goods.pocket.app.presentation.my.MyScreen
import goods.pocket.app.presentation.my.MyUiState
import goods.pocket.app.presentation.state.MyPageUiModel
import org.junit.Rule
import org.junit.Test

class MyFeedbackTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()

    @Test fun failedSummaryCanRetryWithoutShowingUnknownTotals() {
        val state = mutableStateOf(MyUiState(isLoading = false, hasLoadFailure = true))
        compose.setContent {
            GoodsPocketTheme {
                ProvideLocalizedResources("ko", "KRW", "yyyy-MM-dd") {
                    MyScreen(state.value, onRetry = {
                        state.value = MyUiState()
                    }, onOpenSettings = {})
                }
            }
        }
        compose.onNodeWithText("0").assertDoesNotExist()
        compose.onNodeWithText("요약을 불러오지 못했어요").assertExists()
        compose.onNodeWithText("다시 시도").performScrollTo().performClick()
        compose.onNodeWithText("요약을 불러오는 중이에요").assertExists()
        compose.runOnIdle {
            state.value =
                MyUiState(
                    profile = MyPageUiModel(ownedItemCount = 17),
                    isLoading = false,
                    hasLoaded = true,
                )
        }
        compose.onNodeWithText("17").assertExists()
        compose.runOnIdle { state.value = state.value.copy(hasLoadFailure = true) }
        compose.onNodeWithText("17").performScrollTo().assertExists()
    }
}
