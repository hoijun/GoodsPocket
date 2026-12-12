package goods.pocket.app.presentation.qa

import androidx.activity.ComponentActivity
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import goods.pocket.app.domain.collection.CollectionEntry
import goods.pocket.app.domain.collection.CollectionEntryStatus
import goods.pocket.app.presentation.GoodsPocketApp
import goods.pocket.app.presentation.designsystem.GoodsPocketTheme
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.junit.runners.Parameterized

@RunWith(Parameterized::class)
class AmountOverflowUiTest(private val destination: String) {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()
    private lateinit var fixture: AppFlowQaFixture

    @Before
    fun launchIsolatedPricedCollection() {
        check(compose.activity.packageName == "goods.pocket.app.qa")
        fixture = AppFlowQaFixture(compose.activity)
        runBlocking {
            for ((index, amount) in listOf(Long.MAX_VALUE, 1L).withIndex()) {
                fixture.entries.createEntry(
                    CollectionEntry(
                        id = "overflow-$index",
                        name = "Figure $index",
                        category = "goods",
                        status = CollectionEntryStatus.OWNED,
                        purchasePrice = amount,
                        purchaseDate = AppFlowQaFixture.TODAY,
                        createdAt = AppFlowQaFixture.TIMESTAMP,
                        updatedAt = AppFlowQaFixture.TIMESTAMP,
                    ),
                )
            }
        }
        compose.setContent { GoodsPocketTheme { GoodsPocketApp(fixture.session) } }
        compose.waitUntil(10_000) {
            compose.onAllNodes(
                hasText("Today’s collection summary"),
            ).fetchSemanticsNodes().isNotEmpty()
        }
    }

    @After
    fun closeIsolatedCollection() {
        if (::fixture.isInitialized) fixture.close()
    }

    @Test
    fun overflowIsShownExplicitlyInsteadOfANegativeOrCappedCurrencyAmount() {
        compose.onNode(hasText(destination) and hasClickAction()).performClick()
        val amount = compose.onNodeWithText("Out of range")
        if (destination != "Collection") amount.performScrollTo()
        amount.assertIsDisplayed()
        compose.onNodeWithText("-9,223,372,036,854,775,808 KRW").assertDoesNotExist()
        compose.onNodeWithText("9,223,372,036,854,775,807 KRW").assertDoesNotExist()
    }

    companion object {
        @JvmStatic
        @Parameterized.Parameters(name = "{0}")
        fun cases(): List<Array<String>> = listOf("Home", "Collection", "My").map { arrayOf(it) }
    }
}
