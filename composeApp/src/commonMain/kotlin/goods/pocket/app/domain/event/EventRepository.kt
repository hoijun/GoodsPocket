package goods.pocket.app.domain.event

import kotlinx.coroutines.flow.Flow

interface EventRepository {
    fun observeEvents(): Flow<List<Event>>
    suspend fun getEvents(): List<Event>
    suspend fun saveEvent(event: Event)

    /** Updates title, type, date and update time, preserving hidden fields; null if the event is absent. */
    suspend fun updateEventDetails(event: Event): Event?

    suspend fun deleteEvent(id: String)
}
