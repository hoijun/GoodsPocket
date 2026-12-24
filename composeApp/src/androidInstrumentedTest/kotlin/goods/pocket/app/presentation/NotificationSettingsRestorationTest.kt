package goods.pocket.app.presentation

import androidx.activity.ComponentActivity
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.junit4.StateRestorationTester
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextReplacement
import goods.pocket.app.domain.notification.NotificationPreferences
import goods.pocket.app.presentation.designsystem.GoodsPocketTheme
import goods.pocket.app.presentation.i18n.ProvideLocalizedResources
import goods.pocket.app.presentation.notifications.NotificationSettingsSheet
import goods.pocket.app.presentation.notifications.NotificationSettingsUiState
import kotlin.test.assertEquals
import kotlin.test.assertNull
import org.junit.Rule
import org.junit.Test

class NotificationSettingsRestorationTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()

    @Test
    fun recreationRetainsUnsavedNotificationChoicesAndTimeUntilSave() {
        val original = NotificationPreferences(hour = 10)
        val state = mutableStateOf(NotificationSettingsUiState(original, hasLoaded = true))
        var saved: NotificationPreferences? = null
        val restoration = StateRestorationTester(compose)
        restoration.setContent {
            GoodsPocketTheme {
                ProvideLocalizedResources("ko", "KRW", "yyyy-MM-dd") {
                    NotificationSettingsSheet(
                        state = state.value,
                        onSave = { saved = it },
                        onRetryLoad = {},
                        onRetrySave = {},
                        onRetrySync = {},
                        onOpenSystemSettings = {},
                        onDismiss = {},
                    )
                }
            }
        }
        compose.scrollAboveFooter(compose.onNodeWithText("이벤트 알림")).performClick()
        compose.scrollAboveFooter(compose.onNodeWithContentDescription("시 (0–23)"))
            .performClick().performTextReplacement("018")
        compose.scrollAboveFooter(compose.onNodeWithContentDescription("분 (0–59)"))
            .performClick().performTextReplacement("030")
        compose.runOnIdle {
            assertNull(saved)
            assertEquals(original, state.value.preferences)
        }

        compose.runOnIdle { state.value = NotificationSettingsUiState() }
        restoration.emulateSavedInstanceStateRestore()
        compose.runOnIdle { state.value = NotificationSettingsUiState(original, hasLoaded = true) }

        compose.scrollAboveFooter(compose.onNodeWithText("이벤트 알림")).assertIsOn()
        compose.scrollAboveFooter(compose.onNodeWithContentDescription("시 (0–23)"))
            .assertTextEquals("018")
        compose.scrollAboveFooter(compose.onNodeWithContentDescription("분 (0–59)"))
            .assertTextEquals("030")
        compose.runOnIdle {
            assertNull(saved)
            assertEquals(original, state.value.preferences)
        }
        compose.onNodeWithText("저장").performClick()
        compose.runOnIdle {
            assertEquals(
                NotificationPreferences(eventsEnabled = true, hour = 18, minute = 30),
                saved,
            )
        }
    }
}
