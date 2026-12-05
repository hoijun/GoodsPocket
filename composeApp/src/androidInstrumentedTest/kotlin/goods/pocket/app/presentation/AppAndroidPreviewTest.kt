package goods.pocket.app.presentation

import android.content.ContextWrapper
import androidx.activity.ComponentActivity
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performScrollTo
import androidx.test.platform.app.InstrumentationRegistry
import goods.pocket.app.AppAndroidPreview
import goods.pocket.app.data.androidDatabaseContext
import java.io.File
import java.util.Locale
import java.util.concurrent.atomic.AtomicInteger
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Rule
import org.junit.Test

class AppAndroidPreviewTest {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private val databaseOpens = AtomicInteger()
    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private var originalLocale = Locale.getDefault()

    @Before
    fun rejectProductionDatabaseAccess() {
        originalLocale = Locale.getDefault()
        androidDatabaseContext = object : ContextWrapper(context) {
            override fun getDatabasePath(name: String): File {
                databaseOpens.incrementAndGet()
                error("The preview must render without opening production storage")
            }
        }
    }

    @After
    fun restoreProcessDefaults() {
        androidDatabaseContext = context.applicationContext
        Locale.setDefault(originalLocale)
    }

    @Test
    fun previewRendersLoadedHomeWithoutOpeningProductionStorage() {
        compose.setContent { AppAndroidPreview() }

        compose.onNodeWithContentDescription("GoodsPocket").assertIsDisplayed()
        compose.onNodeWithText("오늘의 수집 요약").assertIsDisplayed()
        compose.onNodeWithText("0원").performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("2026년 1월").assertIsDisplayed()
        compose.onNodeWithText("다시 시도").assertDoesNotExist()
        compose.runOnIdle { assertEquals(0, databaseOpens.get()) }
    }
}
