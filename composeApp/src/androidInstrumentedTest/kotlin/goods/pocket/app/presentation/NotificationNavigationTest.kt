package goods.pocket.app.presentation

import androidx.activity.ComponentActivity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertIsDisplayed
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
import org.junit.Before
import org.junit.Rule
import org.junit.Test

class NotificationNavigationTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()
    private val gateway = NavigationNotificationGateway()
    private lateinit var fixture: AppFlowQaFixture

    @Before
    fun launchIsolatedApp() {
        check(compose.activity.packageName == "goods.pocket.app.qa")
        fixture = AppFlowQaFixture(compose.activity, notificationGateway = gateway)
        compose.setContent { GoodsPocketTheme { GoodsPocketApp(fixture.session) } }
        waitFor(hasText("Today’s collection summary"))
    }

    @After
    fun closeIsolatedApp() {
        if (::fixture.isInitialized) fixture.close()
        gateway.close()
    }

    @Test
    fun myNotificationRowOpensSettingsAndCloseKeepsMySelected() {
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
    fun reminderTapsOpenTheMatchingEventAndReservationDetail() {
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
    fun deletedTargetShowsMissingFeedbackWithoutOpeningAnyDetail() {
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
        compose.onNodeWithContentDescription("Close").performClick()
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
    override suspend fun replaceScheduled(reminders: List<ScheduledReminder>) = Unit
    override fun openSystemSettings() = Unit
    fun publish(target: ReminderTarget) {
        check(targets.trySend(target).isSuccess)
    }
    fun close() {
        targets.close()
    }
}
