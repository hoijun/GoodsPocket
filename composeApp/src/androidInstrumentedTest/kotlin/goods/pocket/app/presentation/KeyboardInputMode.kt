package goods.pocket.app.presentation

import androidx.activity.ComponentActivity
import androidx.compose.ui.test.junit4.AndroidComposeTestRule
import androidx.test.platform.app.InstrumentationRegistry

/** Android의 터치 모드는 다음 Activity에도 유지되므로 테스트가 끝나면 복원한다. */
internal fun AndroidComposeTestRule<*, ComponentActivity>.withTouchMode(
    enabled: Boolean,
    block: () -> Unit,
) {
    val instrumentation = InstrumentationRegistry.getInstrumentation()
    val root = runOnIdle { activity.window.decorView }
    val wasInTouchMode = runOnIdle { root.isInTouchMode }
    if (wasInTouchMode == enabled) return block()

    fun switchMode(touch: Boolean) {
        instrumentation.setInTouchMode(touch)
        waitUntil { runOnUiThread { root.isInTouchMode == touch } }
    }

    try {
        switchMode(enabled)
        block()
    } finally {
        switchMode(wasInTouchMode)
    }
}
