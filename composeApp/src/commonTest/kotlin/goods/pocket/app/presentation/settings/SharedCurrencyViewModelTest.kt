@file:OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)

package goods.pocket.app.presentation.settings

import goods.pocket.app.data.InMemoryCollectionRepository
import goods.pocket.app.domain.collection.CollectionEntry
import goods.pocket.app.domain.collection.CollectionEntryStatus
import goods.pocket.app.domain.collection.MarkPreorderReceivedUseCase
import goods.pocket.app.domain.dashboard.GetDashboardSummaryUseCase
import goods.pocket.app.domain.dashboard.GetRecentActivitiesUseCase
import goods.pocket.app.domain.event.Event
import goods.pocket.app.domain.event.EventRepository
import goods.pocket.app.domain.service.AppClock
import goods.pocket.app.domain.service.IdGenerator
import goods.pocket.app.domain.settings.AppPreference
import goods.pocket.app.domain.settings.SettingsRepository
import goods.pocket.app.presentation.FeatureViewModelFixtureFactory
import goods.pocket.app.presentation.collection.editor.CollectionDraft
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest

class SharedCurrencyViewModelTest {
    @Test
    fun loadedCurrencyUpdatesSummariesAndNewEntriesWithoutRewritingExistingEntries() = runTest {
        val original = CollectionEntry(
            id = "existing", name = "Won fixture", category = "goods",
            status = CollectionEntryStatus.OWNED,
            purchasePrice = 12000, purchaseDate = "2026-10-04", currencyCode = "KRW",
            createdAt = "2026-10-04T00:00:00Z", updatedAt = "2026-10-04T00:00:00Z",
        )
        val repository = InMemoryCollectionRepository(listOf(original))
        val settings = DeferredCurrencySettings()
        val clock = object : AppClock {
            override fun currentDate(): String = "2026-10-04"
            override fun currentTimestamp(): String = "2026-10-04T00:00:00Z"
        }
        val session = FeatureViewModelFixtureFactory(
            repository,
            EmptyCurrencyEvents(),
            settings,
            clock,
            object : IdGenerator {
                override fun generate(prefix: String): String = "$prefix-new"
            },
            MarkPreorderReceivedUseCase(repository, clock),
            GetDashboardSummaryUseCase(),
            GetRecentActivitiesUseCase(),
            tutorial = goods.pocket.app.testing.CompletedTutorialRepository,
            notificationPreferences = goods.pocket.app.testing.TestNotificationPreferences(),
            notificationGateway = goods.pocket.app.testing.TestNotificationGateway(),
        ).create(backgroundScope)
        try {
            runCurrent()
            val draft = CollectionDraft(
                name = "Dollar fixture",
                category = "goods",
                price = "25",
                purchaseDate = clock.currentDate(),
            )
            session.saveCollection(draft) {}
            runCurrent()
            assertEquals(listOf(original), repository.getAllEntries())
            assertFalse(session.settings.state.value.hasLoaded)

            settings.preferences.value = AppPreference(currencyCode = "USD")
            runCurrent()
            session.saveCollection(draft) {}
            runCurrent()
            assertEquals(original, repository.getEntry(original.id))
            assertEquals("USD", repository.getEntry("entry-new")?.currencyCode)
            assertEquals(25L, session.home.state.value.summary.monthlySpend)
            assertEquals("USD", session.home.state.value.summary.currencyCode)
            assertEquals(25L, session.my.state.value.profile.monthlySpend)
            assertEquals("USD", session.collection.state.value.summaryCurrencyCode)
            assertEquals(2, session.home.state.value.summary.ownedItemCount)

            session.settings.openFormatEditor(SettingsFormat.CURRENCY)
            session.settings.selectFormat("KRW")
            session.settings.saveFormat()
            runCurrent()
            assertEquals(12000L, session.home.state.value.summary.monthlySpend)
            assertEquals(12000L, session.my.state.value.profile.monthlySpend)
            assertEquals("USD", repository.getEntry("entry-new")?.currencyCode)
        } finally {
            session.close()
        }
    }
}

private class DeferredCurrencySettings : SettingsRepository {
    val preferences = MutableStateFlow<AppPreference?>(null)
    override fun observePreferences(): Flow<AppPreference> = preferences.filterNotNull()
    override suspend fun getAppPreferences(): AppPreference = checkNotNull(preferences.value)
    override suspend fun updateAppPreferences(preferences: AppPreference) {
        this.preferences.value = preferences
    }
}

private class EmptyCurrencyEvents : EventRepository {
    override fun observeEvents(): Flow<List<Event>> = flowOf(emptyList())
    override suspend fun getEvents(): List<Event> = emptyList()
    override suspend fun createEvent(event: Event): Event? = error("Unexpected event write")
    override suspend fun updateEventDetails(event: Event): Event? = error("Unexpected event write")
    override suspend fun deleteEvent(id: String) = error("Unexpected event write")
}
