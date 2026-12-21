package goods.pocket.app.presentation

import androidx.activity.ComponentActivity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.click
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasScrollAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.performTouchInput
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
import goods.pocket.app.presentation.designsystem.GoodsPocketTheme
import goods.pocket.app.presentation.qa.AppFlowQaFixture
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.runBlocking
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class QuickAddEventRetryTest {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    @Test
    fun conflictingEventKeepsOriginalUntilUserConfirmsSavingANewEvent() {
        val fixture = AppFlowQaFixture(compose.activity)
        try {
            compose.setContent { GoodsPocketTheme { GoodsPocketApp(fixture.session) } }
            compose.waitUntil(10_000) {
                compose.onAllNodes(hasText("Today’s collection summary")).fetchSemanticsNodes()
                    .isNotEmpty()
            }
            compose.onNodeWithContentDescription("Quick Add").performClick()
            compose.onNode(hasText("Events") and hasAnyAncestor(isDialog())).performClick()
            val eventId = compose.runOnIdle {
                checkNotNull(fixture.session.eventEditor()).creationId
            }
            val original = Event(
                id = eventId,
                title = "Confirmed",
                targetDate = "2028-03-01",
                eventType = EventType.DELIVERY,
                memo = "Keep this memo",
                createdAt = AppFlowQaFixture.TIMESTAMP,
                updatedAt = AppFlowQaFixture.TIMESTAMP,
            )
            runBlocking { fixture.events.createEvent(original) }
            val title = compose.onNodeWithContentDescription("Event name")
            title.performTextReplacement("Older draft")
            compose.onNodeWithContentDescription("Target date").performTextReplacement("2028-02-29")
            fun submitConflict() {
                compose.onNodeWithText("Save").performClick()
                compose.waitUntil(10_000) {
                    compose.onAllNodes(hasText("Save as new event")).fetchSemanticsNodes()
                        .isNotEmpty()
                }
            }

            submitConflict()
            compose.onNodeWithText("Cancel").performClick()
            title.assertTextEquals("Older draft")
            assertEquals(listOf(original), runBlocking { fixture.events.getEvents() })
            submitConflict()
            compose.onNodeWithText("Save as new event").performClick()
            compose.waitUntil(10_000) { !fixture.session.shell.state.value.isQuickAddOpen }
            val rows = runBlocking { fixture.events.getEvents() }
            assertEquals(original, rows.single { it.id == eventId })
            assertEquals("Older draft", rows.single { it.id != eventId }.title)
        } finally {
            fixture.close()
        }
    }

    @Test
    fun failedEventSaveRetainsDraftAndRetryCreatesOneEvent() {
        verifyRetry()
    }

    @Test
    fun retrySavesEditedEventDraftWithTheOriginalId() {
        verifyRetry(editBeforeRetry = true)
    }

    private fun verifyRetry(editBeforeRetry: Boolean = false) {
        val driver = AndroidSqliteDriver(GoodsPocketDatabase.Schema, compose.activity, name = null)
        val store = GoodsPocketStore({ driver }, Dispatchers.IO)
        val entries = SqlCollectionRepository(CollectionLocalDataSource(store), Dispatchers.IO)
        val events = SqlEventRepository(EventLocalDataSource(store), Dispatchers.IO)
        val failFirstWrite = CompletableDeferred<Unit>()
        val attempts = mutableListOf<Event>()
        val repository = object : EventRepository by events {
            override suspend fun createEventFromDraft(event: Event): Event? {
                attempts.add(event)
                if (attempts.size == 1) {
                    failFirstWrite.await()
                    error("Simulated write failure")
                }
                return events.createEventFromDraft(event)
            }
        }
        val clock = object : AppClock {
            override fun currentDate() = "2026-04-05"
            override fun currentTimestamp() = "2026-04-05T09:00:00Z"
        }
        val ids = object : IdGenerator {
            private var sequence = 0
            override fun generate(prefix: String) = "$prefix-${++sequence}"
        }
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
        val session = FeatureViewModelFixtureFactory(
            entries,
            repository,
            SqlSettingsRepository(SettingsLocalDataSource(store)),
            clock,
            ids,
            MarkPreorderReceivedUseCase(entries, clock),
            GetDashboardSummaryUseCase(),
            GetRecentActivitiesUseCase(),
            tutorial = goods.pocket.app.testing.CompletedTutorialRepository,
            notificationPreferences = goods.pocket.app.testing.TestNotificationPreferences(),
            notificationGateway = goods.pocket.app.testing.TestNotificationGateway(),
        ).create(scope)
        try {
            compose.setContent { GoodsPocketTheme { GoodsPocketApp(session) } }
            compose.waitUntil(10_000) {
                session.preferences.state.value.hasLoaded && !session.tutorial.state.value.isLoading
            }
            compose.onNodeWithContentDescription("빠른 추가").performClick()
            val tabRole = SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Tab)
            val targetTab = hasText("이벤트") and tabRole and hasAnyAncestor(hasScrollAction())
            compose.waitUntil(10_000) {
                compose.onAllNodes(targetTab).fetchSemanticsNodes().isNotEmpty()
            }
            compose.onNode(targetTab).performClick()
            val save = compose.onNodeWithText("저장")
            val name = compose.onNodeWithContentDescription("이벤트 이름")
            val date = compose.onNodeWithContentDescription("목표 날짜")
            save.assertIsNotEnabled()
            name.performTextInput("Dispatch")
            save.assertIsNotEnabled()
            date.performTextInput("not-a-date")
            val dateError = compose.onNodeWithText("실제 달력에 있는 날짜를 YYYY-MM-DD 형식으로 입력해 주세요.")
            dateError.assertExists()
            save.assertIsNotEnabled()
            date.performTextReplacement("2027-02-29")
            save.assertIsNotEnabled()
            date.performTextReplacement("2026-09-21")
            dateError.assertDoesNotExist()
            val delivery = compose.onNode(hasText("배송") and tabRole)
            val body = compose.onNode(hasScrollAction() and hasAnyAncestor(isDialog()))
            val range =
                body.fetchSemanticsNode().config[SemanticsProperties.VerticalScrollAxisRange]
            body.performSemanticsAction(SemanticsActions.ScrollBy) { it(0f, range.maxValue()) }
            val footer = compose.onNodeWithTag(
                "sheet_form_footer",
            ).fetchSemanticsNode().boundsInRoot
            assertTrue(delivery.fetchSemanticsNode().boundsInRoot.bottom <= footer.top)
            delivery.performClick().assertIsSelected()
            assertEquals(0, attempts.size)
            save.assertIsEnabled().performClick()
            save.assertIsNotEnabled().performTouchInput { click() }
            if (!editBeforeRetry) {
                name.assertIsNotEnabled()
                date.assertIsNotEnabled()
                delivery.assertIsNotEnabled()
                compose.onNode(hasText("컬렉션") and tabRole and hasAnyAncestor(hasScrollAction()))
                    .assertIsNotEnabled()
            }
            compose.runOnIdle {
                assertEquals(1, attempts.size)
                failFirstWrite.complete(Unit)
            }
            val retry = compose.onNodeWithText("다시 시도")
            retry.revealQuickAddRetry().assertExists()
            name.assertTextEquals("Dispatch")
            date.assertTextEquals("2026-09-21")
            delivery.assertIsSelected()
            assertEquals(emptyList(), runBlocking { events.getEvents() })

            if (editBeforeRetry) {
                name.performScrollTo().performTextReplacement("")
                retry.revealQuickAddRetry().assertIsNotEnabled()
                name.performScrollTo().performTextReplacement("수정한 배송")
                date.performScrollTo().performTextReplacement("2026-10-01")
            }
            retry.revealQuickAddRetry().assertIsEnabled().performClick()
            compose.waitUntil(10_000) {
                compose.onAllNodes(hasText("수정")).fetchSemanticsNodes().isNotEmpty()
            }
            name.assertDoesNotExist()
            val saved = runBlocking { events.getEvents().single() }
            assertEquals(EventType.DELIVERY, saved.eventType)
            assertEquals(if (editBeforeRetry) "수정한 배송" else "Dispatch", saved.title)
            assertEquals(if (editBeforeRetry) "2026-10-01" else "2026-09-21", saved.targetDate)
            compose.runOnIdle {
                if (editBeforeRetry) {
                    assertEquals(attempts.first().id, saved.id)
                    assertEquals(
                        attempts.first().copy(title = saved.title, targetDate = saved.targetDate),
                        saved,
                    )
                    assertEquals(saved, attempts.last())
                    assertEquals(2, attempts.size)
                } else {
                    assertEquals(listOf(saved, saved), attempts)
                }
            }
        } finally {
            session.close()
            scope.cancel()
            driver.close()
        }
    }
}
