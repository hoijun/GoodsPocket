package goods.pocket.app.presentation.qa

import android.content.Context
import androidx.activity.ComponentActivity
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import app.cash.sqldelight.driver.android.AndroidSqliteDriver
import goods.pocket.app.data.local.CollectionLocalDataSource
import goods.pocket.app.data.local.EventLocalDataSource
import goods.pocket.app.data.local.GoodsPocketStore
import goods.pocket.app.data.local.SettingsLocalDataSource
import goods.pocket.app.data.repository.SqlCollectionRepository
import goods.pocket.app.data.repository.SqlEventRepository
import goods.pocket.app.data.repository.SqlSettingsRepository
import goods.pocket.app.db.GoodsPocketDatabase
import goods.pocket.app.domain.collection.MarkPreorderReceivedUseCase
import goods.pocket.app.domain.dashboard.GetDashboardSummaryUseCase
import goods.pocket.app.domain.dashboard.GetRecentActivitiesUseCase
import goods.pocket.app.domain.event.Event
import goods.pocket.app.domain.event.EventRepository
import goods.pocket.app.domain.event.EventType
import goods.pocket.app.domain.service.AppClock
import goods.pocket.app.domain.service.IdGenerator
import goods.pocket.app.domain.settings.AppPreference
import goods.pocket.app.presentation.FeatureViewModelFixture
import goods.pocket.app.presentation.FeatureViewModelFixtureFactory
import goods.pocket.app.presentation.GoodsPocketApp
import goods.pocket.app.presentation.designsystem.GoodsPocketTheme
import goods.pocket.app.presentation.navigation.ActiveDetail
import goods.pocket.app.presentation.navigation.AppDestination
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.runBlocking
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class EventDetailRecoveryQaTest {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    @Test
    fun eventDetailRetryRecoversTheRequestedEventWithoutWriting() {
        withFixture(failRead = true) { fixture ->
            compose.waitUntil(10_000) { fixture.session.events.state.value.hasLoadFailure }
            openDetail(fixture, fixture.event.id)
            compose.onNode(hasText("Retry") and hasAnyAncestor(isDialog()))
                .assertIsDisplayed()
            compose.runOnIdle { fixture.shouldFailRead = false }

            compose.onNode(hasText("Retry") and hasAnyAncestor(isDialog())).performClick()

            waitForEventDetail(fixture)
            compose.onNode(
                hasText("QA recovery event") and hasAnyAncestor(isDialog()),
            ).assertIsDisplayed()
            compose.onNodeWithText("Retained recovery memo").assertIsDisplayed()
            fixture.assertUnchanged()
        }
    }

    @Test
    fun eventDetailShowsLoadingUntilTheReadCompletesThenResolvesItsTarget() {
        withFixture(holdRead = true) { fixture ->
            openDetail(fixture, fixture.event.id)
            compose.onNodeWithText("Loading details…").assertIsDisplayed()
            compose.onNodeWithText("Edit").assertDoesNotExist()

            compose.runOnIdle { fixture.readGate.complete(Unit) }

            waitForEventDetail(fixture)
            compose.onNode(
                hasText("QA recovery event") and hasAnyAncestor(isDialog()),
            ).assertIsDisplayed()
            fixture.assertUnchanged()
        }
    }

    @Test
    fun missingEventAfterSuccessfulRetryShowsNotFoundAndClosesWithoutWriting() {
        withFixture(failRead = true) { fixture ->
            compose.waitUntil(10_000) { fixture.session.events.state.value.hasLoadFailure }
            openDetail(fixture, "qa-missing-event")
            compose.runOnIdle { fixture.shouldFailRead = false }

            compose.onNode(hasText("Retry") and hasAnyAncestor(isDialog())).performClick()

            compose.waitUntil(10_000) { fixture.session.events.state.value.hasLoaded }
            compose.onNodeWithText("This item could not be found.").assertIsDisplayed()
            compose.onNodeWithText("Edit").assertDoesNotExist()
            compose.onNodeWithContentDescription("Close").performClick()
            compose.waitUntil(10_000) {
                compose.onAllNodes(isDialog()).fetchSemanticsNodes().isEmpty()
            }
            compose.runOnIdle {
                assertNull(fixture.session.shell.state.value.detail)
                assertEquals(AppDestination.Events, fixture.session.shell.state.value.destination)
            }
            fixture.assertUnchanged()
        }
    }

    private fun openDetail(fixture: EventReadRecoveryFixture, id: String) {
        compose.runOnIdle {
            fixture.session.shell.navigate(AppDestination.Events)
            fixture.session.shell.showDetail(ActiveDetail.EventDetail(id))
        }
    }

    private fun waitForEventDetail(fixture: EventReadRecoveryFixture) {
        compose.waitUntil(10_000) {
            fixture.session.events.state.value.event(fixture.event.id) == fixture.event &&
                compose.onAllNodes(hasText("Edit")).fetchSemanticsNodes().isNotEmpty()
        }
        compose.onNodeWithText("Edit").assertIsDisplayed()
    }

    private fun withFixture(
        failRead: Boolean = false,
        holdRead: Boolean = false,
        verify: (EventReadRecoveryFixture) -> Unit,
    ) {
        check(compose.activity.packageName == "goods.pocket.app.qa")
        val fixture = EventReadRecoveryFixture(compose.activity, failRead, holdRead)
        try {
            compose.setContent { GoodsPocketTheme { GoodsPocketApp(fixture.session) } }
            compose.waitUntil(10_000) { fixture.session.settings.state.value.hasLoaded }
            verify(fixture)
        } finally {
            fixture.close()
        }
    }
}

private class EventReadRecoveryFixture(
    context: Context,
    failRead: Boolean,
    private val holdRead: Boolean,
) {
    private val driver = AndroidSqliteDriver(GoodsPocketDatabase.Schema, context, name = null)
    private val store = GoodsPocketStore({ driver }, Dispatchers.IO)
    private val entries = SqlCollectionRepository(CollectionLocalDataSource(store), Dispatchers.IO)
    private val storedEvents = SqlEventRepository(EventLocalDataSource(store), Dispatchers.IO)
    private val settings = SqlSettingsRepository(SettingsLocalDataSource(store))
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    val readGate = CompletableDeferred<Unit>()

    @Volatile
    var shouldFailRead = failRead

    @Volatile
    private var eventWrites = 0
    private val events = object : EventRepository by storedEvents {
        override fun observeEvents() = flow {
            if (holdRead) readGate.await()
            if (shouldFailRead) error("Injected QA event read failure")
            emitAll(storedEvents.observeEvents())
        }

        override suspend fun createEventFromDraft(event: Event): Event? {
            eventWrites++
            return storedEvents.createEventFromDraft(event)
        }

        override suspend fun updateEventDetails(event: Event): Event? {
            eventWrites++
            return storedEvents.updateEventDetails(event)
        }

        override suspend fun deleteEvent(id: String) {
            eventWrites++
            storedEvents.deleteEvent(id)
        }
    }
    private val clock = object : AppClock {
        override fun currentDate() = "2028-02-20"
        override fun currentTimestamp() = "2028-02-20T09:00:00Z"
    }
    private val ids = object : IdGenerator {
        override fun generate(prefix: String) = "qa-recovery-$prefix"
    }
    val event = Event(
        id = "qa-recovery-event",
        title = "QA recovery event",
        eventType = EventType.DELIVERY,
        targetDate = "2028-02-29",
        locationOrStore = "Recovery store",
        memo = "Retained recovery memo",
        createdAt = clock.currentTimestamp(),
        updatedAt = clock.currentTimestamp(),
    )
    val session: FeatureViewModelFixture

    init {
        runBlocking {
            storedEvents.createEvent(event)
            settings.updateAppPreferences(AppPreference(languageCode = "en"))
        }
        session = FeatureViewModelFixtureFactory(
            entries,
            events,
            settings,
            clock,
            ids,
            MarkPreorderReceivedUseCase(entries, clock),
            GetDashboardSummaryUseCase(),
            GetRecentActivitiesUseCase(),
            tutorial = goods.pocket.app.testing.CompletedTutorialRepository,
            notificationPreferences = goods.pocket.app.testing.TestNotificationPreferences(),
            notificationGateway = goods.pocket.app.testing.TestNotificationGateway(),
        ).create(scope)
    }

    fun assertUnchanged() {
        assertEquals(0, eventWrites)
        assertEquals(listOf(event), runBlocking { storedEvents.getEvents() })
        assertEquals(emptyList(), runBlocking { entries.getAllEntries() })
        assertEquals(
            AppPreference(languageCode = "en"),
            runBlocking {
                settings.getAppPreferences()
            },
        )
    }

    fun close() {
        session.close()
        scope.cancel()
        runBlocking { store.close().await() }
    }
}
