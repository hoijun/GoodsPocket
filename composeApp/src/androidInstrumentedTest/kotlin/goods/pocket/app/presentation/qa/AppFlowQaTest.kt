package goods.pocket.app.presentation.qa

import android.view.KeyEvent
import androidx.activity.ComponentActivity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import goods.pocket.app.domain.collection.CollectionEntryStatus
import goods.pocket.app.domain.event.Event
import goods.pocket.app.domain.event.EventType
import goods.pocket.app.presentation.GoodsPocketApp
import goods.pocket.app.presentation.designsystem.GoodsPocketTheme
import goods.pocket.app.presentation.scrollAboveFooter
import goods.pocket.app.presentation.tapSheetAction
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class AppFlowQaTest {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()
    private lateinit var fixture: AppFlowQaFixture

    @Before
    fun launchIsolatedApp() {
        check(compose.activity.packageName == "goods.pocket.app.qa")
        fixture = AppFlowQaFixture(compose.activity)
        compose.setContent { GoodsPocketTheme { GoodsPocketApp(fixture.session) } }
        waitForText("Today’s collection summary")
    }

    @After
    fun closeIsolatedApp() {
        if (::fixture.isInitialized) fixture.close()
    }

    @Test
    fun emptyAppSupportsEveryTabAndQuickAddDismissalWithoutWrites() {
        compose.onNodeWithContentDescription("GoodsPocket").assertExists()
        tab("Collection")
        waitForText("No goods yet. Tap + to add your first item.")
        selectSegment("Reserved")
        compose.onNodeWithText("0 total").assertExists()
        tab("Events")
        waitForText("No events for this filter.")
        tab("My")
        waitForText("Local Profile")
        compose.onNodeWithText("Not connected").assertExists()
        compose.onNodeWithText("Sync & backup").performScrollTo().assertExists()
        compose.onNodeWithText("Notifications off").assertExists()
        tab("Home")
        openQuickAdd()
        input("Item name", "Discarded draft")
        closeSheet()
        openQuickAdd()
        field("Item name").assertTextEquals("")
        compose.onNodeWithText("Save").assertIsNotEnabled()
        closeSheet()
        assertEquals(emptyList(), runBlocking { fixture.entries.getAllEntries() })
        assertEquals(emptyList(), runBlocking { fixture.events.getEvents() })
    }

    @Test
    fun homeSummaryShortcutsSelectTheExpectedCollectionSegmentAndBellOpensEvents() {
        compose.onNode(hasText("Reserved") and hasClickAction()).performClick()
        compose.onNode(tabMatcher("Reserved")).assertIsSelected()
        tab("Home")
        compose.onNode(hasText("Owned") and hasClickAction()).performClick()
        compose.onNode(tabMatcher("Owned")).assertIsSelected()
        tab("Home")
        compose.onNode(hasText("Total goods") and hasClickAction()).performClick()
        compose.onNode(tabMatcher("All")).assertIsSelected()
        tab("Home")
        compose.onNodeWithContentDescription("Notifications").performClick()
        waitForText("Upcoming Highlights")
        compose.onNode(tabMatcher("Events")).assertIsSelected()
    }

    @Test
    fun ownedItemCanBeCreatedSearchedEditedAndDeletedWithCancellation() {
        openQuickAdd()
        compose.onNodeWithText("Save").assertIsNotEnabled()
        input("Item name", "QA keyring")
        compose.onNodeWithText("Save").assertIsNotEnabled()
        input("Category", "Accessories")
        input("Series", "QA series")
        input("Character", "QA character")
        input("Store", "QA store")
        input("Note", "Initial note")
        compose.onNodeWithText("Save").assertIsEnabled().performClick()
        waitForText("Edit")
        val created = runBlocking { fixture.entries.getAllEntries().single() }
        assertEquals(CollectionEntryStatus.OWNED, created.status)
        assertEquals("QA store", created.purchaseStore)
        assertEquals("QA character", created.characterName)
        assertEquals("Initial note", created.note)
        closeSheet()

        field("Search collection").performTextInput("QA series")
        compose.onNodeWithText("1 total").assertExists()
        compose.onNodeWithText("QA keyring").performClick()
        compose.onNodeWithText("Edit").performClick()
        input("Note", "Discarded edit")
        closeSheet()
        waitForText("Edit")
        assertEquals(created, runBlocking { fixture.entries.getEntry(created.id) })
        compose.onNodeWithText("Edit").performClick()
        field("Note").performScrollTo().assertTextEquals("Initial note")
        input("Note", "Saved note")
        compose.onNodeWithText("Save Changes").performClick()
        waitForText("Edit")
        val edited = assertNotNull(runBlocking { fixture.entries.getEntry(created.id) })
        assertEquals(created.copy(note = "Saved note"), edited)
        closeSheet()
        field("Search collection").assertTextEquals("QA series")
        selectSegment("Owned")
        compose.onNodeWithText("QA keyring").performClick()
        compose.onNodeWithText("Delete").performClick()
        compose.onNodeWithText("Delete item?").assertExists()
        compose.onNodeWithText("Cancel").performClick()
        waitForText("Edit")
        assertEquals(edited, runBlocking { fixture.entries.getEntry(created.id) })
        compose.onNodeWithText("Delete").performClick()
        confirm("Delete")
        waitForNoDialogs()
        compose.waitUntil(10_000) { runBlocking { fixture.entries.getAllEntries().isEmpty() } }
        field("Search collection").assertTextEquals("QA series")
        compose.onNodeWithText("QA keyring").assertDoesNotExist()
    }

    @Test
    fun reservationValidatesCalendarAndReceivingRetainsIdentityAndMetadata() {
        createReservation("QA reservation")
        compose.onNode(hasText("12,000 KRW") and hasAnyAncestor(isDialog()))
            .performScrollTo().assertIsDisplayed()
        val original = runBlocking { fixture.entries.getAllEntries().single() }
        assertEquals(CollectionEntryStatus.RESERVED, original.status)
        assertNull(original.purchaseStore)
        assertEquals("2028-02-29", original.releaseDate)
        assertEquals(AppFlowQaFixture.TODAY, original.reservation?.orderDate)
        compose.onNodeWithText("Edit").performClick()
        input("Reservation store", "Edited reservation shop")
        input("Expected release date", "2029-02-29")
        compose.onNodeWithText("Save Changes").assertIsNotEnabled()
        input("Expected release date", "2028-03-01")
        input("Note", "Edited reservation note")
        compose.onNodeWithText("Save Changes").assertIsEnabled().performClick()
        waitForText("Mark as Received")
        val edited = assertNotNull(runBlocking { fixture.entries.getEntry(original.id) })
        assertEquals("Edited reservation shop", edited.reservationStore)
        assertEquals("2028-03-01", edited.releaseDate)
        compose.onNodeWithText("Mark as Received").performClick()
        compose.waitUntil(10_000) {
            runBlocking {
                fixture.entries.getEntry(original.id)?.status ==
                    CollectionEntryStatus.OWNED
            }
        }
        waitForText("Delete")
        val received = runBlocking { fixture.entries.getAllEntries().single() }
        assertEquals(original.id, received.id)
        assertEquals(
            edited.reservation?.copy(receivedAt = AppFlowQaFixture.TIMESTAMP),
            received.reservation,
        )
        assertEquals(edited.reservationStore, received.reservationStore)
        assertEquals(edited.reservationStore, received.purchaseStore)
        assertEquals(edited.releaseDate, received.releaseDate)
        assertEquals(edited.note, received.note)
        assertEquals(AppFlowQaFixture.TODAY, received.purchaseDate)
        assertEquals(12000L, received.reservation?.totalPrice)
        assertNull(received.purchasePrice)
        compose.onNode(hasText("12,000 KRW") and hasAnyAncestor(isDialog()))
            .performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("Mark as Received").assertDoesNotExist()
        compose.onNode(hasText("Edited reservation shop") and hasAnyAncestor(isDialog()))
            .performScrollTo().assertIsDisplayed()
        closeSheet()
        compose.onNodeWithText("12,000 KRW").assertIsDisplayed()
        selectSegment("Reserved")
        compose.onNodeWithText("QA reservation").assertDoesNotExist()
        selectSegment("Owned")
        compose.onNodeWithText("QA reservation").performClick()
        compose.onNodeWithText("Delete").performClick()
        confirm("Delete")
        waitForNoDialogs()
        assertNull(runBlocking { fixture.entries.getEntry(original.id) })
    }

    @Test
    fun reservationCancellationCanBeDismissedAndConfirmedAndArchivesTheRecord() {
        createReservation("QA canceled reservation")
        val original = runBlocking { fixture.entries.getAllEntries().single() }
        compose.onNodeWithText("Cancel Preorder").performClick()
        compose.onNodeWithText("Cancel preorder?").assertExists()
        compose.onNodeWithText("Cancel").performClick()
        waitForText("Mark as Received")
        assertEquals(original, runBlocking { fixture.entries.getEntry(original.id) })
        compose.onNodeWithText("Cancel Preorder").performClick()
        confirm("Cancel Preorder")
        waitForNoDialogs()
        val archived = assertNotNull(runBlocking { fixture.entries.getEntry(original.id) })
        assertEquals(original.copy(canceledAt = AppFlowQaFixture.TIMESTAMP), archived)
        assertEquals(emptyList(), runBlocking { fixture.entries.getEntries() })
        selectSegment("All")
        compose.onNodeWithText("QA canceled reservation").assertDoesNotExist()

        openQuickAdd()
        compose.onNode(
            hasText("Events") and hasAnyAncestor(isDialog()),
        ).performScrollTo().performClick()
        waitForText("No goods to link")
        field("Related item").assertIsNotEnabled()
    }

    @Test
    fun eventCanBeCreatedFilteredEditedAndDeletedWithoutLosingCanceledEdits() {
        openQuickAdd()
        compose.onNode(
            hasText("Events") and hasAnyAncestor(isDialog()),
        ).performScrollTo().performClick()
        compose.onNodeWithText("Save").assertIsNotEnabled()
        input("Event name", "QA release")
        input("Target date", "invalid")
        compose.onNodeWithText("Save").assertIsNotEnabled()
        input("Target date", "2029-02-29")
        compose.onNodeWithText("Save").assertIsNotEnabled()
        input("Target date", "2028-02-29")
        compose.onNodeWithText("Save").assertIsEnabled().performClick()
        waitForText("Edit")
        val original = runBlocking { fixture.events.getEvents().single() }
        assertEquals(EventType.RELEASE, original.eventType)
        assertEquals("2028-02-29", original.targetDate)
        compose.onNodeWithText("Edit").performClick()
        input("Title", "Discarded event title")
        closeSheet()
        waitForText("Edit")
        assertEquals(listOf(original), runBlocking { fixture.events.getEvents() })
        compose.onNodeWithText("Edit").performClick()
        field("Title").assertTextEquals("QA release")
        input("Title", "")
        compose.onNodeWithText("Save Changes").assertIsNotEnabled()
        input("Title", "QA delivery")
        input("Scheduled Date", "2028-04-31")
        compose.onNodeWithText("Save Changes").assertIsNotEnabled()
        input("Scheduled Date", "2028-03-02")
        val delivery = compose.onNode(tabMatcher("Delivery") and hasAnyAncestor(isDialog()))
        compose.scrollAboveFooter(delivery).performClick().assertIsSelected()
        compose.onNodeWithText("Save Changes").assertIsEnabled().performClick()
        waitForText("Edit")
        val edited = runBlocking { fixture.events.getEvents().single() }
        assertEquals(
            original.copy(
                title = "QA delivery",
                targetDate = "2028-03-02",
                eventType = EventType.DELIVERY,
            ),
            edited,
        )
        closeSheet()
        compose.onNode(hasText("Release") and hasClickAction()).performClick()
        waitForText("No events for this filter.")
        compose.onNodeWithText("QA delivery").assertDoesNotExist()
        compose.onNode(hasText("Delivery") and hasClickAction()).performClick()
        compose.onNodeWithText("QA delivery").performClick()
        compose.onNodeWithText("Delete").performClick()
        compose.onNodeWithText("Delete event?").assertExists()
        compose.onNodeWithText("Cancel").performClick()
        waitForText("Edit")
        assertEquals(listOf(edited), runBlocking { fixture.events.getEvents() })
        compose.onNodeWithText("Delete").performClick()
        confirm("Delete")
        waitForNoDialogs()
        assertEquals(emptyList(), runBlocking { fixture.events.getEvents() })
        compose.onNodeWithText("No events for this filter.").assertExists()
    }

    @Test
    fun plannedCleanupCanBeCreatedAndChangedToOwnedBeforeDeletion() {
        openQuickAdd()
        input("Item name", "QA cleanup figure")
        input("Category", "Figure")
        compose.onNode(
            tabMatcher("Planned cleanup") and hasAnyAncestor(isDialog()),
        ).performScrollTo().performClick()
        compose.onNodeWithText("Save").assertIsEnabled().performClick()
        waitForText("Edit")
        val original = runBlocking { fixture.entries.getAllEntries().single() }
        assertEquals(CollectionEntryStatus.PLANNED_CLEANUP, original.status)
        closeSheet()
        tab("Home")
        val total = hasText("Total goods") and hasText("1") and hasClickAction()
        compose.waitUntil(10_000) { compose.onAllNodes(total).fetchSemanticsNodes().isNotEmpty() }
        compose.onNode(hasText("Owned") and hasText("0") and hasClickAction()).assertExists()
        compose.onNode(total).performClick()
        compose.onNode(tabMatcher("All")).assertIsSelected()
        compose.onNodeWithText("QA cleanup figure").performClick()
        compose.onNodeWithText("Edit").performClick()
        compose.onNode(tabMatcher("Owned") and hasAnyAncestor(isDialog())).performClick()
        compose.onNodeWithText("Save Changes").performClick()
        waitForText("Edit")
        assertEquals(
            original.copy(status = CollectionEntryStatus.OWNED),
            runBlocking { fixture.entries.getAllEntries().single() },
        )
        closeSheet()
        selectSegment("Owned")
        compose.onNodeWithText("QA cleanup figure").performClick()
        compose.onNodeWithText("Delete").performClick()
        confirm("Delete")
        waitForNoDialogs()
        assertEquals(emptyList(), runBlocking { fixture.entries.getAllEntries() })
        compose.onNodeWithText("QA cleanup figure").assertDoesNotExist()
    }

    @Test
    fun eventEditorSupportsOfflineTypeAndItsFilterAndDeletion() {
        openQuickAdd()
        compose.onNode(
            hasText("Events") and hasAnyAncestor(isDialog()),
        ).performScrollTo().performClick()
        input("Event name", "QA offline event")
        input("Target date", "2028-02-29")
        compose.onNodeWithText("Save").performClick()
        waitForText("Edit")
        val original = runBlocking { fixture.events.getEvents().single() }
        compose.onNodeWithText("Edit").performClick()
        val offline = compose.onNode(tabMatcher("Offline") and hasAnyAncestor(isDialog()))
        compose.scrollAboveFooter(offline).performClick().assertIsSelected()
        compose.onNodeWithText("Save Changes").performClick()
        waitForText("Edit")
        val edited = original.copy(eventType = EventType.OFFLINE_EVENT)
        assertEquals(listOf(edited), runBlocking { fixture.events.getEvents() })
        compose.onNode(
            hasText("Offline Event") and hasAnyAncestor(isDialog()),
        ).assertExists()
        closeSheet()
        compose.onNode(
            hasText("Offline Event") and hasClickAction() and !hasText("QA offline event"),
        ).performClick()
        compose.onNodeWithText("QA offline event").performClick()
        compose.onNode(
            hasText("Offline Event") and hasAnyAncestor(isDialog()),
        ).assertExists()
        compose.onNodeWithText("Delete").performClick()
        confirm("Delete")
        waitForNoDialogs()
        assertEquals(emptyList(), runBlocking { fixture.events.getEvents() })
        compose.onNodeWithText("No events for this filter.").assertExists()
    }

    @Test
    fun failedDeleteCanRetryAndRetainsLinkedEventWithItsLinkCleared() {
        openQuickAdd()
        input("Item name", "QA linked item")
        input("Category", "Figure")
        compose.onNodeWithText("Save").performClick()
        waitForText("Edit")
        val entry = runBlocking { fixture.entries.getAllEntries().single() }
        val event = Event(
            id = "qa-linked-event",
            title = "Retained delivery event",
            eventType = EventType.DELIVERY,
            targetDate = "2028-02-29",
            relatedEntryId = entry.id,
            locationOrStore = "Retained event store",
            memo = "Retained event note",
            createdAt = AppFlowQaFixture.TIMESTAMP,
            updatedAt = AppFlowQaFixture.TIMESTAMP,
        )
        runBlocking { fixture.events.createEvent(event) }
        fixture.shouldFailNextDelete = true
        compose.onNodeWithText("Delete").performClick()
        confirm("Delete")
        waitForText("Retry")
        assertEquals(1, fixture.deleteAttempts)
        assertEquals(entry, runBlocking { fixture.entries.getEntry(entry.id) })
        assertEquals(listOf(event), runBlocking { fixture.events.getEvents() })
        compose.onNodeWithText("Retry").performClick()
        waitForNoDialogs()
        assertEquals(2, fixture.deleteAttempts)
        assertNull(runBlocking { fixture.entries.getEntry(entry.id) })
        assertEquals(
            listOf(event.copy(relatedEntryId = null)),
            runBlocking {
                fixture.events.getEvents()
            },
        )
        tab("Events")
        waitForText("Retained delivery event")
        compose.onNodeWithText("Retained delivery event").performClick()
        compose.onNodeWithText("Retained event note").assertExists()
        closeSheet()
        compose.onNodeWithText("Retained delivery event").assertExists()
    }

    @Test
    fun mySettingsLanguageRoundTripPersistsAndBackReturnsToMy() {
        tab("My")
        waitForText("Local Profile")
        compose.onNodeWithText("Sync & backup").performScrollTo().assertExists()
        compose.onNodeWithText("Notifications off").assertExists()
        compose.onNode(hasText("Settings") and hasClickAction()).performScrollTo().performClick()
        waitForText("Quick preferences")
        compose.onNodeWithContentDescription("Quick Add").assertDoesNotExist()
        compose.onNodeWithText("Korean").performClick()
        waitForText("앱 바로 설정")
        assertEquals("ko", runBlocking { fixture.settings.getAppPreferences().languageCode })
        compose.onNodeWithContentDescription("뒤로").performClick()
        waitForText("로컬 프로필")
        tab("홈")
        waitForText("오늘의 수집 요약")
        tab("마이")
        compose.onNode(hasText("설정") and hasClickAction()).performScrollTo().performClick()
        compose.onNodeWithText("영어").performClick()
        waitForText("Quick preferences")
        assertEquals("en", runBlocking { fixture.settings.getAppPreferences().languageCode })
        InstrumentationRegistry.getInstrumentation().sendKeyDownUpSync(KeyEvent.KEYCODE_BACK)
        waitForText("Local Profile")
        compose.onNodeWithContentDescription("Quick Add").assertExists()
        tab("Home")
        waitForText("Today’s collection summary")
    }

    private fun createReservation(name: String) {
        openQuickAdd()
        input("Item name", name)
        input("Category", "Figure")
        input("Store", "Previous purchase store")
        compose.onNode(
            tabMatcher("Reserved") and hasAnyAncestor(isDialog()),
        ).performScrollTo().performClick()
        compose.onNodeWithText("Save").assertIsNotEnabled()
        input("Reservation store", "QA reservation shop")
        input("Price", "12000")
        compose.onNodeWithText("Save").assertIsNotEnabled()
        input("Expected release date", "2028-02-30")
        compose.onNodeWithText("Save").assertIsNotEnabled()
        input("Expected release date", "2029-02-29")
        compose.onNodeWithText("Save").assertIsNotEnabled()
        input("Expected release date", "2028-02-29")
        input("Note", "Reservation note")
        compose.onNodeWithText("Save").assertIsEnabled().performClick()
        waitForText("Mark as Received")
    }

    private fun openQuickAdd() {
        compose.onNodeWithContentDescription("Quick Add").performClick()
        compose.onNodeWithText("Save").assertExists()
    }

    private fun field(label: String) = compose.onNodeWithContentDescription(label)

    private fun input(label: String, value: String) {
        field(label).performScrollTo().performTextReplacement(value)
    }

    private fun tab(label: String) {
        compose.onNode(tabMatcher(label)).performClick()
    }

    private fun selectSegment(label: String) {
        compose.onNode(tabMatcher(label)).performClick().assertIsSelected()
    }

    private fun tabMatcher(label: String) = hasText(label) and
        SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Tab)

    private fun closeSheet() {
        compose.tapSheetAction(compose.onNodeWithContentDescription("Close"))
        compose.waitForIdle()
    }

    private fun confirm(label: String) {
        compose.onNode(
            hasText(label) and hasAnyAncestor(isDialog()) and hasClickAction(),
        ).performClick()
    }

    private fun waitForText(text: String) {
        compose.waitUntil(10_000) {
            compose.onAllNodes(hasText(text)).fetchSemanticsNodes().isNotEmpty()
        }
    }

    private fun waitForNoDialogs() {
        compose.waitUntil(10_000) { compose.onAllNodes(isDialog()).fetchSemanticsNodes().isEmpty() }
    }
}
