package goods.pocket.app.presentation

import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.ViewModelProvider
import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.test.core.app.ActivityScenario
import androidx.test.platform.app.InstrumentationRegistry
import app.cash.sqldelight.driver.android.AndroidSqliteDriver
import goods.pocket.app.AppGraphOwner
import goods.pocket.app.MainActivity
import goods.pocket.app.data.local.CollectionLocalDataSource
import goods.pocket.app.data.local.EventLocalDataSource
import goods.pocket.app.data.local.GoodsPocketStore
import goods.pocket.app.data.local.SettingsLocalDataSource
import goods.pocket.app.data.local.TutorialLocalDataSource
import goods.pocket.app.data.repository.SqlCollectionRepository
import goods.pocket.app.data.repository.SqlEventRepository
import goods.pocket.app.data.repository.SqlSettingsRepository
import goods.pocket.app.data.repository.SqlTutorialRepository
import goods.pocket.app.db.GoodsPocketDatabase
import goods.pocket.app.domain.collection.CollectionEntry
import goods.pocket.app.domain.event.Event
import goods.pocket.app.domain.settings.AppPreference
import goods.pocket.app.presentation.navigation.ShellViewModel
import goods.pocket.app.presentation.tutorial.TutorialStep
import goods.pocket.app.presentation.tutorial.TutorialViewModel
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotSame
import kotlin.test.assertNull
import kotlin.test.assertSame
import kotlin.test.assertTrue
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Before
import org.junit.Rule
import org.junit.Test

class TutorialLifecycleTest {
    @get:Rule
    val checkpointIsolation = goods.pocket.app.testing.UiCheckpointIsolationRule()

    @get:Rule val compose = createEmptyComposeRule()

    private lateinit var driver: AndroidSqliteDriver
    private lateinit var store: GoodsPocketStore
    private lateinit var settings: SqlSettingsRepository
    private lateinit var tutorial: SqlTutorialRepository
    private lateinit var entries: SqlCollectionRepository
    private lateinit var events: SqlEventRepository
    private lateinit var originalPreferences: AppPreference
    private lateinit var originalEntries: List<CollectionEntry>
    private lateinit var originalEvents: List<Event>
    private var originalSeenValue: Long? = null
    private var scenario: ActivityScenario<MainActivity>? = null

    @Before
    fun prepareUnseenTutorialInQaDatabase() = runBlocking {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        check(context.packageName == "goods.pocket.app.qa")
        store = GoodsPocketStore(
            driverProvider = {
                AndroidSqliteDriver(
                    schema = GoodsPocketDatabase.Schema,
                    context = context,
                    name = "GoodsPocket-v2.db",
                    callback = object : AndroidSqliteDriver.Callback(GoodsPocketDatabase.Schema) {
                        override fun onConfigure(db: SupportSQLiteDatabase) {
                            db.setForeignKeyConstraintsEnabled(true)
                        }
                    },
                ).also { driver = it }
            },
            dispatcher = Dispatchers.IO,
        )
        settings = SqlSettingsRepository(SettingsLocalDataSource(store))
        tutorial = SqlTutorialRepository(TutorialLocalDataSource(store))
        entries = SqlCollectionRepository(CollectionLocalDataSource(store), Dispatchers.IO)
        events = SqlEventRepository(EventLocalDataSource(store), Dispatchers.IO)
        originalPreferences = settings.getAppPreferences()
        originalEntries = entries.getAllEntries()
        originalEvents = events.getEvents()
        originalSeenValue = store.read {
            it.goodsPocketDatabaseQueries.selectIntroSeen().executeAsOneOrNull()
        }
        store.write { driver.execute(null, "DELETE FROM app_tutorial", 0) }
        settings.updateAppPreferences(originalPreferences.copy(languageCode = "en"))
    }

    @After
    fun restoreOnlyTutorialHistoryAndPreferences() {
        closeActivity()
        runBlocking {
            try {
                store.write {
                    driver.execute(null, "DELETE FROM app_tutorial", 0)
                    originalSeenValue?.let { seen ->
                        driver.execute(
                            null,
                            "INSERT INTO app_tutorial (id, has_seen_intro) VALUES (1, ?)",
                            1,
                        ) { bindLong(0, seen) }
                    }
                }
                settings.updateAppPreferences(originalPreferences)
                assertEquals(originalEntries, entries.getAllEntries())
                assertEquals(originalEvents, events.getEvents())
            } finally {
                store.close().await()
            }
        }
    }

    @Test
    fun recreationAndForegroundReturnRetainTheActiveStepAndGraphOwner() {
        launchFirstStep()
        val originalOwner = graphOwner()
        openQuickAdd()

        checkNotNull(scenario).recreate()
        waitForStep(TutorialStep.ChooseReserved)
        assertSame(originalOwner, graphOwner())
        compose.onNodeWithTag("sheet_header").assertExists()

        checkNotNull(scenario).moveToState(Lifecycle.State.CREATED)
        checkNotNull(scenario).moveToState(Lifecycle.State.RESUMED)

        waitForStep(TutorialStep.ChooseReserved)
        assertSame(originalOwner, graphOwner())
        compose.onNodeWithTag("sheet_header").assertExists()
        assertFalse(runBlocking { tutorial.hasSeenIntro() })
    }

    @Test
    fun closingAnIncompleteOwnerRestartsTheTutorialFromTheFirstStep() {
        launchFirstStep()
        val originalOwner = graphOwner()
        openQuickAdd()
        closeActivity()
        assertFalse(runBlocking { tutorial.hasSeenIntro() })

        launchFirstStep()

        assertNotSame(originalOwner, graphOwner())
        compose.onNodeWithTag("sheet_header").assertDoesNotExist()
        assertFalse(runBlocking { tutorial.hasSeenIntro() })
    }

    @Test
    fun closedGuideWithoutPersistedHistoryIsOfferedOnTheNextLaunch() {
        launchFirstStep()
        val shell = shellViewModel()
        compose.runOnIdle { shell.closeTutorial(checkNotNull(shell.tutorialEntry).id) }
        compose.waitForIdle()
        compose.onNodeWithTag("tutorial_card").assertDoesNotExist()
        checkNotNull(scenario).moveToState(Lifecycle.State.CREATED)
        closeActivity()
        assertFalse(runBlocking { tutorial.hasSeenIntro() })

        launchFirstStep()
        assertNotSame(shell, shellViewModel())
        assertFalse(runBlocking { tutorial.hasSeenIntro() })
    }

    @Test
    fun skippingPersistsHistoryAndDoesNotAutomaticallyRestartInANewSession() {
        launchFirstStep()
        openQuickAdd()
        compose.onNodeWithTag("tutorial_skip").performClick()
        compose.waitUntil(10_000) {
            runBlocking { tutorial.hasSeenIntro() } &&
                compose.onAllNodesWithTag("tutorial_card").fetchSemanticsNodes().isEmpty()
        }
        closeActivity()

        launch()
        compose.waitUntil(10_000) {
            shellViewModel().tutorialEntry == null
        }
        compose.waitForIdle()

        assertTrue(runBlocking { tutorial.hasSeenIntro() })
        assertNull(shellViewModel().tutorialEntry)
        compose.onNodeWithTag("tutorial_card").assertDoesNotExist()
        compose.onNodeWithTag("sheet_header").assertDoesNotExist()
    }

    private fun launchFirstStep() {
        launch()
        waitForStep(TutorialStep.OpenQuickAdd)
    }

    private fun launch() {
        scenario = ActivityScenario.launch(MainActivity::class.java)
        compose.waitUntil(10_000) {
            var ready = false
            checkNotNull(scenario).onActivity { activity ->
                ready = activity.viewModelStore.keys().any { it.endsWith("AppGraphOwner") }
            }
            ready
        }
    }

    private fun openQuickAdd() {
        compose.onNodeWithContentDescription("Quick Add").performClick()
        waitForStep(TutorialStep.ChooseReserved)
    }

    private fun waitForStep(step: TutorialStep) {
        compose.waitUntil(10_000) {
            tutorialViewModel()?.state?.value?.step == step &&
                compose.onAllNodesWithTag("tutorial_card").fetchSemanticsNodes().isNotEmpty()
        }
        compose.waitForIdle()
    }

    private fun closeActivity() {
        scenario?.close()
        scenario = null
    }

    private fun shellViewModel(): ShellViewModel =
        ViewModelProvider(graphOwner())[ShellViewModel::class.java]

    private fun tutorialViewModel(): TutorialViewModel? {
        val entry = shellViewModel().tutorialEntry ?: return null
        return ViewModelProvider(entry)[TutorialViewModel::class.java]
    }

    private fun graphOwner(): AppGraphOwner {
        var owner: AppGraphOwner? = null
        checkNotNull(scenario).onActivity {
            owner = ViewModelProvider(it)[AppGraphOwner::class.java]
        }
        return checkNotNull(owner)
    }
}
