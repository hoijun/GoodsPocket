@file:OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)

package goods.pocket.app.presentation.state

import goods.pocket.app.domain.collection.CollectionEntry
import goods.pocket.app.domain.collection.CollectionEntryStatus
import goods.pocket.app.domain.collection.CollectionRepository
import goods.pocket.app.domain.collection.MarkPreorderReceivedUseCase
import goods.pocket.app.domain.collection.ReceiptResult
import goods.pocket.app.domain.collection.ReservationResult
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
import goods.pocket.app.presentation.events.buildEventJournalOverview
import goods.pocket.app.presentation.home.HomeUiState
import goods.pocket.app.presentation.my.MyUiState
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest

class CurrentDateProjectionTest {
    @Test
    fun monthChangePublishesSpendingAndUpcomingEventsTogether() = runTest {
        val fixture = DateProjectionFixture("2026-11-30", listOf("2026-11-30", "2026-12-01"))
        val dispatcher = UnconfinedTestDispatcher(testScheduler)
        val session = fixture.create(CoroutineScope(backgroundScope.coroutineContext + dispatcher))
        val home = mutableListOf<HomeUiState>()
        val my = mutableListOf<MyUiState>()
        runCurrent()
        backgroundScope.launch(dispatcher) { session.home.state.toList(home) }
        backgroundScope.launch(dispatcher) { session.my.state.toList(my) }

        fixture.clock.today = "2026-12-01"
        session.date.refresh()
        runCurrent()
        session.close()

        assertEquals(listOf("2026-11-30", "2026-12-01"), home.map { it.currentDate })
        assertEquals(listOf(100L, 200L), home.map { it.summary.monthlySpend })
        assertEquals(listOf(2, 1), home.map { it.upcomingEvents.size })
        assertEquals(listOf(100L, 200L), my.map { it.profile.monthlySpend })
        assertEquals(listOf(2, 1), my.map { it.profile.upcomingEventCount })
    }

    @Test
    fun leapDayAndMonthRefreshUpdateEveryProjectionWithoutWritesOrObserverRestarts() = runTest {
        val fixture = DateProjectionFixture(
            "2028-02-28",
            listOf("2028-02-28", "2028-02-29", "2028-03-01"),
        )
        val session = fixture.create(backgroundScope)
        runCurrent()
        assertProjection(session, "2028-02-28", 300L, 0L, fixture.dates)
        val collectionReads = fixture.collections.observations
        val eventReads = fixture.events.observations

        fixture.clock.today = "2028-02-29"
        session.date.refresh()
        runCurrent()
        assertProjection(session, "2028-02-29", 300L, 0L, fixture.dates.drop(1))

        fixture.clock.today = "2028-03-01"
        session.date.refresh()
        runCurrent()
        assertProjection(session, "2028-03-01", 400L, 300L, fixture.dates.takeLast(1))
        assertEquals(collectionReads, fixture.collections.observations)
        assertEquals(eventReads, fixture.events.observations)
        assertEquals(0, fixture.collections.writeAttempts)
        assertEquals(0, fixture.events.writeAttempts)
        session.close()
    }

    @Test
    fun yearRolloverRefreshUpdatesSpendingAndUpcomingEventsWithoutWritesOrObserverRestarts() =
        runTest {
            val fixture = DateProjectionFixture(
                "2026-12-31",
                listOf("2026-12-31", "2027-01-01"),
            )
            val session = fixture.create(backgroundScope)
            runCurrent()
            assertProjection(session, "2026-12-31", 100L, 0L, fixture.dates)
            val collectionReads = fixture.collections.observations
            val eventReads = fixture.events.observations

            fixture.clock.today = "2027-01-01"
            session.date.refresh()
            runCurrent()

            assertProjection(session, "2027-01-01", 200L, 100L, fixture.dates.takeLast(1))
            assertEquals(collectionReads, fixture.collections.observations)
            assertEquals(eventReads, fixture.events.observations)
            assertEquals(0, fixture.collections.writeAttempts)
            assertEquals(0, fixture.events.writeAttempts)
            session.close()
        }

    private fun assertProjection(
        session: FeatureViewModelFixture,
        today: String,
        monthlySpend: Long,
        previousMonthSpend: Long,
        upcomingDates: List<String>,
    ) {
        val home = session.home.state.value
        val my = session.my.state.value
        val events = session.events.state.value
        assertFalse(home.hasLoadFailure)
        assertFalse(my.hasLoadFailure)
        assertEquals(today, home.currentDate)
        assertEquals(today, events.currentDate)
        assertEquals(monthlySpend, home.summary.monthlySpend)
        assertEquals(previousMonthSpend, home.summary.previousMonthSpend)
        assertEquals(monthlySpend, my.profile.monthlySpend)
        assertEquals(upcomingDates, home.upcomingEvents.map { it.targetDate })
        assertEquals(upcomingDates.size, my.profile.upcomingEventCount)
        val overview = buildEventJournalOverview(
            events.events,
            events.selectedType,
            events.currentDate,
        )
        assertEquals(today.take(7).replace('-', '.'), overview.headlineMonth)
        assertEquals(upcomingDates.first(), overview.featuredEvent?.targetDate)
    }
}

private class DateProjectionFixture(initialDate: String, val dates: List<String>) {
    val clock = ProjectionClock(initialDate)
    val collections = ProjectionCollections(
        dates.mapIndexed { index, date ->
            CollectionEntry(
                id = "entry-$date",
                name = "Goods $date",
                category = "goods",
                status = CollectionEntryStatus.OWNED,
                purchaseDate = date,
                purchasePrice = 100L * (1L shl index),
                createdAt = "${date}T00:00:00Z",
                updatedAt = "${date}T00:00:00Z",
            )
        },
    )
    val events = ProjectionEvents(
        dates.map { date ->
            Event(
                id = "event-$date",
                title = "Event $date",
                eventType = EventType.RELEASE,
                targetDate = date,
                createdAt = "${date}T00:00:00Z",
                updatedAt = "${date}T00:00:00Z",
            )
        },
    )

    fun create(scope: CoroutineScope): FeatureViewModelFixture {
        val ids = object : IdGenerator {
            override fun generate(prefix: String): String = error("ID generation not expected")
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
            clock,
            ids,
            MarkPreorderReceivedUseCase(collections, clock),
            GetDashboardSummaryUseCase(),
            GetRecentActivitiesUseCase(),
            tutorial = goods.pocket.app.testing.CompletedTutorialRepository,
            notificationPreferences = goods.pocket.app.testing.TestNotificationPreferences(),
            notificationGateway = goods.pocket.app.testing.TestNotificationGateway(),
        ).create(scope)
    }
}

private class ProjectionClock(var today: String) : AppClock {
    override fun currentDate(): String = today

    override fun currentTimestamp(): String = "${today}T00:00:00Z"
}

private class ProjectionCollections(entries: List<CollectionEntry>) : CollectionRepository {
    private val entries = MutableStateFlow(entries.sortedWith(collectionRecencyOrder))
    var observations = 0
        private set
    var writeAttempts = 0
        private set

    override fun observeEntries(): Flow<List<CollectionEntry>> {
        observations++
        return entries
    }

    override fun observeAllEntries(): Flow<List<CollectionEntry>> = observeEntries()

    override suspend fun getEntries(): List<CollectionEntry> = entries.value

    override suspend fun getAllEntries(): List<CollectionEntry> = entries.value

    override suspend fun getEntry(id: String): CollectionEntry? = entries.value.find { it.id == id }

    override suspend fun updateEntry(entry: CollectionEntry): Unit = unexpectedWrite()
    override suspend fun createEntryFromDraft(entry: CollectionEntry): CollectionEntry? =
        unexpectedWrite()

    override suspend fun deleteEntry(id: String): Unit = unexpectedWrite()

    override suspend fun cancelReservation(id: String, canceledAt: String): ReservationResult =
        unexpectedWrite()

    override suspend fun receiveReservation(
        id: String,
        receivedAt: String,
        receivedDate: String,
    ): ReceiptResult = unexpectedWrite()

    private fun unexpectedWrite(): Nothing {
        writeAttempts++
        error("Collection write not expected")
    }
}

private class ProjectionEvents(events: List<Event>) : EventRepository {
    private val events = MutableStateFlow(events)
    var observations = 0
        private set
    var writeAttempts = 0
        private set

    override fun observeEvents(): Flow<List<Event>> {
        observations++
        return events
    }

    override suspend fun getEvents(): List<Event> = events.value

    override suspend fun createEvent(event: Event): Event? = unexpectedWrite()

    override suspend fun updateEventDetails(event: Event): Event? = unexpectedWrite()

    override suspend fun deleteEvent(id: String): Unit = unexpectedWrite()

    private fun unexpectedWrite(): Nothing {
        writeAttempts++
        error("Event write not expected")
    }
}
