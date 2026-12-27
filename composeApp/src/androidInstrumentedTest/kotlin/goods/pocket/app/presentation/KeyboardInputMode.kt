package goods.pocket.app.presentation

import androidx.activity.ComponentActivity
import androidx.compose.runtime.Composable
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.platform.InterceptPlatformTextInput
import androidx.compose.ui.test.junit4.AndroidComposeTestRule
import androidx.compose.ui.test.junit4.ComposeContentTestRule
import androidx.test.ext.junit.rules.ActivityScenarioRule
import androidx.test.platform.app.InstrumentationRegistry
import kotlinx.coroutines.awaitCancellation

/** Android의 터치 모드는 다음 Activity에도 유지되므로 테스트가 끝나면 복원한다. */
internal fun AndroidComposeTestRule<ActivityScenarioRule<ComponentActivity>, *>.withTouchMode(
    enabled: Boolean,
    block: () -> Unit,
) {
    val instrumentation = InstrumentationRegistry.getInstrumentation()

    fun isTouchMode() = runOnUiThread { activity.window.decorView.isInTouchMode }

    instrumentation.waitForIdleSync()
    val wasInTouchMode = isTouchMode()

    try {
        if (wasInTouchMode != enabled) {
            instrumentation.setInTouchMode(enabled)
            // 구형 Android는 새 창부터 변경된 입력 모드를 적용한다.
            if (isTouchMode() != enabled) {
                activityRule.scenario.recreate()
            }
            waitUntil { isTouchMode() == enabled }
        }
        block()
    } finally {
        instrumentation.setInTouchMode(wasInTouchMode)
    }
}

/** 고정된 인셋으로 배치를 검사할 때 실제 키보드가 같은 창을 움직이지 않게 한다. */
@OptIn(ExperimentalComposeUiApi::class)
internal fun ComposeContentTestRule.setContentWithoutSystemIme(content: @Composable () -> Unit) {
    setContent {
        InterceptPlatformTextInput(interceptor = { _, _ -> awaitCancellation() }, content = content)
    }
}
