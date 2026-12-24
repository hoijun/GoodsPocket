@file:OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)

package goods.pocket.app.presentation.state

import goods.pocket.app.data.InMemoryCollectionRepository
import goods.pocket.app.domain.collection.CollectionEntry
import goods.pocket.app.domain.collection.CollectionEntryStatus
import goods.pocket.app.domain.collection.CollectionRepository
import goods.pocket.app.domain.collection.MarkPreorderReceivedUseCase
import goods.pocket.app.domain.collection.collectionRecencyOrder
import goods.pocket.app.domain.dashboard.GetDashboardSummaryUseCase
import goods.pocket.app.domain.dashboard.GetRecentActivitiesUseCase
import goods.pocket.app.domain.event.Event
import goods.pocket.app.domain.event.EventRepository
import goods.pocket.app.domain.event.EventType
import goods.pocket.app.domain.service.AppClock
import goods.pocket.app.domain.service.IdGenerator
import goods.pocket.app.domain.settings.AppPreference
import goods.pocket.app.domain.settings.SettingsRepository
import goods.pocket.app.presentation.FeatureViewModelFixture
import goods.pocket.app.presentation.FeatureViewModelFixtureFactory
import goods.pocket.app.presentation.collection.editor.CollectionDraft
import goods.pocket.app.presentation.events.editor.EventDraft
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest

class CrossFeatureReadRecoveryTest {
    @Test
    fun collectionFailureKeepsHomeAndMyUnknownUntilEachReadIsRetried() = runTest {
        initialFailureRecovers(ReadSource.COLLECTION)
    }

    @Test
    fun eventFailureKeepsHomeAndMyUnknownUntilEachReadIsRetried() = runTest {
        initialFailureRecovers(ReadSource.EVENTS)
    }

    @Test
    fun collectionFailureRetainsBothSummariesWhileFeatureWritesSucceedAndRetryOnlyReads() =
        runTest {
            loadedFailureRecovers(ReadSource.COLLECTION)
        }

    @Test
    fun eventFailureRetainsBothSummariesWhileFeatureWritesSucceedAndRetryOnlyReads() = runTest {
        loadedFailureRecovers(ReadSource.EVENTS)
    }

    @Test
    fun closingSessionCancelsAllReadersAndPreventsFurtherSummaryUpdates() = runTest {
        val fixture = CrossFeatureFixture()
        val session = fixture.create(backgroundScope)
        runCurrent()
        assertTrue(fixture.collections.reads.activeReaders > 0)
        assertTrue(fixture.events.reads.activeReaders > 0)
        val home = session.home.state.value
        val my = session.my.state.value

        session.close()
        runCurrent()
        assertEquals(0, fixture.collections.reads.activeReaders)
        assertEquals(0, fixture.events.reads.activeReaders)
        checkNotNull(fixture.collections.createEntryFromDraft(crossFeatureEntry("after-close")))
        fixture.events.createEvent(crossFeatureEvent("after-close"))
        session.home.retryLoad()
        session.my.retryLoad()
        runCurrent()

        assertEquals(home, session.home.state.value)
        assertEquals(my, session.my.state.value)
        assertEquals(0, fixture.collections.reads.activeReaders)
        assertEquals(0, fixture.events.reads.activeReaders)
    }

    private suspend fun TestScope.initialFailureRecovers(source: ReadSource) {
        val fixture = CrossFeatureFixture()
        fixture.fail(source)
        val session = fixture.create(backgroundScope)
        runCurrent()
        assertTrue(session.home.state.value.hasLoadFailure)
        assertTrue(session.my.state.value.hasLoadFailure)
        assertFalse(session.home.state.value.hasLoaded)
        assertFalse(session.my.state.value.hasLoaded)
        assertTrue(session.settings.state.value.hasLoaded)

        fixture.recover(source)
        session.home.retryLoad()
        runCurrent()
        assertSummary(session, owned = 1, upcoming = 1, includeMy = false)
        assertFalse(session.home.state.value.hasLoadFailure)
        assertTrue(session.my.state.value.hasLoadFailure)
        assertFalse(session.my.state.value.hasLoaded)

        session.my.retryLoad()
        runCurrent()
        assertSummary(session, owned = 1, upcoming = 1)
        assertFalse(session.my.state.value.hasLoadFailure)
        assertEquals(0, fixture.collections.writes)
        assertEquals(0, fixture.events.writes)
        session.close()
    }

    private suspend fun TestScope.loadedFailureRecovers(source: ReadSource) {
        val fixture = CrossFeatureFixture()
        val session = fixture.create(backgroundScope)
        runCurrent()
        assertSummary(session, owned = 1, upcoming = 1)
        val previousSummary = session.home.state.value.summary
        val previousProfile = session.my.state.value.profile

        fixture.fail(source)
        runCurrent()
        assertTrue(session.home.state.value.hasLoadFailure)
        assertTrue(session.my.state.value.hasLoadFailure)
        session.shell.openQuickAdd()
        session.saveCollection(CollectionDraft(name = "New goods", category = "goods")) {}
        session.shell.openQuickAdd()
        session.saveEvent(EventDraft("New delivery", "2026-12-10", EventType.DELIVERY)) {}
        runCurrent()

        assertEquals(previousSummary, session.home.state.value.summary)
        assertEquals(previousProfile, session.my.state.value.profile)
        assertTrue(session.home.state.value.hasLoaded)
        assertTrue(session.my.state.value.hasLoaded)
        assertEquals(2, fixture.collections.getEntries().size)
        assertEquals(2, fixture.events.getEvents().size)
        assertEquals(1, fixture.collections.writes)
        assertEquals(1, fixture.events.writes)

        fixture.recover(source)
        session.home.retryLoad()
        runCurrent()
        assertSummary(session, owned = 2, upcoming = 2, includeMy = false)
        assertEquals(previousProfile, session.my.state.value.profile)
        assertTrue(session.my.state.value.hasLoadFailure)
        session.my.retryLoad()
        session.events.retryLoad()
        checkNotNull(session.collectionEditor()).command.retry()
        checkNotNull(session.eventEditor()).command.retry()
        runCurrent()

        assertSummary(session, owned = 2, upcoming = 2)
        assertFalse(session.home.state.value.hasLoadFailure)
        assertFalse(session.my.state.value.hasLoadFailure)
        assertEquals(1, fixture.collections.writes)
        assertEquals(1, fixture.events.writes)
        session.close()
    }

    private fun assertSummary(
        session: FeatureViewModelFixture,
        owned: Int,
        upcoming: Int,
        includeMy: Boolean = true,
    ) {
        assertTrue(session.home.state.value.hasLoaded)
        assertEquals(owned, session.home.state.value.summary.ownedItemCount)
        assertEquals(100L, session.home.state.value.summary.monthlySpend)
        assertEquals(upcoming, session.home.state.value.upcomingEvents.size)
        if (includeMy) {
            assertTrue(session.my.state.value.hasLoaded)
            assertEquals(owned, session.my.state.value.profile.ownedItemCount)
            assertEquals(100L, session.my.state.value.profile.monthlySpend)
            assertEquals(upcoming, session.my.state.value.profile.upcomingEventCount)
        }
    }
}

private enum class ReadSource {
    COLLECTION,
    EVENTS,
}

private class CrossFeatureFixture {
    val collections = CrossFeatureCollections(
        InMemoryCollectionRepository(listOf(crossFeatureEntry("old"))),
    )
    val events = CrossFeatureEvents(listOf(crossFeatureEvent("old")))

    fun fail(source: ReadSource) {
        when (source) {
            ReadSource.COLLECTION -> collections.reads.fail()
            ReadSource.EVENTS -> events.reads.fail()
        }
    }

    suspend fun recover(source: ReadSource) {
        when (source) {
            ReadSource.COLLECTION -> collections.reads.publish(collections.getAllEntries())
            ReadSource.EVENTS -> events.reads.publish(events.getEvents())
        }
    }

    fun create(scope: CoroutineScope): FeatureViewModelFixture {
        var nextId = 0
        val ids = object : IdGenerator {
            override fun generate(prefix: String): String = "$prefix-${nextId++}"
        }
        val settings = object : SettingsRepository {
            override fun observePreferences(): Flow<AppPreference> = flowOf(AppPreference())

            override suspend fun getAppPreferences(): AppPreference = AppPreference()

            override suspend fun updateAppPreferences(preferences: AppPreference): Unit =
                error("Settings write not expected")
        }
        return FeatureViewModelFixtureFactory(
            collections,
            events,
            settings,
            crossFeatureClock,
            ids,
            MarkPreorderReceivedUseCase(collections, crossFeatureClock),
            GetDashboardSummaryUseCase(),
            GetRecentActivitiesUseCase(),
            tutorial = goods.pocket.app.testing.CompletedTutorialRepository,
            notificationPreferences = goods.pocket.app.testing.TestNotificationPreferences(),
            notificationGateway = goods.pocket.app.testing.TestNotificationGateway(),
        ).create(scope)
    }
}

private class CrossFeatureCollections(private val backing: InMemoryCollectionRepository) :
    CollectionRepository by backing {
    val reads = CrossFeatureReads(listOf(crossFeatureEntry("old")))
    var writes = 0
        private set

    override fun observeAllEntries(): Flow<List<CollectionEntry>> =
        reads.observe().map { it.sortedWith(collectionRecencyOrder) }

    override suspend fun createEntryFromDraft(entry: CollectionEntry): CollectionEntry? {
        writes++
        val saved = backing.createEntryFromDraft(entry) ?: return null
        reads.publishIfHealthy(backing.getAllEntries())
        return saved
    }
}

private class CrossFeatureEvents(initial: List<Event>) : EventRepository {
    val reads = CrossFeatureReads(initial)
    private var events = initial
    var writes = 0
        private set

    override fun observeEvents(): Flow<List<Event>> = reads.observe()

    override suspend fun getEvents(): List<Event> = events

    override suspend fun createEvent(event: Event): Event? {
        val stored = events.firstOrNull { it.id == event.id }
        if (stored != null) return stored.takeIf { it.matchesCreation(event) }
        storeEvent(event)
        return event
    }

    private fun storeEvent(event: Event) {
        writes++
        events = events.filterNot { it.id == event.id } + event
        reads.publishIfHealthy(events)
    }

    override suspend fun updateEventDetails(event: Event): Event? {
        val existing = events.firstOrNull { it.id == event.id } ?: return null
        val updated = existing.copy(
            title = event.title,
            targetDate = event.targetDate,
            eventType = event.eventType,
            updatedAt = event.updatedAt,
        )
        storeEvent(updated)
        return updated
    }

    override suspend fun deleteEvent(id: String) {
        error("Event delete not expected")
    }
}

private class CrossFeatureReads<T>(initial: List<T>) {
    private val snapshots = MutableStateFlow(Result.success(initial))
    var activeReaders = 0
        private set

    fun observe(): Flow<List<T>> = flow {
        activeReaders++
        try {
            emitAll(snapshots.map { it.getOrThrow() })
        } finally {
            activeReaders--
        }
    }

    fun fail() {
        snapshots.value = Result.failure(IllegalStateException("Read unavailable"))
    }

    fun publish(values: List<T>) {
        snapshots.value = Result.success(values)
    }

    fun publishIfHealthy(values: List<T>) {
        if (snapshots.value.isSuccess) publish(values)
    }
}

private val crossFeatureClock = object : AppClock {
    override fun currentDate(): String = "2026-11-29"

    override fun currentTimestamp(): String = "2026-11-29T03:00:00Z"
}

private fun crossFeatureEntry(id: String): CollectionEntry = CollectionEntry(
    id,
    "Goods $id",
    "goods",
    CollectionEntryStatus.OWNED,
    purchasePrice = 100L,
    purchaseDate = "2026-11-01",
    createdAt = crossFeatureClock.currentTimestamp(),
    updatedAt = crossFeatureClock.currentTimestamp(),
)

private fun crossFeatureEvent(id: String): Event = Event(
    id,
    "Event $id",
    EventType.RELEASE,
    "2026-12-08",
    createdAt = crossFeatureClock.currentTimestamp(),
    updatedAt = crossFeatureClock.currentTimestamp(),
)
