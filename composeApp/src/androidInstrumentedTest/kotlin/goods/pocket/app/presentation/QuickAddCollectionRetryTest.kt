package goods.pocket.app.presentation

import androidx.activity.ComponentActivity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.click
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasScrollAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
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
import goods.pocket.app.domain.collection.CollectionEntry
import goods.pocket.app.domain.collection.CollectionEntryStatus
import goods.pocket.app.domain.collection.CollectionRepository
import goods.pocket.app.domain.collection.MarkPreorderReceivedUseCase
import goods.pocket.app.domain.dashboard.GetDashboardSummaryUseCase
import goods.pocket.app.domain.dashboard.GetRecentActivitiesUseCase
import goods.pocket.app.domain.service.AppClock
import goods.pocket.app.domain.service.IdGenerator
import goods.pocket.app.presentation.designsystem.GoodsPocketTheme
import goods.pocket.app.presentation.qa.AppFlowQaFixture
import kotlin.test.assertEquals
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
class QuickAddCollectionRetryTest {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    @Test
    fun conflictingCreationKeepsDraftOnCancelAndRequiresConfirmationForASecondRow() {
        val fixture = AppFlowQaFixture(compose.activity)
        try {
            compose.setContent { GoodsPocketTheme { GoodsPocketApp(fixture.session) } }
            compose.waitUntil(10_000) {
                compose.onAllNodes(hasText("Today’s collection summary")).fetchSemanticsNodes()
                    .isNotEmpty()
            }
            compose.onNodeWithContentDescription("Quick Add").performClick()
            val id = compose.runOnIdle {
                checkNotNull(fixture.session.collectionEditor()).creationId
            }
            val original = CollectionEntry(
                id = id,
                name = "Original",
                category = "Goods",
                status = CollectionEntryStatus.OWNED,
                createdAt = AppFlowQaFixture.TIMESTAMP,
                updatedAt = AppFlowQaFixture.TIMESTAMP,
            )
            runBlocking { fixture.entries.createEntry(original) }
            val name = compose.onNodeWithContentDescription("Item name")
            name.performTextReplacement("Changed")
            compose.onNodeWithContentDescription("Category").performTextReplacement("Goods")
            val save = compose.onNodeWithText("Save")
            fun submitConflict() {
                save.performClick()
                compose.waitUntil(10_000) {
                    compose.onAllNodes(hasText("Save as new item")).fetchSemanticsNodes()
                        .isNotEmpty()
                }
            }

            submitConflict()
            compose.cancelCreationConflict("Save as new item")
            name.assertTextEquals("Changed")
            assertEquals(listOf(original), runBlocking { fixture.entries.getAllEntries() })
            submitConflict()
            compose.onNodeWithText("Save as new item").performClick()
            compose.waitUntil(10_000) { !fixture.session.shell.state.value.isQuickAddOpen }
            val rows = runBlocking { fixture.entries.getAllEntries() }
            assertEquals(original, rows.single { it.id == id })
            assertEquals("Changed", rows.single { it.id != id }.name)
        } finally {
            fixture.close()
        }
    }

    @Test
    fun failedOwnedSaveRetainsFieldsAndRetryCreatesOneRecord() {
        verifyRetry(CollectionEntryStatus.OWNED)
    }

    @Test
    fun failedReservationRetainsReleaseDetailsAndRetryCreatesOneRecord() {
        verifyRetry(CollectionEntryStatus.RESERVED)
    }

    @Test
    fun retrySavesEditedCollectionDraftWithTheOriginalId() {
        verifyRetry(CollectionEntryStatus.OWNED, editBeforeRetry = true)
    }

    private fun verifyRetry(status: CollectionEntryStatus, editBeforeRetry: Boolean = false) {
        val driver = AndroidSqliteDriver(GoodsPocketDatabase.Schema, compose.activity, name = null)
        val store = GoodsPocketStore({ driver }, Dispatchers.IO)
        val entries = SqlCollectionRepository(CollectionLocalDataSource(store), Dispatchers.IO)
        val failFirstWrite = CompletableDeferred<Unit>()
        val attempts = mutableListOf<CollectionEntry>()
        val repository = object : CollectionRepository by entries {
            override suspend fun createEntryFromDraft(entry: CollectionEntry): CollectionEntry? {
                attempts.add(entry)
                if (attempts.size == 1) {
                    failFirstWrite.await()
                    error("Simulated write failure")
                }
                return entries.createEntryFromDraft(entry)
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
            repository,
            SqlEventRepository(EventLocalDataSource(store), Dispatchers.IO),
            SqlSettingsRepository(SettingsLocalDataSource(store)),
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
            compose.setContent { GoodsPocketTheme { GoodsPocketApp(session) } }
            compose.onNodeWithContentDescription("빠른 추가").performClick()
            val save = compose.onNodeWithText("저장")
            save.assertIsNotEnabled()
            val name = compose.onNodeWithContentDescription("굿즈명")
            val category = compose.onNodeWithContentDescription("카테고리")
            name.performTextInput("키링")
            save.assertIsNotEnabled()
            category.performTextInput("악세서리")
            val price = compose.onNodeWithContentDescription("가격")
            price.performScrollTo().performTextInput("-1")
            save.assertIsNotEnabled()
            compose.onNodeWithText("가격은 0 이상의 정수로 입력해 주세요.").assertExists()
            price.performTextReplacement("12000")
            if (status == CollectionEntryStatus.RESERVED) {
                val reservationTab =
                    hasText("예약") and
                        SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Tab)
                compose.onNode(reservationTab).performScrollTo().performClick()
                save.assertIsNotEnabled()
                compose.onNodeWithContentDescription(
                    "예약 판매처",
                ).performScrollTo().performTextInput("테스트 상점")
                save.assertIsNotEnabled()
                val releaseDate = compose.onNodeWithContentDescription("발매 예정일").performScrollTo()
                releaseDate.performTextInput("not-a-date")
                save.assertIsNotEnabled()
                releaseDate.performTextReplacement("2026-04-31")
                save.assertIsNotEnabled()
                releaseDate.performTextReplacement("2026-09-21")
                compose.onNodeWithContentDescription(
                    "메모",
                ).performScrollTo().performTextInput("예약 메모")
            }
            val transactionDateLabel = if (status == CollectionEntryStatus.RESERVED) {
                "주문일 (YYYY-MM-DD, 선택)"
            } else {
                "구매일 (YYYY-MM-DD, 선택)"
            }
            compose.onNodeWithContentDescription(transactionDateLabel)
                .performScrollTo().performTextReplacement("2026-04-04")
            compose.onNodeWithContentDescription("보관 위치 (선택)")
                .performScrollTo().performTextInput("진열장 A")
            compose.onNodeWithContentDescription("관련 링크 (http/https, 선택)")
                .performScrollTo().performTextInput("https://example.com/item")
            save.assertIsEnabled().performClick()
            save.assertIsNotEnabled().performTouchInput { click() }
            if (!editBeforeRetry) {
                name.assertIsNotEnabled()
                category.assertIsNotEnabled()
                price.assertIsNotEnabled()
                compose.onNode(
                    hasText("예약") and
                        SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Tab),
                )
                    .assertIsNotEnabled()
                compose.onNode(
                    hasText("이벤트") and
                        SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Tab) and
                        hasAnyAncestor(hasScrollAction()),
                )
                    .assertIsNotEnabled()
            }
            compose.runOnIdle {
                assertEquals(1, attempts.size)
                failFirstWrite.complete(Unit)
            }
            val retry = compose.onNodeWithText("다시 시도")
            retry.assertQuickAddRetryVisible()
            name.assertTextEquals("키링")
            category.assertTextEquals("악세서리")
            compose.onNodeWithContentDescription("가격").assertTextEquals("12000")
            compose.onNodeWithContentDescription(
                transactionDateLabel,
            ).assertTextEquals("2026-04-04")
            compose.onNodeWithContentDescription("보관 위치 (선택)").assertTextEquals("진열장 A")
            compose.onNodeWithContentDescription("관련 링크 (http/https, 선택)")
                .assertTextEquals("https://example.com/item")
            if (status == CollectionEntryStatus.RESERVED) {
                compose.onNodeWithContentDescription("예약 판매처").assertTextEquals("테스트 상점")
                compose.onNodeWithContentDescription("발매 예정일").assertTextEquals("2026-09-21")
                compose.onNodeWithContentDescription("메모").assertTextEquals("예약 메모")
            }
            assertEquals(emptyList(), runBlocking { entries.getAllEntries() })

            if (editBeforeRetry) {
                name.performScrollTo().performTextReplacement("")
                retry.assertQuickAddRetryVisible().assertIsNotEnabled()
                name.performScrollTo().performTextReplacement("수정한 키링")
                category.performScrollTo().performTextReplacement("수정한 분류")
                price.performScrollTo().performTextReplacement("15000")
            }
            retry.assertQuickAddRetryVisible().assertIsEnabled().performClick()
            compose.waitUntil(10_000) {
                compose.onAllNodes(hasText("수정")).fetchSemanticsNodes().isNotEmpty()
            }
            name.assertDoesNotExist()
            val saved = runBlocking { entries.getAllEntries().single() }
            assertEquals(status, saved.status)
            assertEquals("진열장 A", saved.storageLocationId)
            assertEquals("https://example.com/item", saved.relatedLink)
            if (status == CollectionEntryStatus.RESERVED) {
                assertEquals("테스트 상점", saved.reservationStore)
                assertEquals("2026-09-21", saved.releaseDate)
                assertEquals("예약 메모", saved.note)
                assertEquals("2026-04-04", saved.reservation?.orderDate)
                assertEquals(12000L, saved.reservation?.totalPrice)
            } else {
                assertEquals(if (editBeforeRetry) 15000L else 12000L, saved.purchasePrice)
                assertEquals("2026-04-04", saved.purchaseDate)
            }
            assertEquals(if (editBeforeRetry) "수정한 키링" else "키링", saved.name)
            assertEquals(if (editBeforeRetry) "수정한 분류" else "악세서리", saved.category)
            compose.runOnIdle {
                if (editBeforeRetry) {
                    assertEquals(attempts.first().id, saved.id)
                    assertEquals(
                        attempts.first().copy(
                            name = saved.name,
                            category = saved.category,
                            purchasePrice = saved.purchasePrice,
                        ),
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
