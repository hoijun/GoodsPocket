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
import goods.pocket.app.AppGraphOwner
import goods.pocket.app.MainActivity
import goods.pocket.app.data.local.GoodsPocketStore
import goods.pocket.app.data.local.TutorialLocalDataSource
import goods.pocket.app.data.repository.SqlTutorialRepository
import goods.pocket.app.db.GoodsPocketDatabase
import goods.pocket.app.presentation.navigation.AppDestination
import goods.pocket.app.presentation.navigation.ShellViewModel
import kotlin.test.assertEquals
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Before
import org.junit.Rule
import org.junit.Test

class RootExitBackTest {
    @get:Rule
    val checkpointIsolation = goods.pocket.app.testing.UiCheckpointIsolationRule()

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
                SqlTutorialRepository(TutorialLocalDataSource(store)).markIntroSeen()
            } finally {
                store.close().await()
            }
        }
        scenario = ActivityScenario.launch(MainActivity::class.java)
        compose.waitUntil(10_000) {
            var ready = false
            scenario.onActivity { activity ->
                ready = activity.viewModelStore.keys().any { it.endsWith("AppGraphOwner") }
            }
            ready
        }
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
        changeShell { it.navigate(AppDestination.Collection) }
        pressBack()

        assertEquals(Lifecycle.State.RESUMED, scenario.state)
    }

    @Test
    fun settingsBackReturnsToMyBeforeExitConfirmation() {
        changeShell {
            it.navigate(AppDestination.My)
            it.navigate(AppDestination.Settings)
        }
        pressBack()
        changeShell { assertEquals(AppDestination.My, it.state.value.destination) }
        pressBack()

        assertEquals(Lifecycle.State.RESUMED, scenario.state)
    }

    @Test
    fun sheetBackDismissesSheetAndClearsExitConfirmation() {
        pressBack()
        changeShell { it.openQuickAdd() }
        pressBack()
        compose.waitUntil(5_000) {
            compose.onAllNodesWithTag("sheet_header").fetchSemanticsNodes().isEmpty()
        }
        changeShell { assertEquals(false, it.state.value.isQuickAddOpen) }
        pressBack()

        assertEquals(Lifecycle.State.RESUMED, scenario.state)
    }

    private fun changeShell(change: (ShellViewModel) -> Unit) {
        scenario.onActivity {
            val owner = ViewModelProvider(it)[AppGraphOwner::class.java]
            change(ViewModelProvider(owner)[ShellViewModel::class.java])
        }
        compose.waitForIdle()
    }

    private fun pressBack() {
        InstrumentationRegistry.getInstrumentation().sendKeyDownUpSync(KeyEvent.KEYCODE_BACK)
        InstrumentationRegistry.getInstrumentation().waitForIdleSync()
    }
}
