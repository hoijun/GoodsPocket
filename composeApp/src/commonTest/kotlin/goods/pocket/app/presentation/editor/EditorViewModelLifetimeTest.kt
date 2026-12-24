@file:OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)

package goods.pocket.app.presentation.editor

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import goods.pocket.app.data.InMemoryCollectionRepository
import goods.pocket.app.domain.collection.CollectionEntry
import goods.pocket.app.domain.collection.CollectionRepository
import goods.pocket.app.domain.event.Event
import goods.pocket.app.domain.event.EventRepository
import goods.pocket.app.domain.event.EventType
import goods.pocket.app.domain.service.AppClock
import goods.pocket.app.domain.service.IdGenerator
import goods.pocket.app.presentation.collection.editor.CollectionDraft
import goods.pocket.app.presentation.collection.editor.CollectionEditorViewModel
import goods.pocket.app.presentation.events.EventsViewModel
import goods.pocket.app.presentation.events.editor.EventDraft
import goods.pocket.app.presentation.events.editor.EventEditorViewModel
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest

class EditorViewModelLifetimeTest {
    @Test
    fun editingDeletedCollectionEntryNeverFallsBackToCreatingIt() = runTest {
        val repository = InMemoryCollectionRepository()
        val editor = CollectionEditorViewModel(
            repository,
            clock,
            ids(),
            MutableStateFlow("KRW"),
            backgroundScope,
        )
        val draft = CollectionDraft("First", "Goods")
        editor.save(draft) {}
        runCurrent()
        val original = repository.getEntries().single()
        repository.deleteEntry(original.id)
        var completed = false
        editor.save(draft.copy(name = "Edited"), original) { completed = true }
        runCurrent()
        assertTrue(editor.state.value.hasFailure)
        editor.command.retry()
        runCurrent()
        assertTrue(editor.state.value.hasFailure)
        assertFalse(completed)
        assertTrue(repository.getAllEntries().isEmpty())
    }

    @Test
    fun closingCollectionEditorCancelsSuspendedWriteWithoutSuccessCallback() = runTest {
        var canceled = false
        var completed = false
        val backing = InMemoryCollectionRepository()
        val repository = object : CollectionRepository by backing {
            override suspend fun createEntryFromDraft(entry: CollectionEntry): CollectionEntry? {
                try {
                    awaitCancellation()
                } finally {
                    canceled = true
                }
            }
        }
        val store = ViewModelStore()
        val scope = CoroutineScope(SupervisorJob() + StandardTestDispatcher(testScheduler))
        val editor = own(store) {
            CollectionEditorViewModel(repository, clock, ids(), MutableStateFlow("KRW"), scope)
        }
        editor.save(CollectionDraft("Figure", "Goods")) { completed = true }
        runCurrent()
        assertTrue(editor.state.value.isRunning)

        store.clear()
        runCurrent()

        assertTrue(canceled)
        assertTrue(checkNotNull(scope.coroutineContext[Job]).isCancelled)
        assertFalse(completed)
        assertEquals(emptyList(), backing.getAllEntries())
    }

    @Test
    fun closingEventEditorCancelsWriteWhileRetainedEventTabKeepsObserving() = runTest {
        var canceled = false
        var completed = false
        val backing = MemoryEvents()
        val repository = object : EventRepository by backing {
            override suspend fun createEventFromDraft(event: Event): Event? {
                try {
                    awaitCancellation()
                } finally {
                    canceled = true
                }
            }
        }
        val tab = EventsViewModel(backing, clock, backgroundScope)
        val store = ViewModelStore()
        val scope = CoroutineScope(SupervisorJob() + StandardTestDispatcher(testScheduler))
        val editor = own(store) { EventEditorViewModel(repository, clock, ids(), scope) }
        editor.save(EventDraft("Release", "2030-01-02")) { _, _ -> completed = true }
        runCurrent()

        store.clear()
        runCurrent()
        backing.createEvent(event("visible"))
        runCurrent()

        assertTrue(canceled)
        assertFalse(completed)
        assertEquals("visible", tab.state.value.events.single().id)
        assertTrue(checkNotNull(backgroundScope.coroutineContext[Job]).isActive)
    }

    @Test
    fun collectionRetryAndEditedResubmissionKeepTheDraftIdentity() = runTest {
        val backing = InMemoryCollectionRepository()
        val attemptedIds = mutableListOf<String>()
        val repository = object : CollectionRepository by backing {
            override suspend fun getEntry(id: String): CollectionEntry? =
                error("Creating an entry must not require a separate read")

            override suspend fun createEntryFromDraft(entry: CollectionEntry): CollectionEntry? {
                attemptedIds += entry.id
                if (attemptedIds.size < 3) error("Unavailable")
                return backing.createEntryFromDraft(entry)
            }
        }
        val editor = CollectionEditorViewModel(
            repository,
            clock,
            ids(),
            MutableStateFlow("KRW"),
            backgroundScope,
        )
        editor.save(CollectionDraft("First", "Goods")) {}
        runCurrent()
        editor.command.retry()
        runCurrent()
        editor.save(CollectionDraft("Edited", "Goods")) {}
        runCurrent()

        assertEquals(3, attemptedIds.size)
        assertEquals(1, attemptedIds.distinct().size)
        assertEquals("Edited", backing.getAllEntries().single().name)
    }

    @Test
    fun restoredCollectionNeedsConfirmationBeforeSavingDifferentDetailsUnderANewId() = runTest {
        val backing = InMemoryCollectionRepository()
        val originalDraft = CollectionDraft("Original", "Goods")
        val originalEditor = CollectionEditorViewModel(
            backing,
            clock,
            ids(),
            MutableStateFlow("KRW"),
            backgroundScope,
            restoredCreationId = "checkpoint",
        )
        originalEditor.save(originalDraft) {}
        runCurrent()
        val original = backing.getAllEntries().single().copy(updatedAt = "2030-01-02T00:00:00Z")
        backing.updateEntry(original)
        val attempts = mutableListOf<String>()
        val repository = object : CollectionRepository by backing {
            override suspend fun getEntry(id: String): CollectionEntry? =
                error("Creating an entry must not require a separate read")

            override suspend fun createEntryFromDraft(entry: CollectionEntry): CollectionEntry? {
                if (entry.id != original.id) {
                    attempts += entry.id
                    if (attempts.size == 1) error("Unavailable")
                }
                return backing.createEntryFromDraft(entry)
            }
        }
        val editor = CollectionEditorViewModel(
            repository,
            clock,
            ids(),
            MutableStateFlow("KRW"),
            backgroundScope,
            restoredCreationId = original.id,
        )
        val completed = mutableListOf<CollectionEntry>()
        editor.save(originalDraft) { completed += it }
        runCurrent()
        assertEquals(listOf(original), completed)
        assertTrue(attempts.isEmpty())

        val changed = originalDraft.copy(name = "Changed")
        editor.save(changed) { completed += it }
        runCurrent()
        assertEquals("Changed", editor.creationConflict.value?.name)
        assertFalse(editor.state.value.hasFailure)
        editor.dismissCreationConflict()
        editor.saveAsNew { completed += it }
        runCurrent()
        assertEquals(listOf(original), completed)
        assertEquals(listOf(original), backing.getAllEntries())
        assertTrue(attempts.isEmpty())

        editor.save(changed) { completed += it }
        runCurrent()
        editor.saveAsNew { completed += it }
        runCurrent()
        val replacementId = editor.creationId
        assertTrue(replacementId != original.id)
        assertTrue(editor.state.value.hasFailure)
        editor.command.retry()
        runCurrent()
        assertEquals(listOf(replacementId, replacementId), attempts)
        assertEquals(original, backing.getEntry(original.id))
        assertEquals("Changed", backing.getEntry(replacementId)?.name)
        assertEquals(2, backing.getAllEntries().size)
        assertEquals(listOf(original.id, replacementId), completed.map { it.id })
    }

    @Test
    fun restoredEventPreservesTheOriginalAndRetriesOnlyTheConfirmedNewId() = runTest {
        val backing = MemoryEvents()
        val original = event("checkpoint").copy(memo = "Original memo")
        backing.createEvent(original)
        val attempts = mutableListOf<String>()
        val repository = object : EventRepository by backing {
            override suspend fun createEventFromDraft(event: Event): Event? {
                if (event.id != original.id) {
                    attempts += event.id
                    if (attempts.size == 1) error("Unavailable")
                }
                return backing.createEvent(event)
            }
        }
        val generator = ids()
        fun editor(id: String) = EventEditorViewModel(
            repository,
            clock,
            generator,
            backgroundScope,
            restoredCreationId = id,
        )
        val restored = editor(original.id)
        val draft = EventDraft.fromEvent(original).copy(memo = "Older draft")
        val completed = mutableListOf<String>()
        val onSuccess: (String, Event?) -> Unit = { id, _ -> completed += id }
        restored.save(draft, onSuccess = onSuccess)
        runCurrent()
        assertEquals(draft.memo, restored.creationConflict.value?.memo)
        restored.dismissCreationConflict()
        restored.saveAsNew(onSuccess)
        runCurrent()
        assertTrue(completed.isEmpty())
        assertTrue(attempts.isEmpty())
        assertEquals(listOf(original), backing.getEvents())

        restored.save(draft, onSuccess = onSuccess)
        runCurrent()
        restored.saveAsNew(onSuccess)
        runCurrent()
        val replacementId = restored.creationId
        assertTrue(replacementId != original.id)
        assertTrue(restored.state.value.hasFailure)
        restored.command.retry()
        runCurrent()
        assertEquals(listOf(replacementId, replacementId), attempts)
        assertEquals(listOf(replacementId), completed)

        editor(replacementId).save(draft, onSuccess = onSuccess)
        runCurrent()
        assertEquals(listOf(replacementId, replacementId), completed)
        assertEquals(
            listOf(original, original.copy(id = replacementId, memo = draft.memo)),
            backing.getEvents(),
        )
    }

    @Test
    fun restoredCreationIdentityAndDeletedEventEditNeverCreateDuplicates() = runTest {
        val repository = MemoryEvents()
        val editor = EventEditorViewModel(
            repository,
            clock,
            ids(),
            backgroundScope,
            restoredCreationId = "restored-event",
        )
        editor.save(EventDraft("New", "2030-01-02")) { _, _ -> }
        runCurrent()
        assertEquals("restored-event", repository.getEvents().single().id)

        val original = repository.getEvents().single()
        repository.deleteEvent(original.id)
        var completedId: String? = null
        var completedEvent: Event? = original
        editor.save(EventDraft.fromEvent(original).copy(title = "Edited"), original) { id, saved ->
            completedId = id
            completedEvent = saved
        }
        runCurrent()
        assertEquals(original.id, completedId)
        assertEquals(null, completedEvent)
        assertEquals(emptyList(), repository.getEvents())
    }

    private inline fun <reified T : ViewModel> own(
        store: ViewModelStore,
        crossinline create: () -> T,
    ): T = ViewModelProvider.create(store, viewModelFactory { initializer { create() } })[T::class]

    private fun ids() = object : IdGenerator {
        private var sequence = 0
        override fun generate(prefix: String): String = "$prefix-${++sequence}"
    }

    private val clock = object : AppClock {
        override fun currentDate(): String = "2030-01-01"
        override fun currentTimestamp(): String = "2030-01-01T00:00:00Z"
    }

    private fun event(id: String) = Event(
        id = id,
        title = "Event",
        targetDate = "2030-01-02",
        eventType = EventType.RELEASE,
        createdAt = clock.currentTimestamp(),
        updatedAt = clock.currentTimestamp(),
    )

    private class MemoryEvents : EventRepository {
        private val events = MutableStateFlow<List<Event>>(emptyList())
        override fun observeEvents() = events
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
            if (events.value.none { it.id == event.id }) return null
            storeEvent(event)
            return event
        }
        override suspend fun deleteEvent(id: String) {
            events.value = events.value.filterNot { it.id == id }
        }
    }
}
