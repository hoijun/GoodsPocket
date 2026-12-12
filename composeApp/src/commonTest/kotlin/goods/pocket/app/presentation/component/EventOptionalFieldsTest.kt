@file:OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)

package goods.pocket.app.presentation.component

import androidx.compose.runtime.saveable.SaverScope
import goods.pocket.app.domain.event.Event
import goods.pocket.app.domain.event.EventRepository
import goods.pocket.app.domain.event.EventType
import goods.pocket.app.domain.service.AppClock
import goods.pocket.app.domain.service.IdGenerator
import goods.pocket.app.presentation.events.editor.EventDraft
import goods.pocket.app.presentation.events.editor.EventDraftSaver
import goods.pocket.app.testing.EventFeatureFixture
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest

class EventOptionalFieldsTest {
    @Test
    fun draftRestoresAllOptionalFieldsAndKeepsIncompleteInput() {
        val original = Event(
            "event", "Visit", EventType.OFFLINE_EVENT, "2026-12-10",
            relatedEntryId = "goods", locationOrStore = "Hall", memo = "Line one\nLine two",
            createdAt = "created", updatedAt = "updated",
        )
        val draft = EventDraft.fromEvent(original).copy(targetDate = "2026-")
        val saved = with(EventDraftSaver) { SaverScope { it is String }.save(draft) }
        assertEquals(draft, EventDraftSaver.restore(assertNotNull(saved)))
        assertEquals(original.locationOrStore, draft.locationOrStore)
        assertEquals(original.memo, draft.memo)
        assertEquals(original.relatedEntryId, draft.relatedEntryId)
    }

    @Test
    fun olderSavedDraftDefaultsOptionalFieldsToEmpty() {
        val restored =
            assertNotNull(EventDraftSaver.restore(listOf("Visit", "2026-12-10", "RELEASE")))
        assertEquals("", restored.locationOrStore)
        assertEquals("", restored.memo)
        assertNull(restored.relatedEntryId)
    }

    @Test
    fun failedCreateRetriesOptionalFieldsWithTheSameIdAndEditingCanClearThem() = runTest {
        val repository = EventOptionalFieldsRepository()
        val clock = object : AppClock {
            override fun currentDate(): String = "2026-12-01"
            override fun currentTimestamp(): String = "2026-12-01T00:00:00Z"
        }
        val ids = object : IdGenerator {
            var count = 0
            override fun generate(prefix: String): String = "$prefix-${++count}"
        }
        val holder = EventFeatureFixture(repository, clock, ids, backgroundScope)
        runCurrent()
        val draft = EventDraft(
            "Visit",
            "2026-12-10",
            EventType.OFFLINE_EVENT,
            locationOrStore = " Hall ",
            memo = " Memo ",
            relatedEntryId = "goods",
        )
        repository.fail = true
        holder.save(draft) {}
        runCurrent()
        assertTrue(holder.command.state.value.hasFailure)
        repository.fail = false
        var savedId = ""
        holder.save(draft) { savedId = it }
        runCurrent()
        val saved = assertNotNull(holder.state.value.event(savedId))
        assertEquals("Hall", saved.locationOrStore)
        assertEquals("Memo", saved.memo)
        assertEquals("goods", saved.relatedEntryId)
        assertEquals(repository.attempts.first(), repository.attempts.last())
        holder.save(draft.copy(locationOrStore = " ", memo = "", relatedEntryId = null), savedId) {}
        runCurrent()
        val cleared = assertNotNull(holder.state.value.event(savedId))
        assertNull(cleared.locationOrStore)
        assertNull(cleared.memo)
        assertNull(cleared.relatedEntryId)
        assertEquals(saved.createdAt, cleared.createdAt)
    }
}

private class EventOptionalFieldsRepository : EventRepository {
    private val events = MutableStateFlow<List<Event>>(emptyList())
    val attempts = mutableListOf<Event>()
    var fail = false
    override fun observeEvents(): Flow<List<Event>> = events
    override suspend fun getEvents(): List<Event> = events.value
    override suspend fun createEvent(event: Event): Event? {
        val stored = events.value.firstOrNull { it.id == event.id }
        if (stored != null) return stored.takeIf { it.matchesCreation(event) }
        storeEvent(event)
        return event
    }

    private fun storeEvent(event: Event) {
        attempts += event
        if (fail) error("Write unavailable")
        events.value = events.value.filterNot { it.id == event.id } + event
    }
    override suspend fun updateEventDetails(event: Event): Event? {
        val existing = events.value.firstOrNull { it.id == event.id } ?: return null
        val updated = event.copy(createdAt = existing.createdAt)
        storeEvent(updated)
        return updated
    }
    override suspend fun deleteEvent(id: String) {
        events.value = events.value.filterNot { it.id == id }
    }
}
