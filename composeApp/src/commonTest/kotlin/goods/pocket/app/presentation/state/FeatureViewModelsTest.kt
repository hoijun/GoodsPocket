@file:OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)

package goods.pocket.app.presentation.state

import goods.pocket.app.data.InMemoryCollectionRepository
import goods.pocket.app.domain.collection.CollectionEntry
import goods.pocket.app.domain.collection.CollectionEntryStatus
import goods.pocket.app.domain.collection.CollectionRepository
import goods.pocket.app.domain.collection.MarkPreorderReceivedUseCase
import goods.pocket.app.domain.collection.ReservationDetails
import goods.pocket.app.domain.dashboard.GetDashboardSummaryUseCase
import goods.pocket.app.domain.dashboard.GetRecentActivitiesUseCase
import goods.pocket.app.domain.event.Event
import goods.pocket.app.domain.event.EventRepository
import goods.pocket.app.domain.event.EventType
import goods.pocket.app.domain.service.AppClock
import goods.pocket.app.domain.service.IdGenerator
import goods.pocket.app.domain.settings.AppPreference
import goods.pocket.app.domain.settings.SettingsRepository
import goods.pocket.app.presentation.FeatureViewModelFixtureFactory
import goods.pocket.app.presentation.collection.CollectionSegment
import goods.pocket.app.presentation.collection.editor.CollectionDraft
import goods.pocket.app.presentation.collection.editor.collectionEditorDraft
import goods.pocket.app.presentation.events.editor.EventDraft
import goods.pocket.app.presentation.settings.SettingsViewModel
import goods.pocket.app.testing.CollectionFeatureFixture
import goods.pocket.app.testing.EventFeatureFixture
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest

class FeatureViewModelsTest {
    @Test
    fun quickAddPricesUsePurchaseOrReservationAmountsOnTheCreationDate() = runTest {
        val repository = InMemoryCollectionRepository()
        val holder = CollectionFeatureFixture(
            repository,
            MarkPreorderReceivedUseCase(repository, clock),
            clock,
            ids(),
            backgroundScope,
        )
        for (status in CollectionEntryStatus.entries) {
            holder.save(
                CollectionDraft(
                    name = "Figure",
                    category = "goods",
                    status = status,
                    reservationStore = "Store",
                    releaseDate = "2026-12-01",
                    price = " 12000 ",
                    purchaseDate = clock.currentDate(),
                    orderDate = clock.currentDate(),
                ),
            ) {}
            runCurrent()
            val saved = repository.getAllEntries().last()
            if (status == CollectionEntryStatus.RESERVED) {
                assertEquals(12000L, saved.reservation?.totalPrice)
                assertEquals(clock.currentDate(), saved.reservation?.orderDate)
                assertNull(saved.purchasePrice)
                assertNull(saved.purchaseDate)
            } else {
                assertEquals(12000L, saved.purchasePrice)
                assertEquals(clock.currentDate(), saved.purchaseDate)
                assertNull(saved.reservation)
            }
            assertEquals(
                12000L,
                GetDashboardSummaryUseCase()(listOf(saved), "2026-10").monthlySpend,
            )
        }
    }

    @Test
    fun unchangedEditorFieldsPreserveExistingMoneyAndDates() = runTest {
        for (status in CollectionEntryStatus.entries) {
            val original = entry().copy(
                status = status,
                purchasePrice = 23000L,
                purchaseDate = "2026-09-01",
                reservation = ReservationDetails(orderDate = "2026-08-01", totalPrice = 45000L),
            )
            val repository = InMemoryCollectionRepository(listOf(original))
            val holder = CollectionFeatureFixture(
                repository,
                MarkPreorderReceivedUseCase(repository, clock),
                clock,
                ids(),
                backgroundScope,
            )
            runCurrent()
            holder.save(
                collectionEditorDraft(original).copy(
                    reservationStore = "Store",
                    releaseDate = "2026-12-01",
                    note = "New memo",
                ),
                original.id,
            ) {}
            runCurrent()
            val saved = assertNotNull(repository.getEntry(original.id))
            assertEquals(original.purchasePrice, saved.purchasePrice)
            assertEquals(original.purchaseDate, saved.purchaseDate)
            assertEquals(original.reservation, saved.reservation)
            assertEquals("New memo", saved.note)
        }
    }

    @Test
    fun savingOwnedEntryIgnoresHiddenReservationInputAndPreservesExistingHistory() = runTest {
        val original = entry().copy(releaseDate = "legacy", reservationStore = "Original store")
        val repository = InMemoryCollectionRepository(listOf(original))
        val holder = CollectionFeatureFixture(
            repository,
            MarkPreorderReceivedUseCase(repository, clock),
            clock,
            ids(),
            backgroundScope,
        )
        val draft = CollectionDraft(
            name = "New figure",
            category = "goods",
            status = CollectionEntryStatus.OWNED,
            releaseDate = "invalid hidden date",
            reservationStore = "Hidden store",
        )
        runCurrent()
        var newId = ""
        holder.save(draft) { newId = it }
        runCurrent()
        val added = assertNotNull(repository.getEntry(newId))
        assertNull(added.releaseDate)
        assertNull(added.reservationStore)

        holder.save(draft.copy(note = "New memo"), original.id) {}
        runCurrent()
        val updated = assertNotNull(repository.getEntry(original.id))
        assertEquals("New memo", updated.note)
        assertEquals(original.releaseDate, updated.releaseDate)
        assertEquals(original.reservationStore, updated.reservationStore)
    }

    @Test
    fun addingAnEntryClearsSearchOnlyAfterItIsSaved() = runTest {
        val repository = InMemoryCollectionRepository(emptyList())
        val holder = CollectionFeatureFixture(
            repository,
            MarkPreorderReceivedUseCase(repository, clock),
            clock,
            ids(),
            backgroundScope,
        )
        holder.selectSegment(CollectionSegment.RESERVED)
        holder.updateQuery("Previous search")
        holder.beginCreate()
        runCurrent()
        assertEquals("Previous search", holder.state.value.query)

        holder.save(CollectionDraft("New figure", "Figure", CollectionEntryStatus.OWNED)) {}
        runCurrent()
        assertEquals("", holder.state.value.query)
        assertEquals(CollectionSegment.OWNED, holder.state.value.segment)
    }

    @Test
    fun editingItemFromAllPreservesSegmentAndSearchOnReturn() = runTest {
        val original = entry()
        val repository = InMemoryCollectionRepository(listOf(original))
        val holder = CollectionFeatureFixture(
            repository,
            MarkPreorderReceivedUseCase(repository, clock),
            clock,
            ids(),
            backgroundScope,
        )
        holder.selectSegment(CollectionSegment.ALL)
        holder.updateQuery(original.name)
        runCurrent()

        val draft = CollectionDraft(
            original.name,
            original.category,
            CollectionEntryStatus.PLANNED_CLEANUP,
        )
        holder.save(draft, original.id) {}
        runCurrent()

        val saved = repository.getEntry(original.id)
        assertEquals(CollectionEntryStatus.PLANNED_CLEANUP, saved?.status)
        assertEquals(CollectionSegment.ALL, holder.state.value.segment)
        assertEquals(original.name, holder.state.value.query)
    }

    @Test
    fun receiptRefreshFailureBlocksStaleEditingAndRetriesOnlyRead() = runTest {
        val reserved = entry().copy(
            status = CollectionEntryStatus.RESERVED,
            releaseDate = "2026-10-08",
            reservationStore = "Store",
        )
        val backing = InMemoryCollectionRepository(listOf(reserved))
        var receipts = 0
        var readFails = true
        val repository = object : CollectionRepository by backing {
            override fun observeEntries(): Flow<List<CollectionEntry>> = flow {
                emit(backing.getEntries())
                awaitCancellation()
            }
            override suspend fun receiveReservation(
                id: String,
                receivedAt: String,
                receivedDate: String,
            ): goods.pocket.app.domain.collection.ReservationResult {
                receipts++
                return backing.receiveReservation(id, receivedAt, receivedDate)
            }
            override suspend fun getEntry(id: String): CollectionEntry? {
                if (readFails && receipts > 0) error("refresh unavailable")
                return backing.getEntry(id)
            }
        }
        val holder =
            CollectionFeatureFixture(
                repository,
                MarkPreorderReceivedUseCase(repository, clock),
                clock,
                ids(),
                backgroundScope,
            )
        runCurrent()
        holder.markReceived(reserved.id) {}
        runCurrent()
        assertFalse(holder.state.value.canEdit(reserved.id))
        holder.save(
            CollectionDraft(
                "Wrong stale edit",
                "goods",
                CollectionEntryStatus.RESERVED,
                reservationStore = "Store",
                releaseDate = "2026-10-08",
            ),
            reserved.id,
        ) {
        }
        runCurrent()
        assertEquals(CollectionEntryStatus.OWNED, backing.getEntry(reserved.id)?.status)
        readFails = false
        holder.retryReceiptRefresh()
        runCurrent()
        assertEquals(1, receipts)
        assertTrue(holder.state.value.canEdit(reserved.id))
        assertEquals(CollectionEntryStatus.OWNED, holder.state.value.entry(reserved.id)?.status)
        assertNotNull(holder.state.value.entry(reserved.id)?.reservation?.receivedAt)
        holder.save(
            CollectionDraft("Edited after receipt", "goods", CollectionEntryStatus.OWNED),
            reserved.id,
        ) {
        }
        runCurrent()
        assertEquals(CollectionEntryStatus.OWNED, backing.getEntry(reserved.id)?.status)
        assertNotNull(backing.getEntry(reserved.id)?.reservation?.receivedAt)
    }

    @Test
    fun laterEventEmissionWithSameTimestampOverridesPendingSavedDetail() = runTest {
        val events = FakeEvents()
        val original =
            Event(
                "event-one",
                "Original",
                goods.pocket.app.domain.event.EventType.RELEASE,
                "2026-10-08",
                relatedEntryId = "entry-one",
                createdAt = clock.currentTimestamp(),
                updatedAt = clock.currentTimestamp(),
            )
        events.events.value = listOf(original)
        val holder = EventFeatureFixture(events, clock, ids(), backgroundScope)
        runCurrent()
        holder.save(EventDraft("Saved", "2026-10-08"), original.id) {}
        runCurrent()
        val saved = checkNotNull(holder.state.value.event(original.id))
        events.events.value = listOf(saved.copy(relatedEntryId = null))
        runCurrent()
        assertEquals(null, holder.state.value.event(original.id)?.relatedEntryId)
    }

    private val clock = object : AppClock {
        override fun currentDate(): String = "2026-10-04"
        override fun currentTimestamp(): String = "2026-10-04T03:00:00Z"
    }
    private fun ids(): IdGenerator = object : IdGenerator {
        private var number = 0
        override fun generate(prefix: String): String = "$prefix-${++number}"
    }

    @Test
    fun failedCreateRetainsIdentityAndDraftUntilRetrySucceeds() = runTest {
        val backing = InMemoryCollectionRepository()
        val attempted = mutableListOf<CollectionEntry>()
        var fails = true
        val repository = object : CollectionRepository by backing {
            override suspend fun createEntry(entry: CollectionEntry) {
                attempted += entry
                if (fails) error("offline")
                backing.createEntry(entry)
            }
        }
        val holder =
            CollectionFeatureFixture(
                repository,
                MarkPreorderReceivedUseCase(repository, clock),
                clock,
                ids(),
                backgroundScope,
            )
        runCurrent()
        holder.beginCreate()
        var navigations = 0
        holder.save(CollectionDraft(name = "Figure", category = "goods")) { navigations++ }
        runCurrent()
        assertEquals(0, navigations)
        assertTrue(holder.state.value.command.hasFailure)
        fails = false
        holder.command.retry()
        runCurrent()
        assertEquals(attempted.first(), attempted.last())
        assertEquals(1, backing.getEntries().size)
        assertEquals(1, navigations)
    }

    @Test
    fun successfulSaveProvidesDetailBeforeObserverEmitsAndNeverReplaysWriteForReadFailure() =
        runTest {
            val backing = InMemoryCollectionRepository()
            var writes = 0
            val repository = object : CollectionRepository by backing {
                override fun observeEntries(): Flow<List<CollectionEntry>> = flow {
                    if (writes == 0) emit(emptyList())
                    error("read unavailable")
                }
                override suspend fun createEntry(entry: CollectionEntry) {
                    writes++
                    backing.createEntry(entry)
                }
            }
            val holder =
                CollectionFeatureFixture(
                    repository,
                    MarkPreorderReceivedUseCase(repository, clock),
                    clock,
                    ids(),
                    backgroundScope,
                )
            runCurrent()
            var savedId = ""
            holder.save(CollectionDraft(name = "Figure", category = "goods")) { savedId = it }
            runCurrent()
            assertTrue(holder.state.value.hasLoadFailure)
            assertEquals("Figure", holder.state.value.entry(savedId)?.name)
            holder.retryLoad()
            holder.command.retry()
            runCurrent()
            assertEquals(1, writes)
        }

    @Test
    fun staleReservationDoesNotNavigateAsSuccessfulReceipt() = runTest {
        val repository = InMemoryCollectionRepository()
        val holder =
            CollectionFeatureFixture(
                repository,
                MarkPreorderReceivedUseCase(repository, clock),
                clock,
                ids(),
                backgroundScope,
            )
        var navigations = 0
        holder.markReceived("missing") { navigations++ }
        runCurrent()
        assertEquals(0, navigations)
        assertFalse(holder.state.value.command.hasFailure)
    }

    @Test
    fun failedPreferencesReadCannotOverwriteStoredValuesWithDefaults() = runTest {
        val repository = FakeSettings()
        repository.failRead = true
        val holder = SettingsViewModel(repository, backgroundScope)
        runCurrent()
        holder.updateLanguage("en")
        runCurrent()
        assertTrue(holder.state.value.hasLoadFailure)
        assertEquals(0, repository.writes)
        repository.failRead = false
        holder.retryLoad()
        runCurrent()
        holder.updateLanguage("en")
        runCurrent()
        assertEquals("USD", repository.preferences.value.currencyCode)
        assertEquals("en", repository.preferences.value.languageCode)
    }

    @Test
    fun eventWritesDoNotRestartCollectionObservationAndClosingSessionStopsUpdates() = runTest {
        val backing = InMemoryCollectionRepository()
        var collections = 0
        val repository = object : CollectionRepository by backing {
            override fun observeEntries(): Flow<List<CollectionEntry>> {
                collections++
                return backing.observeEntries()
            }
        }
        val events = FakeEvents()
        val session = FeatureViewModelFixtureFactory(
            repository,
            events,
            FakeSettings(),
            clock,
            ids(),
            MarkPreorderReceivedUseCase(repository, clock),
            GetDashboardSummaryUseCase(),
            GetRecentActivitiesUseCase(),
            tutorial = goods.pocket.app.testing.CompletedTutorialRepository,
            notificationPreferences = goods.pocket.app.testing.TestNotificationPreferences(),
            notificationGateway = goods.pocket.app.testing.TestNotificationGateway(),
        ).create(backgroundScope)
        runCurrent()
        val before = collections
        session.saveEvent(EventDraft("Release", "2026-10-08")) {}
        runCurrent()
        assertEquals(before, collections)
        assertEquals(1, session.events.state.value.events.size)
        assertEquals(1, session.home.state.value.upcomingEvents.size)
        session.close()
        backing.createEntry(entry())
        runCurrent()
        assertTrue(session.collection.state.value.entries.isEmpty())
    }

    @Test
    fun legacyInvalidDateRemainsEditableButIsExcludedFromUpcomingLists() = runTest {
        val entries = InMemoryCollectionRepository()
        val events = FakeEvents()
        val session = FeatureViewModelFixtureFactory(
            entries,
            events,
            FakeSettings(),
            clock,
            ids(),
            MarkPreorderReceivedUseCase(entries, clock),
            GetDashboardSummaryUseCase(),
            GetRecentActivitiesUseCase(),
            tutorial = goods.pocket.app.testing.CompletedTutorialRepository,
            notificationPreferences = goods.pocket.app.testing.TestNotificationPreferences(),
            notificationGateway = goods.pocket.app.testing.TestNotificationGateway(),
        ).create(backgroundScope)
        val legacy =
            Event(
                "legacy",
                "Release",
                EventType.RELEASE,
                "not-a-date",
                createdAt = "",
                updatedAt = "",
            )
        events.events.value = listOf(legacy)
        runCurrent()

        assertEquals(legacy, session.events.state.value.event(legacy.id))
        assertTrue(session.home.state.value.upcomingEvents.isEmpty())
        assertEquals(0, session.my.state.value.profile.upcomingEventCount)

        session.saveEvent(EventDraft(legacy.title, clock.currentDate()), legacy.id) {}
        runCurrent()
        assertEquals(legacy.id, session.home.state.value.upcomingEvents.single().id)
        assertEquals(1, session.my.state.value.profile.upcomingEventCount)
        session.close()
    }

    @Test
    fun creatingAnEventOpensAllTypesWhileEditingPreservesTheFilter() = runTest {
        val holder = EventFeatureFixture(FakeEvents(), clock, ids(), backgroundScope)
        holder.updateType(EventType.RELEASE)
        holder.beginCreate()
        runCurrent()
        assertEquals(EventType.RELEASE, holder.state.value.selectedType)

        val draft = EventDraft("Delivery", "2026-10-08", EventType.DELIVERY)
        var savedId = ""
        holder.save(draft) { savedId = it }
        runCurrent()
        assertEquals(null, holder.state.value.selectedType)
        assertEquals(EventType.DELIVERY, holder.state.value.event(savedId)?.eventType)

        holder.updateType(EventType.DELIVERY)
        holder.save(draft.copy(title = "Updated"), savedId) {}
        runCurrent()
        assertEquals(EventType.DELIVERY, holder.state.value.selectedType)
    }

    @Test
    fun delayedObservationKeepsTheCommittedEventInBothListAndDetail() = runTest {
        val backing = FakeEvents()
        var subscriptions = 0
        val events = object : EventRepository by backing {
            override fun observeEvents(): Flow<List<Event>> = flow {
                if (++subscriptions == 1) emit(backing.getEvents())
                awaitCancellation()
            }
        }
        val holder = EventFeatureFixture(events, clock, ids(), backgroundScope)
        runCurrent()
        var id = ""
        holder.save(EventDraft("Release", "2026-10-08")) { id = it }
        runCurrent()
        val saved = backing.getEvents().single()
        assertEquals(saved, holder.state.value.event(id))
        assertEquals(listOf(saved), holder.state.value.events)
    }

    private fun entry() = CollectionEntry(
        "one",
        "Figure",
        "goods",
        CollectionEntryStatus.OWNED,
        createdAt = clock.currentTimestamp(),
        updatedAt = clock.currentTimestamp(),
    )
}

private class FakeEvents : EventRepository {
    val events = MutableStateFlow<List<Event>>(emptyList())
    override fun observeEvents(): Flow<List<Event>> = events
    override suspend fun getEvents(): List<Event> = events.value
    override suspend fun createEvent(event: Event): Event? {
        val stored = events.value.firstOrNull { it.id == event.id }
        if (stored != null) return stored.takeIf { it.matchesCreation(event) }
        storeEvent(event)
        return event
    }

    private fun storeEvent(event: Event) {
        events.value = events.value.filterNot { it.id == event.id } + event
    }
    override suspend fun updateEventDetails(event: Event): Event? {
        val existing = events.value.firstOrNull { it.id == event.id } ?: return null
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
        events.value =
            events.value.filterNot { it.id == id }
    }
}

private class FakeSettings : SettingsRepository {
    val preferences = MutableStateFlow(AppPreference(currencyCode = "USD"))
    var failRead = false
    var writes = 0
    override fun observePreferences(): Flow<AppPreference> = if (failRead) {
        flow {
            error("read unavailable")
        }
    } else {
        preferences
    }
    override suspend fun getAppPreferences(): AppPreference = preferences.value
    override suspend fun updateAppPreferences(preferences: AppPreference) {
        writes++
        this.preferences.value =
            preferences
    }
}
