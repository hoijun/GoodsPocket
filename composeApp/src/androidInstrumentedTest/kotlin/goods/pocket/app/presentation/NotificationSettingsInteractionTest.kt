package goods.pocket.app.presentation

import androidx.activity.ComponentActivity
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTextReplacement
import goods.pocket.app.domain.notification.NotificationPermission
import goods.pocket.app.domain.notification.NotificationPreferences
import goods.pocket.app.presentation.designsystem.GoodsPocketTheme
import goods.pocket.app.presentation.i18n.ProvideLocalizedResources
import goods.pocket.app.presentation.notifications.NotificationSettingsSheet
import goods.pocket.app.presentation.notifications.NotificationSettingsUiState
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import org.junit.Rule
import org.junit.Test

class NotificationSettingsInteractionTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()

    @Test
    fun validDraftRequiresSaveAndRetainsBothReminderDays() {
        var saved: NotificationPreferences? = null
        showSheet(onSave = { saved = it })
        formText("예약 발매 알림").performClick()
        formText("전날").assertIsOn()
        formText("당일").assertIsOn()
        compose.runOnIdle { assertEquals(null, saved) }
        compose.onNodeWithText("저장").performClick()
        compose.runOnIdle {
            assertEquals(NotificationPreferences(reservationsEnabled = true), saved)
        }
    }

    @Test
    fun invalidHourAndMissingReminderDaysBlockSave() {
        var saves = 0
        showSheet(onSave = { saves++ })
        scrollAboveFooter(compose.onNodeWithContentDescription("시 (0–23)"))
            .performTextReplacement("24")
        compose.onNodeWithText("저장").assertIsNotEnabled()
        compose.onNodeWithContentDescription("시 (0–23)").performTextReplacement("9")
        formText("예약 발매 알림").performClick()
        formText("전날").performClick()
        formText("당일").performClick()
        compose.onNodeWithText("저장").assertIsNotEnabled()
        compose.runOnIdle { assertEquals(0, saves) }
    }

    @Test
    fun deniedPermissionOffersSystemSettingsAndCancelDoesNotSave() {
        var settingsOpens = 0
        var dismissals = 0
        var saves = 0
        showSheet(
            state = NotificationSettingsUiState(
                hasLoaded = true,
                preferences = NotificationPreferences(eventsEnabled = true),
                permission = NotificationPermission.DENIED,
            ),
            onSave = { saves++ },
            onOpenSystemSettings = { settingsOpens++ },
            onDismiss = { dismissals++ },
        )
        formText("시스템 설정 열기").performClick()
        compose.onNodeWithContentDescription("닫기").performClick()
        compose.runOnIdle {
            assertEquals(1, settingsOpens)
            assertEquals(1, dismissals)
            assertEquals(0, saves)
        }
    }

    @Test
    fun failedSettingsLaunchKeepsEditedHourAndAllowsRetry() {
        val state = mutableStateOf(
            NotificationSettingsUiState(
                hasLoaded = true,
                permission = NotificationPermission.DENIED,
            ),
        )

        var attempts = 0
        compose.setContent {
            GoodsPocketTheme {
                ProvideLocalizedResources("ko", "KRW", "yyyy-MM-dd") {
                    NotificationSettingsSheet(
                        state = state.value,
                        onSave = { error("Unexpected save") },
                        onRetryLoad = {},
                        onRetrySave = {},
                        onRetrySync = {},
                        onOpenSystemSettings = {
                            attempts++
                            state.value = state.value.copy(hasSettingsOpenFailure = attempts == 1)
                        },
                        onDismiss = { error("Unexpected dismissal") },
                    )
                }
            }
        }

        scrollAboveFooter(compose.onNodeWithContentDescription("시 (0–23)"))
            .performTextReplacement("11")
        formText("시스템 설정 열기").performClick()

        val message = "시스템 설정을 열지 못했어요. 다시 시도해 주세요."

        formText(message).assertExists()
        formText("시스템 설정 열기").performClick()
        compose.onNodeWithText(message).assertDoesNotExist()
        compose.onNodeWithText("11").assertExists()
        compose.runOnIdle { assertEquals(2, attempts) }
    }

    @Test
    fun unrelatedSyncUpdatesPreserveUnsavedTime() {
        val state = mutableStateOf(NotificationSettingsUiState(hasLoaded = true))
        compose.setContent {
            GoodsPocketTheme {
                ProvideLocalizedResources("ko", "KRW", "yyyy-MM-dd") {
                    NotificationSettingsSheet(state.value, {}, {}, {}, {}, {}, {})
                }
            }
        }
        scrollAboveFooter(compose.onNodeWithContentDescription("시 (0–23)"))
            .performTextReplacement("11")
        compose.runOnIdle { state.value = state.value.copy(scheduledCount = 3) }
        compose.onNodeWithContentDescription("시 (0–23)").assertExists()
        compose.onNodeWithText("11").assertExists()
    }

    @Test
    fun saveFailureRetainsDraftAndRetriesTheSubmittedPreferences() {
        val state = mutableStateOf(NotificationSettingsUiState(hasLoaded = true))
        var saved: NotificationPreferences? = null
        var retries = 0
        compose.setContent {
            GoodsPocketTheme {
                ProvideLocalizedResources("ko", "KRW", "yyyy-MM-dd") {
                    NotificationSettingsSheet(
                        state = state.value,
                        onSave = {
                            saved = it
                            state.value = state.value.copy(hasSaveFailure = true)
                        },
                        onRetryLoad = {},
                        onRetrySave = { retries++ },
                        onRetrySync = {},
                        onOpenSystemSettings = {},
                        onDismiss = {},
                    )
                }
            }
        }
        formText("이벤트 알림").performClick()
        compose.onNodeWithText("저장").performClick()
        formText("이벤트 알림").assertIsOn()
        compose.onNodeWithText("다시 시도").performClick()
        compose.runOnIdle {
            assertEquals(NotificationPreferences(eventsEnabled = true), saved)
            assertEquals(1, retries)
        }
    }

    @Test
    fun failedReadAndNotificationSaveHaveIndependentRetries() {
        val state = mutableStateOf(
            NotificationSettingsUiState(hasLoaded = true, hasLoadFailure = true),
        )

        var reads = 0
        var retries = 0
        compose.setContent {
            GoodsPocketTheme {
                ProvideLocalizedResources("ko", "KRW", "yyyy-MM-dd") {
                    NotificationSettingsSheet(
                        state = state.value,
                        onSave = { state.value = state.value.copy(hasSaveFailure = true) },
                        onRetryLoad = { reads++ },
                        onRetrySave = { retries++ },
                        onRetrySync = {},
                        onOpenSystemSettings = {},
                        onDismiss = {},
                    )
                }
            }
        }
        compose.onNodeWithText("저장").performClick()
        compose.onNodeWithText("다시 시도").assertExists()
        formText("다시 불러오기").performClick()
        compose.runOnIdle {
            assertEquals(1, reads)
            assertEquals(0, retries)
        }
        compose.onNodeWithText("다시 시도").performClick()
        compose.runOnIdle {
            assertEquals(1, reads)
            assertEquals(1, retries)
        }
    }

    @Test
    fun reopenedFailedSaveSubmitsOnlyTheVisiblePreferences() {
        var saved: NotificationPreferences? = null
        var retries = 0
        showSheet(
            state = NotificationSettingsUiState(hasLoaded = true, hasSaveFailure = true),
            onSave = { saved = it },
            onRetrySave = { retries++ },
        )
        compose.onNodeWithText("다시 시도").performClick()
        compose.runOnIdle {
            assertEquals(NotificationPreferences(), saved)
            assertEquals(0, retries)
        }
    }

    private fun showSheet(
        state: NotificationSettingsUiState = NotificationSettingsUiState(hasLoaded = true),
        onSave: (NotificationPreferences) -> Unit,
        onRetrySave: () -> Unit = {},
        onOpenSystemSettings: () -> Unit = {},
        onDismiss: () -> Unit = {},
    ) {
        compose.setContent {
            GoodsPocketTheme {
                ProvideLocalizedResources("ko", "KRW", "yyyy-MM-dd") {
                    NotificationSettingsSheet(
                        state = state,
                        onSave = onSave,
                        onRetryLoad = {},
                        onRetrySave = onRetrySave,
                        onRetrySync = {},
                        onOpenSystemSettings = onOpenSystemSettings,
                        onDismiss = onDismiss,
                    )
                }
            }
        }
    }

    private fun formText(text: String): SemanticsNodeInteraction =
        scrollAboveFooter(compose.onNodeWithText(text))

    private fun scrollAboveFooter(node: SemanticsNodeInteraction): SemanticsNodeInteraction {
        node.performScrollTo()
        val footerTop = compose.onNodeWithTag(
            "sheet_form_footer",
        ).fetchSemanticsNode().boundsInRoot.top
        val coveredHeight = node.fetchSemanticsNode().boundsInRoot.bottom - footerTop
        if (coveredHeight > 0f) {
            compose.onNodeWithTag("sheet_form_scroll")
                .performSemanticsAction(SemanticsActions.ScrollBy) { it(0f, coveredHeight + 12f) }
        }
        assertTrue(
            node.fetchSemanticsNode().boundsInRoot.bottom <= footerTop + 1f,
            "Form control must be above the fixed Save footer before interaction",
        )
        return node
    }
}
