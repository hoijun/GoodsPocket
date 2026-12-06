package goods.pocket.app.presentation

import android.os.SystemClock
import android.view.KeyEvent
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.ViewModelProvider
import androidx.test.core.app.ActivityScenario
import androidx.test.platform.app.InstrumentationRegistry
import app.cash.sqldelight.driver.android.AndroidSqliteDriver
import goods.pocket.app.MainActivity
import goods.pocket.app.data.local.GoodsPocketStore
import goods.pocket.app.data.repository.SqlTutorialRepository
import goods.pocket.app.db.GoodsPocketDatabase
import goods.pocket.app.presentation.navigation.AppDestination
import kotlin.test.assertEquals
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Before
import org.junit.Rule
import org.junit.Test

class RootExitBackTest {
    @get:Rule val compose = createEmptyComposeRule()

    private lateinit var scenario: ActivityScenario<MainActivity>

    @Before
    fun launchIsolatedApp() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        check(context.packageName == "goods.pocket.app.qa")
        runBlocking {
            val store = GoodsPocketStore(
                driverProvider = {
                    AndroidSqliteDriver(
                        schema = GoodsPocketDatabase.Schema,
                        context = context,
                        name = "GoodsPocket-v2.db",
                    )
                },
                dispatcher = Dispatchers.IO,
            )
            try {
                SqlTutorialRepository(store).markIntroSeen()
            } finally {
                store.close().await()
            }
        }
        scenario = ActivityScenario.launch(MainActivity::class.java)
        compose.waitForIdle()
    }

    @After
    fun closeApp() {
        scenario.close()
    }

    @Test
    fun firstBackKeepsRootScreenInForeground() {
        pressBack()

        assertEquals(Lifecycle.State.RESUMED, scenario.state)
    }

    @Test
    fun secondBackWithinTwoSecondsFinishesActivity() {
        pressBack()
        pressBack()

        compose.waitUntil(5_000) { scenario.state == Lifecycle.State.DESTROYED }
        assertEquals(Lifecycle.State.DESTROYED, scenario.state)
    }

    @Test
    fun expiredFirstBackRequiresAnotherConfirmation() {
        pressBack()
        SystemClock.sleep(2_100)
        pressBack()

        assertEquals(Lifecycle.State.RESUMED, scenario.state)
    }

    @Test
    fun returningFromBackgroundRequiresAnotherConfirmation() {
        pressBack()
        scenario.moveToState(Lifecycle.State.CREATED)
        scenario.moveToState(Lifecycle.State.RESUMED)
        pressBack()

        assertEquals(Lifecycle.State.RESUMED, scenario.state)
    }

    @Test
    fun selectingAnotherRootTabClearsExitConfirmation() {
        pressBack()
        changeSession { it.shell.navigate(AppDestination.Collection) }
        pressBack()

        assertEquals(Lifecycle.State.RESUMED, scenario.state)
    }

    @Test
    fun settingsBackReturnsToMyBeforeExitConfirmation() {
        changeSession {
            it.shell.navigate(AppDestination.My)
            it.shell.navigate(AppDestination.Settings)
        }
        pressBack()
        changeSession { assertEquals(AppDestination.My, it.shell.state.value.destination) }
        pressBack()

        assertEquals(Lifecycle.State.RESUMED, scenario.state)
    }

    @Test
    fun sheetBackDismissesSheetAndClearsExitConfirmation() {
        pressBack()
        changeSession { it.shell.openQuickAdd() }
        pressBack()
        compose.waitUntil(5_000) {
            compose.onAllNodesWithTag("sheet_header").fetchSemanticsNodes().isEmpty()
        }
        changeSession { assertEquals(false, it.shell.state.value.isQuickAddOpen) }
        pressBack()

        assertEquals(Lifecycle.State.RESUMED, scenario.state)
    }

    private fun changeSession(change: (PresentationSession) -> Unit) {
        scenario.onActivity {
            change(ViewModelProvider(it)[PresentationSessionViewModel::class.java].session)
        }
        compose.waitForIdle()
    }

    private fun pressBack() {
        InstrumentationRegistry.getInstrumentation().sendKeyDownUpSync(KeyEvent.KEYCODE_BACK)
        InstrumentationRegistry.getInstrumentation().waitForIdleSync()
    }
}
