package goods.pocket.app.presentation

import androidx.activity.ComponentActivity
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import goods.pocket.app.domain.event.Event
import goods.pocket.app.domain.event.EventType
import goods.pocket.app.domain.notification.NotificationGateway
import goods.pocket.app.domain.notification.NotificationPermission
import goods.pocket.app.domain.notification.ReminderKind
import goods.pocket.app.domain.notification.ReminderTarget
import goods.pocket.app.domain.notification.ScheduledReminder
import goods.pocket.app.domain.tutorial.TutorialRepository
import goods.pocket.app.presentation.designsystem.GoodsPocketTheme
import goods.pocket.app.presentation.navigation.ActiveDetail
import goods.pocket.app.presentation.navigation.AppDestination
import goods.pocket.app.presentation.qa.AppFlowQaFixture
import goods.pocket.app.presentation.tutorial.TutorialUiState
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Rule
import org.junit.Test

class NotificationTutorialNavigationTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()
    private val gateway = TutorialNotificationGateway()
    private val observationScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private lateinit var fixture: AppFlowQaFixture

    @After
    fun closeIsolatedApp() {
        observationScope.cancel()
        if (::fixture.isInitialized) fixture.close()
        gateway.close()
    }

    @Test
    fun coldReminderWaitsForHistoryAndGuideSkipToReturnHomeBeforeOpening() {
        val history = DeferredNotificationTutorialHistory()
        val event = launchApp(history)
        val target = ReminderTarget(ReminderKind.EVENT, event.id)
        compose.waitUntil(10_000) { history.readStarted.isCompleted }
        compose.runOnIdle { assertTrue(fixture.session.tutorial.state.value.isLoading) }
        publishAndAwaitHolderReceipt(target)
        assertPendingOnHome(target)

        history.readResult.complete(false)
        compose.waitUntil(10_000) {
            fixture.session.tutorial.state.value.isActive &&
                compose.onAllNodesWithTag("tutorial_card").fetchSemanticsNodes().isNotEmpty()
        }
        assertPendingOnHome(target)
        val tutorialAtDetailOpen = mutableListOf<TutorialUiState>()
        compose.runOnIdle {
            observationScope.launch {
                fixture.session.shell.state.collect { shell ->
                    if (shell.detail == ActiveDetail.EventDetail(event.id)) {
                        tutorialAtDetailOpen += fixture.session.tutorial.state.value
                    }
                }
            }
        }
        compose.onNodeWithTag("tutorial_skip").performClick()
        compose.waitUntil(10_000) { history.saveStarted.isCompleted }
        compose.runOnIdle { assertTrue(fixture.session.tutorial.state.value.isSaving) }
        assertPendingOnHome(target)
        history.saveResult.complete(Unit)

        waitForEventDetail(event)
        compose.runOnIdle {
            assertTrue(tutorialAtDetailOpen.isNotEmpty())
            tutorialAtDetailOpen.forEach { tutorial ->
                assertFalse(tutorial.isActive)
                assertFalse(
                    tutorial.shouldReturnHome,
                    "Notification must wait for the return-home acknowledgement",
                )
            }
            assertFalse(fixture.session.tutorial.state.value.shouldReturnHome)
            assertNull(fixture.session.notifications.pendingOpen.value)
        }
        compose.onNodeWithTag("tutorial_card").assertDoesNotExist()
    }

    @Test
    fun failedHistoryKeepsReminderPendingUntilContinuingWithoutTheGuide() {
        val history = DeferredNotificationTutorialHistory()
        val event = launchApp(history)
        compose.waitUntil(10_000) { history.readStarted.isCompleted }
        history.readResult.completeExceptionally(
            IllegalStateException("Injected tutorial history failure"),
        )
        val error = hasText("Could not load the guide history") and hasAnyAncestor(isDialog())
        compose.waitUntil(10_000) { compose.onAllNodes(error).fetchSemanticsNodes().isNotEmpty() }
        compose.onNode(error).assertIsDisplayed()

        val target = ReminderTarget(ReminderKind.EVENT, event.id)
        publishAndAwaitHolderReceipt(target)
        assertPendingOnHome(target)
        compose.onNode(error).assertIsDisplayed()
        compose.onNodeWithText("Use the app without the guide this time").performClick()

        waitForEventDetail(event)
        compose.runOnIdle {
            assertFalse(fixture.session.tutorial.state.value.hasLoadFailure)
            assertFalse(fixture.session.tutorial.state.value.isActive)
            assertEquals(0, history.saveAttempts)
            assertNull(fixture.session.notifications.pendingOpen.value)
        }
    }

    private fun launchApp(history: TutorialRepository): Event {
        check(compose.activity.packageName == "goods.pocket.app.qa")
        fixture = AppFlowQaFixture(
            context = compose.activity,
            hasSeenTutorial = false,
            tutorialHistory = history,
            notificationGateway = gateway,
        )
        val event = Event(
            id = "tutorial-notification-event",
            title = "Event after guide recovery",
            eventType = EventType.RELEASE,
            targetDate = "2028-02-29",
            createdAt = AppFlowQaFixture.TIMESTAMP,
            updatedAt = AppFlowQaFixture.TIMESTAMP,
        )
        runBlocking { fixture.events.createEvent(event) }
        compose.setContent { GoodsPocketTheme { GoodsPocketApp(fixture.session) } }
        compose.waitUntil(10_000) {
            fixture.session.home.state.value.hasLoaded &&
                fixture.session.settings.state.value.hasLoaded
        }
        return event
    }

    private fun publishAndAwaitHolderReceipt(target: ReminderTarget) {
        gateway.publish(target)
        compose.waitUntil(10_000) { gateway.wasDelivered.isCompleted }
        compose.waitForIdle()
    }

    private fun assertPendingOnHome(target: ReminderTarget) {
        compose.runOnIdle {
            assertEquals(target, fixture.session.notifications.pendingOpen.value)
            assertEquals(AppDestination.Home, fixture.session.shell.state.value.destination)
            assertNull(fixture.session.shell.state.value.detail)
        }
        compose.onNodeWithText("Edit").assertDoesNotExist()
    }

    private fun waitForEventDetail(event: Event) {
        val title = hasText(event.title) and hasAnyAncestor(isDialog())
        compose.waitUntil(10_000) { compose.onAllNodes(title).fetchSemanticsNodes().isNotEmpty() }
        compose.onNode(title).assertIsDisplayed()
        compose.runOnIdle {
            assertEquals(AppDestination.Events, fixture.session.shell.state.value.destination)
            assertEquals(
                ActiveDetail.EventDetail(event.id),
                fixture.session.shell.state.value.detail,
            )
        }
    }
}

private class DeferredNotificationTutorialHistory : TutorialRepository {
    val readStarted = CompletableDeferred<Unit>()
    val readResult = CompletableDeferred<Boolean>()
    val saveStarted = CompletableDeferred<Unit>()
    val saveResult = CompletableDeferred<Unit>()
    var saveAttempts = 0
        private set

    override suspend fun hasSeenIntro(): Boolean {
        readStarted.complete(Unit)
        return readResult.await()
    }

    override suspend fun markIntroSeen() {
        saveAttempts++
        saveStarted.complete(Unit)
        saveResult.await()
    }
}

private class TutorialNotificationGateway : NotificationGateway {
    private val targets = Channel<ReminderTarget>(Channel.UNLIMITED)
    val wasDelivered = CompletableDeferred<Unit>()
    override val openedTargets: Flow<ReminderTarget> = flow {
        for (target in targets) {
            emit(target)
            // emit returns only after the holder has recorded the pending target.
            wasDelivered.complete(Unit)
        }
    }
    override val schedulingLimit: Int = 64
    override fun timeZoneId(): String = "UTC"
    override suspend fun permission(): NotificationPermission = NotificationPermission.GRANTED
    override suspend fun requestPermission(): NotificationPermission =
        NotificationPermission.GRANTED
    override suspend fun cancelScheduled(kind: ReminderKind): Int = 0
    override suspend fun replaceScheduled(reminders: List<ScheduledReminder>) = Unit
    override suspend fun openSystemSettings() = Unit
    fun publish(target: ReminderTarget) {
        check(targets.trySend(target).isSuccess)
    }
    fun close() {
        targets.close()
    }
}
