package goods.pocket.app.presentation

import androidx.activity.ComponentActivity
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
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
import androidx.compose.ui.test.performTextReplacement
import goods.pocket.app.domain.collection.CollectionEntry
import goods.pocket.app.domain.collection.CollectionEntryStatus
import goods.pocket.app.domain.collection.ReservationDetails
import goods.pocket.app.domain.event.Event
import goods.pocket.app.domain.event.EventType
import goods.pocket.app.domain.notification.NotificationGateway
import goods.pocket.app.domain.notification.NotificationPermission
import goods.pocket.app.domain.notification.ReminderKind
import goods.pocket.app.domain.notification.ReminderMessages
import goods.pocket.app.domain.notification.ReminderTarget
import goods.pocket.app.domain.notification.ScheduledReminder
import goods.pocket.app.presentation.designsystem.GoodsPocketTheme
import goods.pocket.app.presentation.navigation.ActiveDetail
import goods.pocket.app.presentation.navigation.AppDestination
import goods.pocket.app.presentation.qa.AppFlowQaFixture
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Rule
import org.junit.Test

class NotificationNavigationTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()
    private val mounted = mutableStateOf(true)
    private val gateway = NavigationNotificationGateway()
    private lateinit var fixture: AppFlowQaFixture

    private fun launchIsolatedApp(hasSeenTutorial: Boolean = true, beforeMount: () -> Unit = {}) {
        check(compose.activity.packageName == "goods.pocket.app.qa")
        fixture = AppFlowQaFixture(
            compose.activity,
            hasSeenTutorial = hasSeenTutorial,
            notificationGateway = gateway,
        )
        compose.runOnUiThread { beforeMount() }
        compose.setContent {
            if (mounted.value) GoodsPocketTheme { GoodsPocketApp(fixture.session) }
        }
        waitFor(tab("My"))
    }

    @After
    fun closeIsolatedApp() {
        if (::fixture.isInitialized) fixture.close()
        gateway.close()
    }

    @Test
    fun myNotificationRowOpensSettingsAndCloseKeepsMySelected() {
        launchIsolatedApp()
        compose.onNode(tab("My")).performClick()
        val notificationRow = hasText("Notifications") and hasClickAction()
        waitFor(notificationRow)
        compose.onNode(notificationRow).performScrollTo().assertIsDisplayed().performClick()
        waitFor(dialogText("Notification settings"))
        compose.onNode(dialogText("Reservation release reminders")).assertIsDisplayed()
        compose.runOnIdle {
            assertEquals(true, fixture.session.shell.state.value.isNotificationSettingsOpen)
        }
        closeSheet()
        compose.onNode(tab("My")).assertIsSelected()
        compose.runOnIdle {
            assertEquals(false, fixture.session.shell.state.value.isNotificationSettingsOpen)
        }
    }

    @Test
    fun disablingOnlyEventsKeepsReservationRemindersDuringLanguageMismatch() {
        launchIsolatedApp()
        seedReservation()
        seedEvent()
        val session = fixture.session
        val events = dialogText("Event reminders")
        compose.runOnIdle { session.shell.openNotificationSettings() }
        waitFor(events)
        compose.onNode(dialogText("Reservation release reminders"))
            .assertIsDisplayed().performClick().assertIsOn()
        compose.onNode(events).assertIsDisplayed().performClick().assertIsOn()
        compose.onNode(dialogText("Save")).performClick()
        compose.waitUntil(10_000) {
            !session.shell.state.value.isNotificationSettingsOpen && gateway.scheduled.size == 4
        }
        val reservations = gateway.scheduled.filter { it.target.kind == ReminderKind.RESERVATION }
        assertEquals(2, reservations.size)

        compose.runOnIdle { session.shell.openNotificationSettings() }
        waitFor(events)
        compose.runOnIdle {
            session.notifications.setMessages(
                "ko",
                ReminderMessages("예약", "이벤트", "내일", "오늘", "내일", "오늘"),
            )
        }
        compose.onNode(events).assertIsDisplayed().performClick().assertIsOff()
        compose.onNode(dialogText("Save")).performClick()
        waitFor(dialogText("Retry reminder scheduling"))
        assertEquals(reservations, gateway.scheduled)
        closeSheet()
        compose.waitUntil(10_000) { !session.shell.state.value.isNotificationSettingsOpen }
        assertEquals(reservations, gateway.scheduled)
    }

    @Test
    fun turningRemindersOffDuringLanguageMismatchClearsSchedulesAndClosesSettings() {
        launchIsolatedApp()
        seedReservation()
        val session = fixture.session
        val toggle = dialogText("Reservation release reminders")
        fun openSettings() {
            compose.runOnIdle { session.shell.openNotificationSettings() }
            waitFor(toggle)
        }

        openSettings()
        compose.onNode(toggle).assertIsDisplayed().performClick().assertIsOn()
        compose.onNode(dialogText("Save")).performClick()
        compose.waitUntil(10_000) {
            !session.shell.state.value.isNotificationSettingsOpen &&
                session.notifications.state.value.scheduledCount == 2
        }
        openSettings()
        compose.runOnIdle {
            session.notifications.setMessages(
                "ko",
                ReminderMessages("예약", "이벤트", "내일", "오늘", "내일", "오늘"),
            )
        }
        compose.onNode(toggle).assertIsDisplayed().performClick().assertIsOff()
        compose.onNode(dialogText("Save")).performClick()
        compose.waitUntil(10_000) { !session.shell.state.value.isNotificationSettingsOpen }
        val state = session.notifications.state.value
        assertEquals(false, state.preferences.reservationsEnabled)
        assertEquals(0, state.scheduledCount)
        assertEquals(false, state.hasSyncFailure)
    }

    @Test
    fun mismatchedReminderLanguageLeavesRetryAndCloseAvailableAfterSave() {
        launchIsolatedApp()
        val session = fixture.session
        compose.runOnIdle { session.shell.openNotificationSettings() }
        waitFor(dialogText("Notification settings"))
        val editor = compose.runOnIdle { checkNotNull(session.notificationSettings()) }
        compose.waitUntil(10_000) { editor.state.value.hasLoaded }
        compose.runOnIdle {
            session.notifications.setMessages(
                "ko",
                ReminderMessages("예약", "이벤트", "내일", "오늘", "내일", "오늘"),
            )
        }
        compose.onNode(dialogText("Reservation release reminders"))
            .assertIsDisplayed().performClick().assertIsOn()
        compose.onNodeWithContentDescription("Hour (0–23)")
            .performScrollTo().performTextReplacement("19")
        compose.onNode(dialogText("Save")).performClick()
        val retry = dialogText("Retry reminder scheduling")
        waitFor(retry)
        compose.onNode(retry).performScrollTo().performClick()
        compose.waitUntil(10_000) { !editor.state.value.isSaving }
        assertEquals(19, editor.state.value.preferences.hour)
        closeSheet()
        compose.waitUntil(10_000) { !session.shell.state.value.isNotificationSettingsOpen }
    }

    @Test
    fun backgroundSchedulingRecoveryKeepsNewTimeUntilExplicitSave() {
        launchIsolatedApp()
        val session = fixture.session
        compose.runOnIdle { session.shell.openNotificationSettings() }
        waitFor(dialogText("Notification settings"))
        val editor = compose.runOnIdle { checkNotNull(session.notificationSettings()) }
        compose.waitUntil(10_000) { editor.state.value.hasLoaded }
        compose.runOnIdle {
            gateway.failScheduling = true
            editor.savePreferences(editor.state.value.preferences.copy(hour = 18))
        }
        compose.waitUntil(10_000) {
            editor.state.value.hasSyncFailure && !editor.state.value.isSaving
        }
        val hour = compose.onNodeWithContentDescription("Hour (0–23)")
        hour.performScrollTo().performTextReplacement("19")
        compose.runOnIdle {
            gateway.failScheduling = false
            session.notifications.refresh()
        }
        compose.waitUntil(10_000) { !editor.state.value.hasSyncFailure }
        hour.assertTextEquals("19")
        assertEquals(18, editor.state.value.preferences.hour)
        compose.onNode(dialogText("Save")).performClick()
        compose.waitUntil(10_000) { !session.shell.state.value.isNotificationSettingsOpen }
        assertEquals(19, session.notifications.state.value.preferences.hour)
    }

    @Test
    fun saveCompletedBetweenCompositionsClosesOnlyTheOriginalSettingsSheet() {
        launchIsolatedApp()
        val session = fixture.session
        compose.runOnIdle { session.shell.openNotificationSettings() }
        waitFor(dialogText("Notification settings"))
        val editor = compose.runOnIdle { checkNotNull(session.notificationSettings()) }
        compose.waitUntil(10_000) { editor.state.value.hasLoaded }
        compose.runOnIdle { mounted.value = false }
        compose.waitForIdle()
        compose.runOnIdle { editor.savePreferences(editor.state.value.preferences.copy(hour = 18)) }
        compose.waitUntil(10_000) { editor.state.value.saveRevision == 1 }
        compose.runOnIdle { mounted.value = true }
        compose.waitUntil(10_000) { !session.shell.state.value.isNotificationSettingsOpen }

        compose.runOnIdle { session.shell.openNotificationSettings() }
        waitFor(dialogText("Notification settings"))
        compose.runOnIdle {
            assertEquals(0, checkNotNull(session.notificationSettings()).state.value.saveRevision)
        }
    }

    @Test
    fun reminderOpensOnRestoredMyTabAndUnseenTutorialWaitsForHome() {
        launchIsolatedApp(hasSeenTutorial = false) {
            val shell = fixture.session.shell
            shell.closeTutorial(checkNotNull(shell.tutorialEntry).id)
            shell.navigate(AppDestination.My)
            shell.restore(shell.snapshot())
        }
        val tutorial = fixture.session.tutorial
        compose.waitUntil(10_000) { tutorial.state.value.shouldAutoStart }
        compose.onNode(tab("My")).assertIsSelected()
        val event = seedEvent()
        gateway.publish(ReminderTarget(ReminderKind.EVENT, event.id))
        waitFor(dialogText(event.title))
        compose.runOnIdle {
            assertEquals(true, tutorial.state.value.shouldAutoStart)
            assertNull(fixture.session.notifications.pendingOpen.value)
        }
        closeSheet()
        compose.onNode(tab("Home")).performClick()
        compose.waitUntil(10_000) { tutorial.state.value.isActive }
    }

    @Test
    fun reminderTapsOpenTheMatchingEventAndReservationDetail() {
        launchIsolatedApp()
        val event = seedEvent()
        val reservation = seedReservation()
        gateway.publish(ReminderTarget(ReminderKind.EVENT, event.id))
        waitFor(dialogText(event.title))
        compose.onNode(dialogText(event.title)).assertIsDisplayed()
        compose.runOnIdle {
            assertEquals(AppDestination.Events, fixture.session.shell.state.value.destination)
            assertEquals(
                ActiveDetail.EventDetail(event.id),
                fixture.session.shell.state.value.detail,
            )
        }
        closeSheet()
        compose.onNode(tab("Events")).assertIsSelected()
        gateway.publish(ReminderTarget(ReminderKind.RESERVATION, reservation.id))
        waitFor(dialogText(reservation.name))
        compose.onNode(dialogText(reservation.name)).assertIsDisplayed()
        compose.onNodeWithText("Mark as Received").assertIsDisplayed()
        compose.runOnIdle {
            assertEquals(AppDestination.Collection, fixture.session.shell.state.value.destination)
            assertEquals(
                ActiveDetail.CollectionEntryDetail(reservation.id),
                fixture.session.shell.state.value.detail,
            )
        }
        closeSheet()
        compose.onNode(tab("Collection")).assertIsSelected()
    }

    @Test
    fun reminderWaitsUntilUnsavedQuickAddIsClosedWithoutWritingTheDraft() {
        launchIsolatedApp()
        val event = seedEvent()
        compose.onNodeWithContentDescription("Quick Add").performClick()
        compose.onNodeWithContentDescription(
            "Item name",
        ).performTextReplacement("Unsaved reminder draft")
        val target = ReminderTarget(ReminderKind.EVENT, event.id)
        gateway.publish(target)
        compose.waitUntil(10_000) { fixture.session.notifications.pendingOpen.value == target }
        compose.onNodeWithContentDescription("Item name").assertTextEquals("Unsaved reminder draft")
        compose.onNodeWithText("Save").assertExists()
        compose.onNodeWithText("Edit").assertDoesNotExist()
        compose.runOnIdle {
            assertEquals(true, fixture.session.shell.state.value.isQuickAddOpen)
            assertEquals(AppDestination.Home, fixture.session.shell.state.value.destination)
            assertNull(fixture.session.shell.state.value.detail)
        }
        closeSheet()
        waitFor(dialogText(event.title))
        compose.onNode(dialogText(event.title)).assertIsDisplayed()
        assertEquals(emptyList(), runBlocking { fixture.entries.getAllEntries() })
        assertEquals(listOf(event), runBlocking { fixture.events.getEvents() })
    }

    @Test
    fun reminderWaitsForCurrencySaveBeforeOpeningTheEvent() {
        launchIsolatedApp()
        val event = seedEvent()
        val target = ReminderTarget(ReminderKind.EVENT, event.id)
        queueReminderDuringFormatEdit("Currency: KRW", "USD", target)

        compose.onNode(dialogText("Save")).performScrollTo().performClick()
        waitFor(dialogText(event.title))
        assertEquals("USD", runBlocking { fixture.settings.getAppPreferences().currencyCode })
        assertNull(fixture.session.notifications.pendingOpen.value)
    }

    @Test
    fun reminderWaitsForDateFormatDismissalWithoutSavingTheSelection() {
        launchIsolatedApp()
        val reservation = seedReservation()
        val target = ReminderTarget(ReminderKind.RESERVATION, reservation.id)
        queueReminderDuringFormatEdit("Date format: yyyy-MM-dd", "dd/MM/yyyy", target)

        closeSheet()
        waitFor(dialogText(reservation.name))
        assertEquals("yyyy-MM-dd", runBlocking { fixture.settings.getAppPreferences().dateFormat })
        assertNull(fixture.session.notifications.pendingOpen.value)
    }

    private fun queueReminderDuringFormatEdit(
        field: String,
        selection: String,
        target: ReminderTarget,
    ) {
        val session = fixture.session
        compose.runOnIdle { session.shell.navigate(AppDestination.Settings) }
        waitFor(hasText(field))
        compose.onNodeWithText(field).performScrollTo().performClick()
        waitFor(dialogText(selection))
        compose.onNode(dialogText(selection)).performScrollTo().performClick()

        gateway.publish(target)
        compose.waitUntil(10_000) { session.notifications.pendingOpen.value == target }
        compose.onNode(dialogText(selection)).assertIsSelected()
        compose.runOnIdle {
            assertEquals(AppDestination.Settings, session.shell.state.value.destination)
            assertEquals(target, session.notifications.pendingOpen.value)
        }
    }

    @Test
    fun deletedTargetShowsMissingFeedbackWithoutOpeningAnyDetail() {
        launchIsolatedApp()
        val event = seedEvent()
        runBlocking { fixture.events.deleteEvent(event.id) }
        gateway.publish(ReminderTarget(ReminderKind.EVENT, event.id))
        val missing = dialogText("This item has been deleted or canceled.")
        waitFor(missing)
        compose.onNode(missing).assertIsDisplayed()
        compose.onNodeWithText("Edit").assertDoesNotExist()
        compose.runOnIdle {
            assertNull(fixture.session.shell.state.value.detail)
            assertEquals(AppDestination.Home, fixture.session.shell.state.value.destination)
        }
        compose.onNodeWithText("Close").performClick()
        compose.waitUntil(10_000) { compose.onAllNodes(isDialog()).fetchSemanticsNodes().isEmpty() }
        compose.onNode(tab("Home")).assertIsSelected()
    }

    private fun seedEvent(): Event {
        val event = Event(
            id = "notification-event",
            title = "Reminder target event",
            eventType = EventType.RELEASE,
            targetDate = "2028-02-29",
            createdAt = AppFlowQaFixture.TIMESTAMP,
            updatedAt = AppFlowQaFixture.TIMESTAMP,
        )
        runBlocking { fixture.events.createEvent(event) }
        return event
    }

    private fun seedReservation(): CollectionEntry {
        val reservation = CollectionEntry(
            id = "notification-reservation",
            name = "Reminder target reservation",
            category = "Figure",
            status = CollectionEntryStatus.RESERVED,
            releaseDate = "2028-02-29",
            reservationStore = "Reminder store",
            reservation = ReservationDetails(orderDate = AppFlowQaFixture.TODAY),
            createdAt = AppFlowQaFixture.TIMESTAMP,
            updatedAt = AppFlowQaFixture.TIMESTAMP,
        )
        runBlocking { fixture.entries.createEntry(reservation) }
        return reservation
    }

    private fun closeSheet() {
        compose.tapSheetAction(compose.onNodeWithContentDescription("Close"))
        compose.waitForIdle()
    }

    private fun tab(label: String) = hasText(label) and
        SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Tab)

    private fun dialogText(text: String) = hasText(text) and hasAnyAncestor(isDialog())

    private fun waitFor(matcher: SemanticsMatcher) {
        compose.waitUntil(10_000) { compose.onAllNodes(matcher).fetchSemanticsNodes().isNotEmpty() }
    }
}

private class NavigationNotificationGateway : NotificationGateway {
    private val targets = Channel<ReminderTarget>(Channel.UNLIMITED)
    override val openedTargets = targets.receiveAsFlow()
    override val schedulingLimit: Int = 64
    override fun timeZoneId(): String = "UTC"
    override suspend fun permission(): NotificationPermission = NotificationPermission.GRANTED
    override suspend fun requestPermission(): NotificationPermission =
        NotificationPermission.GRANTED

    @Volatile var failScheduling = false

    @Volatile var scheduled = emptyList<ScheduledReminder>()

    override suspend fun cancelScheduled(kind: ReminderKind): Int {
        scheduled = scheduled.filterNot { it.target.kind == kind }
        return scheduled.size
    }

    override suspend fun replaceScheduled(reminders: List<ScheduledReminder>) {
        check(!failScheduling)
        scheduled = reminders
    }
    override suspend fun openSystemSettings() = Unit
    fun publish(target: ReminderTarget) {
        check(targets.trySend(target).isSuccess)
    }
    fun close() {
        targets.close()
    }
}
