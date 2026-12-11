package goods.pocket.app.presentation.qa

import android.content.Context
import app.cash.sqldelight.driver.android.AndroidSqliteDriver
import goods.pocket.app.data.local.CollectionLocalDataSource
import goods.pocket.app.data.local.EventLocalDataSource
import goods.pocket.app.data.local.GoodsPocketStore
import goods.pocket.app.data.local.SettingsLocalDataSource
import goods.pocket.app.data.local.TutorialLocalDataSource
import goods.pocket.app.data.repository.SqlCollectionRepository
import goods.pocket.app.data.repository.SqlEventRepository
import goods.pocket.app.data.repository.SqlSettingsRepository
import goods.pocket.app.data.repository.SqlTutorialRepository
import goods.pocket.app.db.GoodsPocketDatabase
import goods.pocket.app.domain.collection.CollectionRepository
import goods.pocket.app.domain.collection.MarkPreorderReceivedUseCase
import goods.pocket.app.domain.dashboard.GetDashboardSummaryUseCase
import goods.pocket.app.domain.dashboard.GetRecentActivitiesUseCase
import goods.pocket.app.domain.notification.NotificationGateway
import goods.pocket.app.domain.service.AppClock
import goods.pocket.app.domain.service.IdGenerator
import goods.pocket.app.domain.settings.AppPreference
import goods.pocket.app.domain.tutorial.TutorialRepository
import goods.pocket.app.presentation.FeatureViewModelFixture
import goods.pocket.app.presentation.FeatureViewModelFixtureFactory
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.runBlocking

/** Each journey has a new unnamed database; the installed application's storage is never opened. */
internal class AppFlowQaFixture(
    context: Context,
    hasSeenTutorial: Boolean = true,
    tutorialHistory: TutorialRepository? = null,
    notificationGateway: NotificationGateway = goods.pocket.app.testing.TestNotificationGateway(),
) {
    private val driver = AndroidSqliteDriver(GoodsPocketDatabase.Schema, context, name = null)
    private val store = GoodsPocketStore({ driver }, Dispatchers.IO)
    private val storedEntries =
        SqlCollectionRepository(CollectionLocalDataSource(store), Dispatchers.IO)

    @Volatile
    var shouldFailNextDelete = false

    @Volatile
    var deleteAttempts = 0
        private set
    val entries: CollectionRepository = object : CollectionRepository by storedEntries {
        override suspend fun deleteEntry(id: String) {
            deleteAttempts++
            if (shouldFailNextDelete) {
                shouldFailNextDelete = false
                error("Injected QA deletion failure")
            }
            storedEntries.deleteEntry(id)
        }
    }
    val events = SqlEventRepository(EventLocalDataSource(store), Dispatchers.IO)
    val settings = SqlSettingsRepository(SettingsLocalDataSource(store))
    val tutorial = SqlTutorialRepository(TutorialLocalDataSource(store))
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val clock = object : AppClock {
        override fun currentDate() = TODAY
        override fun currentTimestamp() = TIMESTAMP
    }
    private val ids = object : IdGenerator {
        private var sequence = 0
        override fun generate(prefix: String) = "qa-$prefix-${++sequence}"
    }
    val session: FeatureViewModelFixture

    init {
        runBlocking {
            settings.updateAppPreferences(AppPreference(languageCode = "en"))
            if (hasSeenTutorial) tutorial.markIntroSeen()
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
            tutorial = tutorialHistory ?: tutorial,
            notificationPreferences = goods.pocket.app.testing.TestNotificationPreferences(),
            notificationGateway = notificationGateway,
        ).create(scope)
    }

    fun close() {
        session.close()
        scope.cancel()
        driver.close()
    }

    companion object {
        const val TODAY = "2028-02-20"
        const val TIMESTAMP = "2028-02-20T09:00:00Z"
    }
}
