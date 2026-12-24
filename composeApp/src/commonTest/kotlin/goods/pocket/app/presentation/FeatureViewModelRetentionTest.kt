@file:OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)

package goods.pocket.app.presentation

import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import goods.pocket.app.AppGraphOwner
import goods.pocket.app.data.InMemoryCollectionRepository
import goods.pocket.app.domain.collection.CollectionEntry
import goods.pocket.app.domain.collection.CollectionRepository
import goods.pocket.app.domain.collection.MarkPreorderReceivedUseCase
import goods.pocket.app.domain.dashboard.GetDashboardSummaryUseCase
import goods.pocket.app.domain.dashboard.GetRecentActivitiesUseCase
import goods.pocket.app.domain.event.Event
import goods.pocket.app.domain.event.EventRepository
import goods.pocket.app.domain.event.EventType
import goods.pocket.app.domain.service.AppClock
import goods.pocket.app.domain.service.IdGenerator
import goods.pocket.app.domain.settings.AppPreference
import goods.pocket.app.domain.settings.SettingsRepository
import goods.pocket.app.presentation.collection.CollectionSegment
import goods.pocket.app.presentation.collection.editor.CollectionDraft
import goods.pocket.app.presentation.navigation.ActiveEditor
import goods.pocket.app.presentation.navigation.AppDestination
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertSame
import kotlin.test.assertTrue
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.koin.dsl.koinApplication

class FeatureViewModelRetentionTest {
    @Test
    fun retainedOwnerPreservesRouteFiltersAndOneInFlightWrite() = runTest {
        Dispatchers.setMain(StandardTestDispatcher(testScheduler))
        val store = ViewModelStore()
        val gate = CompletableDeferred<Unit>()
        val backing = InMemoryCollectionRepository()
        var writes = 0
        val generatedIds = mutableListOf<String>()
        var closes = 0
        val repository = object : CollectionRepository by backing {
            override suspend fun createEntryFromDraft(entry: CollectionEntry): CollectionEntry? {
                writes++
                gate.await()
                return backing.createEntryFromDraft(entry)
            }
        }
        val fixtures = fixtureFactory(repository) { prefix ->
            generatedIds.add(prefix)
            "$prefix-${generatedIds.size}"
        }
        val factory = viewModelFactory {
            initializer {
                val graph = koinApplication { }
                AppGraphOwner(graph) {
                    closes++
                    graph.close()
                }
            }
        }
        try {
            val first =
                ViewModelProvider.create(store, factory)[AppGraphOwner::class]
            val features = fixtures.create(backgroundScope, first.viewModelStore)
            runCurrent()
            assertTrue(features.settings.state.value.hasLoaded)
            features.shell.navigate(AppDestination.Collection)
            features.collection.updateQuery("figure")
            features.collection.selectSegment(CollectionSegment.RESERVED)
            features.events.updateType(EventType.DELIVERY)
            features.shell.showEditor(ActiveEditor.CollectionEntryEditor("existing"))
            checkNotNull(features.collectionEditor())
            features.saveCollection(CollectionDraft("Figure", "Goods")) {}
            runCurrent()

            val recreated =
                ViewModelProvider.create(store, factory)[AppGraphOwner::class]
            assertSame(first, recreated)
            val retained = fixtures.create(backgroundScope, recreated.viewModelStore)
            assertSame(features.collection, retained.collection)
            assertSame(features.events, retained.events)
            assertSame(features.settings, retained.settings)
            assertSame(features.shell, retained.shell)
            assertEquals(AppDestination.Collection, retained.shell.state.value.destination)
            assertEquals(
                ActiveEditor.CollectionEntryEditor("existing"),
                retained.shell.state.value.editor,
            )
            assertEquals("figure", retained.collection.state.value.query)
            assertEquals(
                CollectionSegment.RESERVED,
                retained.collection.state.value.segment,
            )
            assertEquals(EventType.DELIVERY, retained.events.state.value.selectedType)
            assertTrue(checkNotNull(retained.collectionEditor()).command.state.value.isRunning)
            retained.saveCollection(CollectionDraft("Duplicate", "Goods")) {}
            gate.complete(Unit)
            runCurrent()
            assertEquals(1, writes)
            assertEquals(listOf("editor", "entry"), generatedIds)
            assertEquals(1, backing.getEntries().size)
            assertEquals(0, closes)
        } finally {
            store.clear()
            Dispatchers.resetMain()
        }
        assertEquals(1, closes)
    }

    @Test
    fun clearingFinalOwnerCancelsWorkAndClosesResourcesOnce() = runTest {
        Dispatchers.setMain(StandardTestDispatcher(testScheduler))
        val store = ViewModelStore()
        val gate = CompletableDeferred<Unit>()
        val backing = InMemoryCollectionRepository()
        var canceled = false
        var closes = 0
        val repository = object : CollectionRepository by backing {
            override suspend fun createEntryFromDraft(entry: CollectionEntry): CollectionEntry? {
                try {
                    gate.await()
                    return backing.createEntryFromDraft(entry)
                } finally {
                    canceled = true
                }
            }
        }
        val fixtures = fixtureFactory(repository) { "id" }
        val factory = viewModelFactory {
            initializer {
                val graph = koinApplication { }
                AppGraphOwner(graph) {
                    closes++
                    graph.close()
                }
            }
        }
        try {
            val owner =
                ViewModelProvider.create(store, factory)[AppGraphOwner::class]
            val features = fixtures.create(backgroundScope, owner.viewModelStore)
            runCurrent()
            assertTrue(features.settings.state.value.hasLoaded)
            features.saveCollection(CollectionDraft("Figure", "Goods")) {}
            runCurrent()
            assertTrue(checkNotNull(features.collectionEditor()).command.state.value.isRunning)
            val editor = checkNotNull(features.collectionEditor())
            store.clear()
            runCurrent()
            assertTrue(canceled)
            assertFalse(editor.command.state.value.isRunning)
            assertTrue(backing.getEntries().isEmpty())
            assertEquals(1, closes)
            val fresh =
                ViewModelProvider.create(store, factory)[AppGraphOwner::class]
            val freshFeatures = fixtures.create(backgroundScope, fresh.viewModelStore)
            assertEquals(AppDestination.Home, freshFeatures.shell.state.value.destination)
        } finally {
            store.clear()
            Dispatchers.resetMain()
        }
        assertEquals(2, closes)
    }
}

private fun fixtureFactory(
    repository: CollectionRepository,
    ids: (String) -> String,
): FeatureViewModelFixtureFactory {
    val clock = object : AppClock {
        override fun currentDate(): String = "2026-10-08"
        override fun currentTimestamp(): String = "2026-10-08T10:00:00Z"
    }
    val events = object : EventRepository {
        private val values = MutableStateFlow<List<Event>>(emptyList())
        override fun observeEvents() = values
        override suspend fun getEvents(): List<Event> = values.value
        override suspend fun createEvent(event: Event): Event? {
            val stored = values.value.firstOrNull { it.id == event.id }
            if (stored != null) return stored.takeIf { it.matchesCreation(event) }
            values.value += event
            return event
        }
        override suspend fun updateEventDetails(event: Event): Event? {
            val existing = values.value.firstOrNull { it.id == event.id } ?: return null
            val updated = existing.copy(
                title = event.title,
                targetDate = event.targetDate,
                eventType = event.eventType,
                updatedAt = event.updatedAt,
            )
            values.value = values.value.map { if (it.id == event.id) updated else it }
            return updated
        }
        override suspend fun deleteEvent(id: String) {
            values.value = values.value.filterNot { it.id == id }
        }
    }
    val settings = object : SettingsRepository {
        private val value = MutableStateFlow(AppPreference())
        override fun observePreferences() = value
        override suspend fun getAppPreferences(): AppPreference = value.value
        override suspend fun updateAppPreferences(preferences: AppPreference) {
            value.value = preferences
        }
    }
    return FeatureViewModelFixtureFactory(
        repository,
        events,
        settings,
        clock,
        object : IdGenerator {
            override fun generate(prefix: String): String = ids(prefix)
        },
        MarkPreorderReceivedUseCase(repository, clock),
        GetDashboardSummaryUseCase(),
        GetRecentActivitiesUseCase(),
        tutorial = goods.pocket.app.testing.CompletedTutorialRepository,
        notificationPreferences = goods.pocket.app.testing.TestNotificationPreferences(),
        notificationGateway = goods.pocket.app.testing.TestNotificationGateway(),
    )
}
