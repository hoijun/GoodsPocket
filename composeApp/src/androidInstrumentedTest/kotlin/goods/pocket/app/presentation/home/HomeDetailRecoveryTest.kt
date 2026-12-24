package goods.pocket.app.presentation.home

import androidx.activity.ComponentActivity
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import app.cash.sqldelight.driver.android.AndroidSqliteDriver
import goods.pocket.app.data.local.CollectionLocalDataSource
import goods.pocket.app.data.local.EventLocalDataSource
import goods.pocket.app.data.local.GoodsPocketStore
import goods.pocket.app.data.local.SettingsLocalDataSource
import goods.pocket.app.data.repository.SqlCollectionRepository
import goods.pocket.app.data.repository.SqlEventRepository
import goods.pocket.app.data.repository.SqlSettingsRepository
import goods.pocket.app.db.GoodsPocketDatabase
import goods.pocket.app.domain.collection.CollectionEntry
import goods.pocket.app.domain.collection.CollectionEntryStatus
import goods.pocket.app.domain.collection.CollectionRepository
import goods.pocket.app.domain.collection.MarkPreorderReceivedUseCase
import goods.pocket.app.domain.dashboard.GetDashboardSummaryUseCase
import goods.pocket.app.domain.dashboard.GetRecentActivitiesUseCase
import goods.pocket.app.domain.service.AppClock
import goods.pocket.app.domain.service.IdGenerator
import goods.pocket.app.domain.settings.AppPreference
import goods.pocket.app.presentation.FeatureViewModelFixture
import goods.pocket.app.presentation.FeatureViewModelFixtureFactory
import goods.pocket.app.presentation.GoodsPocketApp
import goods.pocket.app.presentation.designsystem.GoodsPocketTheme
import goods.pocket.app.presentation.navigation.ActiveDetail
import goods.pocket.app.presentation.navigation.ActiveEditor
import goods.pocket.app.presentation.navigation.AppDestination
import kotlin.test.assertEquals
import kotlin.test.assertFalse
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

class HomeDetailRecoveryTest {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    @Test
    fun recentCardNavigatesAndRecoversWhenOnlyCollectionReadFailed() {
        withSession(failRead = true) { fixture ->
            compose.onNodeWithText("Home figure").performScrollTo().performClick()
            compose.runOnIdle {
                assertEquals(
                    AppDestination.Collection,
                    fixture.session.shell.state.value.destination,
                )
                assertEquals(
                    ActiveDetail.CollectionEntryDetail("home-entry"),
                    fixture.session.shell.state.value.detail,
                )
                fixture.failRead = false
            }
            compose.onNode(
                hasText("Retry") and hasAnyAncestor(isDialog()),
            ).assertIsDisplayed().performClick()
            compose.waitUntil(10_000) {
                fixture.session.collection.state.value.entry("home-entry") != null
            }
            compose.onNodeWithText("Edit").assertIsDisplayed()
            compose.runOnIdle { assertEquals(0, fixture.writes) }
        }
    }

    @Test
    fun pendingTargetShowsLoadingThenTheResolvedDetail() {
        withSession(holdRead = true) { fixture ->
            compose.runOnIdle {
                fixture.session.shell.showDetail(ActiveDetail.CollectionEntryDetail("home-entry"))
            }
            compose.onNodeWithText("Loading details…").assertIsDisplayed()
            compose.runOnIdle { fixture.readGate.complete(Unit) }
            compose.waitUntil(10_000) {
                fixture.session.collection.state.value.entry("home-entry") != null
            }
            compose.onNodeWithText("Edit").assertIsDisplayed()
        }
    }

    @Test
    fun missingTargetShowsRecoveryAndCanBeClosed() {
        withSession { fixture ->
            compose.waitUntil(10_000) {
                fixture.session.collection.state.value.hasLoaded &&
                    fixture.session.events.state.value.hasLoaded
            }
            compose.runOnIdle {
                fixture.session.shell.showDetail(ActiveDetail.EventDetail("missing-event"))
            }
            compose.onNodeWithText("This item could not be found.").assertIsDisplayed()
            compose.onNodeWithContentDescription("Close").performClick()
            compose.runOnIdle {
                assertNull(fixture.session.shell.state.value.detail)
                assertEquals(0, fixture.writes)
            }
            val editors = listOf(
                ActiveEditor.CollectionEntryEditor("missing-entry"),
                ActiveEditor.EventEditor("missing-event"),
            )

            editors.forEach { editor ->
                var attempts = 0
                val command = compose.runOnIdle {
                    fixture.session.shell.showEditor(editor)
                    when (editor) {
                        is ActiveEditor.CollectionEntryEditor ->
                            checkNotNull(fixture.session.collectionEditor()).command
                        is ActiveEditor.EventEditor ->
                            checkNotNull(fixture.session.eventEditor()).command
                    }
                }

                compose.runOnIdle {
                    command.run {
                        attempts++
                        error("Fixture failed editor write")
                    }
                }
                compose.waitUntil(10_000) { command.state.value.hasFailure }
                compose.onNodeWithText("This item could not be found.").assertIsDisplayed()
                compose.onNodeWithContentDescription("Close").performClick()
                compose.runOnIdle {
                    assertNull(fixture.session.shell.state.value.editor)
                    assertNull(fixture.session.shell.state.value.detail)
                    assertFalse(command.state.value.hasFailure)
                    command.retry()
                }
                compose.runOnIdle { assertEquals(1, attempts) }
            }
        }
    }

    private fun withSession(
        failRead: Boolean = false,
        holdRead: Boolean = false,
        verify: (Fixture) -> Unit,
    ) {
        val driver = AndroidSqliteDriver(GoodsPocketDatabase.Schema, compose.activity, name = null)
        val store = GoodsPocketStore({ driver }, Dispatchers.IO)
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
        val fixture = Fixture(failRead, holdRead)
        val backing = SqlCollectionRepository(CollectionLocalDataSource(store), Dispatchers.IO)
        val repository = object : CollectionRepository by backing {
            override fun observeEntries() = flow {
                if (fixture.holdRead) fixture.readGate.await()
                if (fixture.failRead) error("Collection read unavailable")
                emitAll(backing.observeEntries())
            }
            override suspend fun createEntryFromDraft(entry: CollectionEntry): CollectionEntry? {
                fixture.writes++
                return backing.createEntryFromDraft(entry)
            }

            override suspend fun updateEntry(entry: CollectionEntry) {
                fixture.writes++
                backing.updateEntry(entry)
            }
        }
        val settings = SqlSettingsRepository(SettingsLocalDataSource(store))
        runBlocking {
            backing.createEntry(
                CollectionEntry(
                    id = "home-entry",
                    name = "Home figure",
                    category = "goods",
                    status = CollectionEntryStatus.OWNED,
                    createdAt = clock.currentTimestamp(),
                    updatedAt = clock.currentTimestamp(),
                ),
            )
            settings.updateAppPreferences(AppPreference(languageCode = "en"))
        }
        fixture.session = FeatureViewModelFixtureFactory(
            repository,
            SqlEventRepository(EventLocalDataSource(store), Dispatchers.IO),
            settings,
            clock,
            ids,
            MarkPreorderReceivedUseCase(repository, clock),
            GetDashboardSummaryUseCase(),
            GetRecentActivitiesUseCase(),
            tutorial = goods.pocket.app.testing.CompletedTutorialRepository,
            notificationPreferences = goods.pocket.app.testing.TestNotificationPreferences(),
            notificationGateway = goods.pocket.app.testing.TestNotificationGateway(),
        ).create(scope)
        try {
            compose.setContent { GoodsPocketTheme { GoodsPocketApp(fixture.session) } }
            compose.waitUntil(10_000) {
                fixture.session.home.state.value.hasLoaded &&
                    fixture.session.settings.state.value.hasLoaded
            }
            compose.waitForIdle()
            verify(fixture)
        } finally {
            fixture.session.close()
            scope.cancel()
            runBlocking { store.close().await() }
        }
    }

    private class Fixture(var failRead: Boolean, val holdRead: Boolean) {
        lateinit var session: FeatureViewModelFixture
        val readGate = CompletableDeferred<Unit>()
        var writes = 0
    }

    private val clock = object : AppClock {
        override fun currentDate() = "2026-11-29"
        override fun currentTimestamp() = "2026-11-29T03:00:00Z"
    }
    private val ids = object : IdGenerator {
        override fun generate(prefix: String) = "$prefix-recovery"
    }
}
