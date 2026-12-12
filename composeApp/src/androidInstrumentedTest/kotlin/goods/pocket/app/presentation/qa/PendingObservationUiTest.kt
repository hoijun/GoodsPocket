package goods.pocket.app.presentation.qa

import android.content.Context
import androidx.activity.ComponentActivity
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTextReplacement
import androidx.test.ext.junit.runners.AndroidJUnit4
import app.cash.sqldelight.driver.android.AndroidSqliteDriver
import goods.pocket.app.data.local.CollectionLocalDataSource
import goods.pocket.app.data.local.EventLocalDataSource
import goods.pocket.app.data.local.GoodsPocketStore
import goods.pocket.app.data.repository.SqlCollectionRepository
import goods.pocket.app.data.repository.SqlEventRepository
import goods.pocket.app.db.GoodsPocketDatabase
import goods.pocket.app.domain.collection.CollectionEntry
import goods.pocket.app.domain.collection.CollectionEntryStatus
import goods.pocket.app.domain.collection.CollectionRepository
import goods.pocket.app.domain.collection.MarkPreorderReceivedUseCase
import goods.pocket.app.domain.collection.ReservationDetails
import goods.pocket.app.domain.collection.ReservationResult
import goods.pocket.app.domain.event.Event
import goods.pocket.app.domain.event.EventRepository
import goods.pocket.app.domain.event.EventType
import goods.pocket.app.domain.service.AppClock
import goods.pocket.app.domain.service.IdGenerator
import goods.pocket.app.presentation.collection.CollectionViewModel
import goods.pocket.app.presentation.collection.detail.CollectionEntryDetailSheet
import goods.pocket.app.presentation.collection.editor.CollectionDraft
import goods.pocket.app.presentation.collection.editor.CollectionEditorViewModel
import goods.pocket.app.presentation.collection.editor.collectionEditorDraft
import goods.pocket.app.presentation.designsystem.GoodsPocketTheme
import goods.pocket.app.presentation.events.EventsViewModel
import goods.pocket.app.presentation.events.detail.EventDetailSheet
import goods.pocket.app.presentation.events.editor.EventDraft
import goods.pocket.app.presentation.events.editor.EventEditorSheet
import goods.pocket.app.presentation.events.editor.EventEditorViewModel
import goods.pocket.app.presentation.i18n.ProvideLocalizedResources
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.runBlocking
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class PendingObservationUiTest {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    @Test
    fun receivedDetailStaysOwnedAfterOlderSnapshotAndReadFailure() {
        withFixture { fixture ->
            compose.setContent {
                QaTheme { ReceivedDetail(fixture) }
            }
            compose.waitUntil(10_000) { fixture.collection.state.value.hasLoaded }
            compose.onNodeWithText("Mark as Received").assertIsDisplayed()
            compose.runOnIdle {
                fixture.collectionGate.arm()
                fixture.saveCollection(
                    collectionEditorDraft(fixture.otherEntry).copy(note = "Queue older snapshot"),
                    fixture.otherEntry.id,
                ) {}
            }
            compose.waitUntil(10_000) { fixture.collectionGate.captured.isCompleted }
            val captured = runBlocking { fixture.collectionGate.captured.await() }
            assertEquals(
                CollectionEntryStatus.RESERVED,
                captured.single { it.id == fixture.reserved.id }.status,
            )
            compose.runOnIdle { fixture.collectionGate.failFreshReads.set(true) }

            compose.onNodeWithText("Mark as Received").performClick()

            compose.waitUntil(10_000) {
                fixture.collection.state.value.entry(fixture.reserved.id)?.status ==
                    CollectionEntryStatus.OWNED &&
                    fixture.collection.state.value.receiptPendingId == null
            }
            compose.runOnIdle { fixture.collectionGate.release.complete(Unit) }
            compose.waitUntil(10_000) { fixture.collection.state.value.hasLoadFailure }
            compose.onNodeWithText("Mark as Received").assertDoesNotExist()
            compose.onNodeWithText("Cancel Preorder").assertDoesNotExist()
            compose.onNode(hasText("Owned") and hasAnyAncestor(isDialog())).assertIsDisplayed()
            val stored = assertNotNull(
                runBlocking { fixture.storedEntries.getEntry(fixture.reserved.id) },
            )
            assertEquals(CollectionEntryStatus.OWNED, stored.status)
            assertEquals(12000L, stored.reservation?.totalPrice)
            assertEquals(1, fixture.receiptWrites.get())
            assertEquals(1, fixture.collectionWrites.get())
        }
    }

    @Test
    fun secondEventEditPreservesSavedTitleAfterOlderSnapshotAndReadFailure() {
        withFixture { fixture ->
            compose.setContent {
                QaTheme { EditableEventDetail(fixture) }
            }
            compose.waitUntil(10_000) { fixture.events.state.value.hasLoaded }
            compose.onNodeWithText("Edit").assertIsDisplayed()
            compose.runOnIdle {
                fixture.eventGate.arm()
                fixture.saveEvent(
                    EventDraft("Other event changed", fixture.otherEvent.targetDate),
                    fixture.otherEvent.id,
                ) {}
            }
            compose.waitUntil(10_000) { fixture.eventGate.captured.isCompleted }
            val captured = runBlocking { fixture.eventGate.captured.await() }
            assertEquals(
                "Original event title",
                captured.single { it.id == fixture.event.id }.title,
            )
            compose.runOnIdle { fixture.eventGate.failFreshReads.set(true) }
            compose.onNodeWithText("Edit").performClick()
            compose.onNodeWithContentDescription("Title")
                .performTextReplacement("Saved event title")

            saveEventChanges()

            compose.waitUntil(10_000) {
                fixture.events.state.value.event(fixture.event.id)?.title == "Saved event title" &&
                    !fixture.eventEditor.command.state.value.isRunning
            }
            compose.onNode(
                hasText("Saved event title") and hasAnyAncestor(isDialog()),
            ).assertIsDisplayed()
            compose.runOnIdle { fixture.eventGate.release.complete(Unit) }
            compose.waitUntil(10_000) { fixture.events.state.value.hasLoadFailure }
            compose.onNodeWithText("Edit").performClick()
            compose.onNodeWithContentDescription("Title").assertTextEquals("Saved event title")
            compose.onNodeWithContentDescription("Scheduled Date")
                .performTextReplacement("2028-03-01")
            saveEventChanges()
            compose.waitUntil(10_000) {
                fixture.events.state.value.event(fixture.event.id)?.targetDate == "2028-03-01" &&
                    !fixture.eventEditor.command.state.value.isRunning
            }
            val stored = runBlocking {
                fixture.storedEvents.getEvents().single { it.id == fixture.event.id }
            }
            assertEquals("Saved event title", stored.title)
            assertEquals("2028-03-01", stored.targetDate)
            assertEquals("Preserved event memo", stored.memo)
            assertEquals(3, fixture.eventWrites.get())
        }
    }

    private fun saveEventChanges() {
        // The IME can move the footer between pointer down and up during this read-failure test.
        compose.onNodeWithText("Save Changes")
            .assertIsDisplayed()
            .assertIsEnabled()
            .performSemanticsAction(SemanticsActions.OnClick)
    }

    private fun withFixture(verify: (PendingObservationFixture) -> Unit) {
        check(compose.activity.packageName == "goods.pocket.app.qa")
        val fixture = PendingObservationFixture(compose.activity)
        try {
            verify(fixture)
        } finally {
            fixture.close()
        }
    }
}

@Composable
private fun QaTheme(content: @Composable () -> Unit) {
    GoodsPocketTheme {
        ProvideLocalizedResources("en", "KRW", "yyyy-MM-dd", content)
    }
}

@Composable
private fun ReceivedDetail(fixture: PendingObservationFixture) {
    val state by fixture.collection.state.collectAsState()
    state.entry(fixture.reserved.id)?.let { entry ->
        CollectionEntryDetailSheet(
            entry = entry,
            commandState = if (state.receiptPendingId == entry.id) {
                state.receiptRefresh
            } else {
                state.command
            },
            actionsEnabled = state.canEdit(entry.id),
            receiptEnabled = state.receiptPendingId == null,
            onDismiss = {},
            onEdit = {},
            onDelete = {},
            onMarkReceived = if (entry.status == CollectionEntryStatus.RESERVED) {
                { fixture.collection.markReceived(entry.id) {} }
            } else {
                null
            },
        )
    }
}

@Composable
private fun EditableEventDetail(fixture: PendingObservationFixture) {
    val state by fixture.events.state.collectAsState()
    val editorState by fixture.eventEditor.state.collectAsState()
    var isEditing by remember { mutableStateOf(false) }
    state.event(fixture.event.id)?.let { event ->
        if (isEditing) {
            EventEditorSheet(
                event = event,
                commandState = editorState,
                onDismiss = { isEditing = false },
                onSave = { draft ->
                    fixture.saveEvent(draft, event.id) { isEditing = false }
                },
            )
        } else {
            EventDetailSheet(
                event = event,
                onDismiss = {},
                onEdit = { isEditing = true },
                onDelete = {},
            )
        }
    }
}

/** One global capture survives resubscription; new reads can fail without replaying a write. */
private class PendingSnapshotGate<T> {
    private val armed = AtomicBoolean(false)
    val failFreshReads = AtomicBoolean(false)
    val captured = CompletableDeferred<List<T>>()
    val release = CompletableDeferred<Unit>()

    fun arm() {
        check(!captured.isCompleted)
        check(armed.compareAndSet(false, true))
    }

    fun observe(source: Flow<List<T>>): Flow<List<T>> = flow {
        if (failFreshReads.get()) error("Injected post-write observation failure")
        source.collect { snapshot ->
            if (armed.compareAndSet(true, false)) {
                captured.complete(snapshot)
                release.await()
                emit(snapshot)
                error("Injected failure after pre-write snapshot delivery")
            }
            emit(snapshot)
        }
    }
}

/** Only an unnamed, per-test database is opened; no application session or user data is used. */
private class PendingObservationFixture(context: Context) {
    private val driver = AndroidSqliteDriver(GoodsPocketDatabase.Schema, context, name = null)
    private val store = GoodsPocketStore({ driver }, Dispatchers.IO)
    val storedEntries = SqlCollectionRepository(CollectionLocalDataSource(store), Dispatchers.IO)
    val storedEvents = SqlEventRepository(EventLocalDataSource(store), Dispatchers.IO)
    val collectionGate = PendingSnapshotGate<CollectionEntry>()
    val eventGate = PendingSnapshotGate<Event>()
    val collectionWrites = AtomicInteger()
    val receiptWrites = AtomicInteger()
    val eventWrites = AtomicInteger()
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val clock = object : AppClock {
        override fun currentDate() = "2028-02-20"
        override fun currentTimestamp() = "2028-02-20T09:00:00Z"
    }
    private val ids = object : IdGenerator {
        override fun generate(prefix: String): String = error("Editing retains its ID")
    }
    val reserved = entry("reserved").copy(
        status = CollectionEntryStatus.RESERVED,
        releaseDate = "2028-02-29",
        reservationStore = "QA reservation store",
        reservation = ReservationDetails(orderDate = "2028-02-01", totalPrice = 12000),
    )
    val otherEntry = entry("other")
    val event = event("target", "Original event title").copy(memo = "Preserved event memo")
    val otherEvent = event("other", "Other event")
    val collection: CollectionViewModel
    val events: EventsViewModel
    val collectionEditor: CollectionEditorViewModel
    val eventEditor: EventEditorViewModel

    init {
        runBlocking {
            storedEntries.createEntry(reserved)
            storedEntries.createEntry(otherEntry)
            storedEvents.createEvent(event)
            storedEvents.createEvent(otherEvent)
        }
        val entries = object : CollectionRepository by storedEntries {
            override fun observeEntries() = collectionGate.observe(storedEntries.observeEntries())

            override suspend fun updateEntry(entry: CollectionEntry) {
                collectionWrites.incrementAndGet()
                storedEntries.updateEntry(entry)
            }

            override suspend fun receiveReservation(
                id: String,
                receivedAt: String,
                receivedDate: String,
            ): ReservationResult {
                receiptWrites.incrementAndGet()
                return storedEntries.receiveReservation(id, receivedAt, receivedDate)
            }
        }
        val eventRepository = object : EventRepository by storedEvents {
            override fun observeEvents() = eventGate.observe(storedEvents.observeEvents())

            override suspend fun updateEventDetails(event: Event): Event? {
                eventWrites.incrementAndGet()
                return storedEvents.updateEventDetails(event)
            }
        }
        collection = CollectionViewModel(
            entries,
            MarkPreorderReceivedUseCase(entries, clock),
            clock,
            scope,
        )
        events = EventsViewModel(eventRepository, clock, scope)
        collectionEditor =
            CollectionEditorViewModel(entries, clock, ids, MutableStateFlow("KRW"), scope)
        eventEditor = EventEditorViewModel(eventRepository, clock, ids, scope)
    }

    fun saveCollection(draft: CollectionDraft, entryId: String, onSuccess: (String) -> Unit) {
        collectionEditor.save(draft, checkNotNull(collection.state.value.entry(entryId))) { saved ->
            collection.acceptSaved(saved)
            onSuccess(saved.id)
        }
    }

    fun saveEvent(draft: EventDraft, eventId: String, onSuccess: (String) -> Unit) {
        eventEditor.save(draft, checkNotNull(events.state.value.event(eventId))) { id, saved ->
            events.acceptSaved(id, saved)
            onSuccess(id)
        }
    }

    private fun entry(id: String) = CollectionEntry(
        id = "qa-pending-$id",
        name = "QA $id",
        category = "goods",
        status = CollectionEntryStatus.OWNED,
        createdAt = clock.currentTimestamp(),
        updatedAt = clock.currentTimestamp(),
    )

    private fun event(id: String, title: String) = Event(
        id = "qa-pending-event-$id",
        title = title,
        targetDate = "2028-02-29",
        eventType = EventType.RELEASE,
        createdAt = clock.currentTimestamp(),
        updatedAt = clock.currentTimestamp(),
    )

    fun close() {
        scope.cancel()
        runBlocking { store.close().await() }
    }
}
