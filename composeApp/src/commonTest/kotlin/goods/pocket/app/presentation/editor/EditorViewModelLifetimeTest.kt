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
    fun closingCollectionEditorCancelsSuspendedWriteWithoutSuccessCallback() = runTest {
        var canceled = false
        var completed = false
        val backing = InMemoryCollectionRepository()
        val repository = object : CollectionRepository by backing {
            override suspend fun saveEntry(entry: CollectionEntry) {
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
            override suspend fun saveEvent(event: Event) {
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
        backing.saveEvent(event("visible"))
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
            override suspend fun saveEntry(entry: CollectionEntry) {
                attemptedIds += entry.id
                if (attemptedIds.size < 3) error("Unavailable")
                backing.saveEntry(entry)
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
        override suspend fun saveEvent(event: Event) {
            events.value = events.value.filterNot { it.id == event.id } + event
        }
        override suspend fun updateEventDetails(event: Event): Event? {
            if (events.value.none { it.id == event.id }) return null
            saveEvent(event)
            return event
        }
        override suspend fun deleteEvent(id: String) {
            events.value = events.value.filterNot { it.id == id }
        }
    }
}
