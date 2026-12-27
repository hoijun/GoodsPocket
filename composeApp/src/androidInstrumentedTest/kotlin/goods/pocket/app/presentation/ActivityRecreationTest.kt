package goods.pocket.app.presentation

import android.content.Context
import android.view.KeyEvent
import androidx.compose.ui.platform.ViewRootForTest
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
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
import goods.pocket.app.domain.collection.CollectionEntryStatus
import goods.pocket.app.domain.event.Event
import goods.pocket.app.domain.event.EventType
import goods.pocket.app.domain.settings.AppPreference
import goods.pocket.app.presentation.collection.CollectionViewModel
import goods.pocket.app.presentation.navigation.ActiveEditor
import goods.pocket.app.presentation.navigation.AppDestination
import goods.pocket.app.presentation.navigation.QuickAddTarget
import goods.pocket.app.presentation.navigation.ShellViewModel
import goods.pocket.app.presentation.preferences.AppPreferencesViewModel
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNotSame
import kotlin.test.assertNull
import kotlin.test.assertSame
import kotlin.test.assertTrue
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class ActivityRecreationTest {
    @get:Rule
    val checkpointIsolation = goods.pocket.app.testing.UiCheckpointIsolationRule()

    @get:Rule
    val compose = createEmptyComposeRule()

    private lateinit var driver: AndroidSqliteDriver
    private lateinit var entries: SqlCollectionRepository
    private lateinit var events: SqlEventRepository
    private lateinit var settings: SqlSettingsRepository
    private lateinit var originalPreferences: AppPreference
    private var originalEntryIds: Set<String> = emptySet()
    private var originalEventIds: Set<String> = emptySet()
    private var scenario: ActivityScenario<MainActivity>? = null

    @Before
    fun prepareDedicatedEmulatorData() = runBlocking {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        check(context.packageName == "goods.pocket.app.qa")
        driver = createDriver(context)
        val store = GoodsPocketStore({ driver }, Dispatchers.IO)
        entries = SqlCollectionRepository(CollectionLocalDataSource(store), Dispatchers.IO)
        events = SqlEventRepository(EventLocalDataSource(store), Dispatchers.IO)
        settings = SqlSettingsRepository(SettingsLocalDataSource(store))
        SqlTutorialRepository(TutorialLocalDataSource(store)).markIntroSeen()
        originalPreferences = settings.getAppPreferences()
        originalEntryIds = entries.getAllEntries().map { it.id }.toSet()
        originalEventIds = events.getEvents().map { it.id }.toSet()
        settings.updateAppPreferences(originalPreferences.copy(languageCode = "en"))
        removeTestEntries()
    }

    @After
    fun removeOnlyTestEntriesAndRestorePreferences() {
        scenario?.close()
        runBlocking {
            removeTestEntries()
            settings.updateAppPreferences(originalPreferences)
        }
        driver.close()
    }

    @Test
    fun cleanupPreservesExistingRowsWithFixtureNames() = runBlocking {
        val retained = editEntry().copy(id = "recreation-retained-row", name = QUICK_NAME)
        entries.createEntry(retained)
        originalEntryIds = originalEntryIds + retained.id
        val created = retained.copy(id = "recreation-created-row")
        entries.createEntry(created)

        removeTestEntries()

        assertEquals(retained, entries.getEntry(retained.id))
        assertEquals(null, entries.getEntry(created.id))
        entries.deleteEntry(retained.id)
    }

    @Test
    fun systemBackFromRecreatedSettingsReturnsToMy() {
        launch()
        compose.onNode(hasText("My") and hasClickAction()).performClick()
        compose.onNode(hasText("Settings") and hasClickAction()).performClick()
        checkNotNull(scenario).recreate()
        compose.onNodeWithText("Quick preferences").assertExists()

        InstrumentationRegistry.getInstrumentation().sendKeyDownUpSync(KeyEvent.KEYCODE_BACK)

        compose.onNode(hasText("My") and hasClickAction()).assertExists()
        compose.onNodeWithContentDescription("Quick Add").assertExists()
    }

    @Test
    fun licenseDetailAndListPositionSurviveActivityRecreation() {
        fun waitForLicenseContent() {
            compose.waitUntil(10_000) {
                compose.onAllNodesWithTag("licenses_content").fetchSemanticsNodes().isNotEmpty()
            }
        }

        val library = "Guava ListenableFuture"
        launch()
        compose.onNode(hasText("My") and hasClickAction()).performClick()
        compose.onNode(hasText("Settings") and hasClickAction()).performClick()
        compose.onNodeWithText("Open-source licenses").performScrollTo().performClick()
        waitForLicenseContent()
        compose.onNodeWithTag("licenses_content").performScrollToNode(hasText(library))
        compose.onNodeWithText(library).performClick()
        compose.onNodeWithText("Back to list").assertIsDisplayed()

        checkNotNull(scenario).recreate()
        waitForLicenseContent()

        compose.onNodeWithText("Back to list").assertIsDisplayed()
        compose.onNodeWithText(library).assertIsDisplayed()
        compose.onNodeWithText("Back to list").performClick()
        compose.onNode(hasText(library) and hasClickAction()).assertIsDisplayed()
    }

    @Test
    fun collectionRouteAndSearchSurviveActivityRecreation() {
        launch()
        compose.onNode(hasText("Collection") and hasClickAction()).performClick()
        compose.onNode(hasSetTextAction()).performTextInput("retained search")

        checkNotNull(scenario).recreate()

        compose.onNode(hasSetTextAction()).assertTextEquals("retained search")
        compose.onNode(hasText("Collection") and hasClickAction()).assertExists()
    }

    @Test
    fun quickAddDraftSurvivesRecreationAndSavingCreatesOnlyOneRecord() {
        launch()
        compose.onNodeWithContentDescription("Quick Add").performClick()
        compose.onNodeWithContentDescription("Item name").performTextInput(QUICK_NAME)
        compose.onNodeWithContentDescription("Price").performScrollTo().performTextInput("12000")
        compose.onNodeWithContentDescription("Category").performTextInput("goods")
        compose.onNodeWithContentDescription("Series").performScrollTo()
            .performTextInput("Retained series")

        checkNotNull(scenario).recreate()

        compose.onNodeWithContentDescription("Item name").assertTextEquals(QUICK_NAME)
        compose.onNodeWithContentDescription("Price").assertTextEquals("12000")
        compose.onNodeWithContentDescription("Category").assertTextEquals("goods")
        compose.onNodeWithContentDescription("Series").assertTextEquals("Retained series")
        saveRestoredDraft("Save")
        compose.waitUntil(10_000) {
            runBlocking { createdEntries().count { it.name == QUICK_NAME } == 1 }
        }
        val saved = runBlocking { createdEntries().single { it.name == QUICK_NAME } }
        assertEquals(12000L, saved.purchasePrice)
        assertEquals("Retained series", saved.seriesName)

        checkNotNull(scenario).recreate()
        compose.waitForIdle()

        val afterRecreation = runBlocking {
            createdEntries().filter { it.name == QUICK_NAME }
        }
        assertEquals(listOf(saved), afterRecreation)
        compose.onNodeWithContentDescription("Item name").assertDoesNotExist()
    }

    @Test
    fun missingRestoredItemCannotSupplyTheNextItemsDraft() {
        val other = editEntry().copy(id = "recreation-other-item", name = "Other item")
        runBlocking { entries.createEntry(editEntry()) }
        launch()
        val first = ViewModelProvider(graphOwner())[ShellViewModel::class.java]
        compose.runOnIdle { first.showEditor(ActiveEditor.CollectionEntryEditor(EDIT_ID)) }
        compose.waitUntil(10_000) {
            compose.onAllNodes(hasContentDescription("Item name"))
                .fetchSemanticsNodes().isNotEmpty()
        }
        compose.onNodeWithContentDescription("Item name").performTextReplacement(EDITED_NAME)
        compose.waitForIdle()
        checkNotNull(scenario).close()
        runBlocking {
            entries.deleteEntry(EDIT_ID)
            entries.createEntry(other)
        }

        launch()
        val second = ViewModelProvider(graphOwner())[ShellViewModel::class.java]
        compose.runOnIdle {
            assertEquals(ActiveEditor.CollectionEntryEditor(EDIT_ID), second.state.value.editor)
            second.closeEditor()
            second.closeDetail()
        }
        compose.waitForIdle()
        compose.runOnIdle { second.showEditor(ActiveEditor.CollectionEntryEditor(other.id)) }
        compose.waitUntil(10_000) {
            compose.onAllNodes(hasContentDescription("Item name"))
                .fetchSemanticsNodes().isNotEmpty()
        }
        compose.onNodeWithContentDescription("Item name").assertTextEquals(other.name)
    }

    @Test
    fun editorKeepsUnsavedChangesAndOriginalIdentityAfterRecreation() {
        runBlocking { entries.createEntry(editEntry()) }
        launch()
        compose.onNode(hasText("Collection") and hasClickAction()).performClick()
        compose.waitUntil(10_000) {
            compose.onAllNodes(hasText(EDIT_NAME)).fetchSemanticsNodes().isNotEmpty()
        }
        compose.onNodeWithText(EDIT_NAME).performClick()
        compose.onNodeWithText("Edit").performClick()
        compose.onNodeWithContentDescription("Item name").performTextReplacement(EDITED_NAME)
        compose.onNodeWithContentDescription("Note").performScrollTo()
            .performTextReplacement("Unsaved editor note")

        checkNotNull(scenario).recreate()

        compose.onNodeWithContentDescription("Item name").assertTextEquals(EDITED_NAME)
        compose.onNodeWithContentDescription("Note").assertTextEquals("Unsaved editor note")
        saveRestoredDraft("Save Changes")
        compose.waitUntil(10_000) {
            runBlocking { entries.getEntry(EDIT_ID)?.name == EDITED_NAME }
        }
        val saved = assertNotNull(runBlocking { entries.getEntry(EDIT_ID) })
        assertEquals("Unsaved editor note", saved.note)
        assertEquals(19000L, saved.purchasePrice)
        assertEquals("https://example.com/recreation", saved.relatedLink)
        assertEquals(
            1,
            runBlocking {
                entries.getAllEntries().count { it.name == EDIT_NAME || it.name == EDITED_NAME }
            },
        )
    }

    @Test
    fun eventQuickAddDraftSurvivesRecreationAndWritesOnce() {
        launch()
        compose.onNodeWithContentDescription("Quick Add").performClick()
        compose.onNode(hasText("Events") and hasAnyAncestor(isDialog())).performClick()
        compose.onNodeWithContentDescription("Event name").performTextInput(EVENT_QUICK_NAME)
        compose.onNodeWithContentDescription("Target date").performTextInput("2030-04-05")
        val body = compose.onNode(
            SemanticsMatcher.keyIsDefined(SemanticsActions.ScrollBy) and hasAnyAncestor(isDialog()),
        )
        val scrollRange =
            body.fetchSemanticsNode().config[SemanticsProperties.VerticalScrollAxisRange]
        body.performSemanticsAction(SemanticsActions.ScrollBy) { it(0f, scrollRange.maxValue()) }
        val delivery = compose.onNodeWithText("Delivery")
        val footer = compose.onNodeWithTag("sheet_form_footer").fetchSemanticsNode().boundsInRoot
        assertTrue(delivery.fetchSemanticsNode().boundsInRoot.bottom <= footer.top)
        delivery.performClick().assertIsSelected()

        val owner = graphOwner()
        checkNotNull(scenario).recreate()

        assertSame(owner, graphOwner())
        assertTrue(ViewModelProvider(owner)[ShellViewModel::class.java].state.value.isQuickAddOpen)
        assertEquals(
            QuickAddTarget.EVENT,
            ViewModelProvider(owner)[ShellViewModel::class.java].state.value.quickAddTarget,
        )
        assertEquals(
            "en",
            ViewModelProvider(
                owner,
            )[AppPreferencesViewModel::class.java].state.value.preferences.languageCode,
        )
        // Activity resume does not imply that the separate modal window has registered its fields.
        compose.waitUntil(10_000) {
            compose.onAllNodesWithContentDescription("Event name")
                .fetchSemanticsNodes().isNotEmpty()
        }
        compose.onNodeWithContentDescription("Event name").assertTextEquals(EVENT_QUICK_NAME)
        compose.onNodeWithContentDescription("Target date").assertTextEquals("2030-04-05")
        saveRestoredDraft("Save")
        compose.waitUntil(10_000) {
            runBlocking { createdEvents().count { it.title == EVENT_QUICK_NAME } == 1 }
        }
        val saved = runBlocking { createdEvents().single { it.title == EVENT_QUICK_NAME } }
        assertEquals(EventType.DELIVERY, saved.eventType)
        checkNotNull(scenario).recreate()
        compose.waitForIdle()
        assertEquals(
            listOf(saved),
            runBlocking {
                createdEvents().filter { it.title == EVENT_QUICK_NAME }
            },
        )
    }

    @Test
    fun eventEditorRetainsDraftAndHiddenFieldsAcrossRecreation() {
        runBlocking {
            events.createEvent(
                Event(
                    id = EVENT_EDIT_ID,
                    title = EVENT_EDIT_NAME,
                    eventType = EventType.RELEASE,
                    targetDate = "2026-10-20",
                    locationOrStore = "Retained store",
                    memo = "Retained memo",
                    createdAt = "2026-10-04T03:00:00Z",
                    updatedAt = "2026-10-04T03:00:00Z",
                ),
            )
        }
        launch()
        compose.onNode(hasText("Events") and hasClickAction()).performClick()
        compose.waitUntil(10_000) {
            compose.onAllNodes(hasText(EVENT_EDIT_NAME)).fetchSemanticsNodes().isNotEmpty()
        }
        compose.onAllNodes(hasText(EVENT_EDIT_NAME))[0].performClick()

        val shell = ViewModelProvider(graphOwner())[ShellViewModel::class.java]
        compose.onNodeWithText("Edit").assertIsDisplayed()
        compose.runOnIdle { assertNull(shell.peekScreenEntry(AppDestination.Collection)) }

        compose.onNodeWithText("Delete").performClick()
        compose.onNodeWithText("Delete event?").assertIsDisplayed()
        compose.runOnIdle { assertNull(shell.peekScreenEntry(AppDestination.Collection)) }
        compose.onNodeWithText("Cancel").performClick()

        compose.onNodeWithText("Edit").assertIsDisplayed()
        compose.runOnIdle { assertNull(shell.peekScreenEntry(AppDestination.Collection)) }
        compose.onNodeWithText("Edit").performClick()
        compose.onNodeWithContentDescription("Title").performTextReplacement(EVENT_EDITED_NAME)
        compose.runOnIdle { assertNotNull(shell.peekScreenEntry(AppDestination.Collection)) }

        val scheduledDate = compose.onNodeWithContentDescription("Scheduled Date")
        scheduledDate.performTextReplacement("not-a-date")
        val dateError = compose.onNodeWithText("Enter a valid calendar date in YYYY-MM-DD format.")
        dateError.assertExists()
        compose.onNodeWithText("Save Changes").assertIsNotEnabled()
        scheduledDate.performTextReplacement("2030-02-29")
        compose.onNodeWithText("Save Changes").assertIsNotEnabled()
        scheduledDate.performTextReplacement("2030-05-06")
        dateError.assertDoesNotExist()

        checkNotNull(scenario).recreate()

        compose.onNodeWithContentDescription("Title").assertTextEquals(EVENT_EDITED_NAME)
        compose.onNodeWithContentDescription("Scheduled Date").assertTextEquals("2030-05-06")
        saveRestoredDraft("Save Changes")
        compose.waitUntil(10_000) {
            runBlocking { events.getEvents().any { it.title == EVENT_EDITED_NAME } }
        }
        val saved = runBlocking { events.getEvents().single { it.id == EVENT_EDIT_ID } }
        assertEquals(EVENT_EDITED_NAME, saved.title)
        assertEquals("2030-05-06", saved.targetDate)
        assertEquals("Retained store", saved.locationOrStore)
        assertEquals("Retained memo", saved.memo)
    }

    @Test
    fun featureViewModelsSurviveRecreationAndCancelOnlyAfterFinalClose() {
        launch()
        val original = graphOwner()
        val collection = collectionViewModel(original)
        val job = assertNotNull(collection.viewModelScope.coroutineContext[Job])

        checkNotNull(scenario).recreate()
        compose.waitForIdle()

        assertSame(original, graphOwner())
        assertSame(collection, collectionViewModel(graphOwner()))
        assertTrue(job.isActive)
        checkNotNull(scenario).close()
        scenario = null
        assertTrue(job.isCancelled)
        launch()
        assertNotSame(original, graphOwner())
        assertNotSame(collection, collectionViewModel(graphOwner()))
    }

    @Test
    fun dismissedOverlayIsNotRestoredIntoANewOwner() {
        launch()
        compose.onNodeWithContentDescription("Quick Add").performClick()
        compose.onNodeWithContentDescription("Item name").performTextInput(QUICK_NAME)
        val shell = ViewModelProvider(graphOwner())[ShellViewModel::class.java]
        compose.runOnIdle { shell.closeQuickAdd() }
        compose.waitForIdle()
        compose.onNodeWithContentDescription("Item name").assertDoesNotExist()
        checkNotNull(scenario).close()
        scenario = null

        launch()

        compose.onNodeWithContentDescription("GoodsPocket").assertExists()
        compose.onNodeWithContentDescription("Item name").assertDoesNotExist()
        compose.onNodeWithContentDescription("Quick Add").performClick()
        compose.onNodeWithContentDescription("Item name").assertTextEquals("")
        assertEquals(0, runBlocking { createdEntries().count { it.name == QUICK_NAME } })
    }

    private fun saveRestoredDraft(label: String) {
        val save = compose.onNodeWithText(label)
        val view = (save.fetchSemanticsNode().root as ViewRootForTest).view
        // 재생성 직후에는 복원된 값이 보여도 이전 창의 키보드가 닫히는 중일 수 있다.
        compose.waitUntil(10_000) {
            compose.runOnUiThread {
                val insets = ViewCompat.getRootWindowInsets(view)
                view.hasWindowFocus() && insets?.isVisible(WindowInsetsCompat.Type.ime()) == false
            }
        }
        compose.tapSheetAction(save)
    }

    private fun launch() {
        scenario = ActivityScenario.launch(MainActivity::class.java)
        compose.waitUntil(10_000) {
            compose.onAllNodes(hasContentDescription("Quick Add"))
                .fetchSemanticsNodes().isNotEmpty()
        }
    }

    private suspend fun removeTestEntries() {
        events.getEvents().filter {
            it.id == EVENT_EDIT_ID || it.id !in originalEventIds
        }.forEach { events.deleteEvent(it.id) }
        entries.getAllEntries().filter {
            it.id == EDIT_ID || it.id !in originalEntryIds
        }.forEach { entries.deleteEntry(it.id) }
    }

    private suspend fun createdEntries(): List<CollectionEntry> =
        entries.getAllEntries().filter { it.id !in originalEntryIds }

    private suspend fun createdEvents(): List<Event> =
        events.getEvents().filter { it.id !in originalEventIds }

    private fun collectionViewModel(owner: AppGraphOwner): CollectionViewModel {
        val shell = ViewModelProvider(owner)[ShellViewModel::class.java]
        compose.runOnIdle { shell.navigate(AppDestination.Collection) }
        compose.waitForIdle()
        return ViewModelProvider(
            shell.screenEntry(AppDestination.Collection),
        )[CollectionViewModel::class.java]
    }

    private fun graphOwner(): AppGraphOwner {
        var owner: AppGraphOwner? = null
        checkNotNull(scenario).onActivity { activity ->
            owner = ViewModelProvider(activity)[AppGraphOwner::class.java]
        }
        return checkNotNull(owner)
    }
}

private fun createDriver(context: Context): AndroidSqliteDriver = AndroidSqliteDriver(
    schema = GoodsPocketDatabase.Schema,
    context = context,
    name = "GoodsPocket-v2.db",
    callback = object : AndroidSqliteDriver.Callback(GoodsPocketDatabase.Schema) {
        override fun onConfigure(db: SupportSQLiteDatabase) {
            db.setForeignKeyConstraintsEnabled(true)
        }
    },
)

private fun editEntry(): CollectionEntry = CollectionEntry(
    id = EDIT_ID,
    name = EDIT_NAME,
    category = "goods",
    status = CollectionEntryStatus.OWNED,
    purchasePrice = 19000,
    relatedLink = "https://example.com/recreation",
    note = "Original editor note",
    createdAt = "2026-10-04T03:00:00Z",
    updatedAt = "2026-10-04T03:00:00Z",
)

private const val QUICK_NAME = "instrumentation-recreation-quick"
private const val EDIT_NAME = "instrumentation-recreation-edit"
private const val EDITED_NAME = "instrumentation-recreation-edited"
private const val EDIT_ID = "instrumentation-recreation-edit-id"
private const val EVENT_QUICK_NAME = "instrumentation-recreation-event-quick"
private const val EVENT_EDIT_NAME = "instrumentation-recreation-event-edit"
private const val EVENT_EDITED_NAME = "instrumentation-recreation-event-edited"
private const val EVENT_EDIT_ID = "instrumentation-recreation-event-edit-id"
