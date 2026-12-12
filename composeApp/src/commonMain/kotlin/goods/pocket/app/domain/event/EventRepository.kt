package goods.pocket.app.domain.event

import kotlinx.coroutines.flow.Flow

interface EventRepository {
    fun observeEvents(): Flow<List<Event>>
    suspend fun getEvents(): List<Event>

    /** Returns the committed event, or null if the ID is already used by a different event. */
    suspend fun createEvent(event: Event): Event?

    /** A draft may outlive its linked item. Discard a deleted link before creating or retrying. */
    suspend fun createEventFromDraft(event: Event): Event? = createEvent(event)

    /** Updates editable fields without recreating deleted events or links; preserves creation time. */
    suspend fun updateEventDetails(event: Event): Event?

    suspend fun deleteEvent(id: String)
}
