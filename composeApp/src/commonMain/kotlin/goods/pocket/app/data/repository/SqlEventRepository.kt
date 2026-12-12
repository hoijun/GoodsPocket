package goods.pocket.app.data.repository

import goods.pocket.app.data.local.EventLocalDataSource
import goods.pocket.app.data.local.EventLocalTransaction
import goods.pocket.app.domain.event.Event
import goods.pocket.app.domain.event.EventRepository
import goods.pocket.app.domain.event.EventType
import goods.pocket.app.domain.service.isIsoCalendarDate
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext

class SqlEventRepository(
    private val local: EventLocalDataSource,
    private val dispatcher: CoroutineDispatcher,
) : EventRepository {
    override fun observeEvents(): Flow<List<Event>> = local.observeEvents()
        .map { rows -> rows.map(::toDomain) }.repositoryReads().flowOn(dispatcher)

    override suspend fun getEvents(): List<Event> = repositoryRead {
        withContext(dispatcher) { local.getEvents().map(::toDomain) }
    }

    override suspend fun createEvent(event: Event): Event? = repositoryWrite {
        local.transaction { create(event) }
    }

    override suspend fun createEventFromDraft(event: Event): Event? = repositoryWrite {
        local.transaction {
            val linkedId = event.relatedEntryId?.let { existingEntryId(it) }
            create(event.copy(relatedEntryId = linkedId))
        }
    }

    private fun EventLocalTransaction.create(event: Event): Event? {
        require(event.targetDate.isIsoCalendarDate()) { "Invalid event target date" }
        val stored = toDomain(insertOrGetEvent(event.toRow()))
        return stored.takeIf { it.matchesCreation(event) }
    }

    override suspend fun updateEventDetails(event: Event): Event? = repositoryWrite {
        require(event.targetDate.isIsoCalendarDate()) { "Invalid event target date" }
        local.updateEventDetails(event.toRow())?.let(::toDomain)
    }

    override suspend fun deleteEvent(id: String): Unit = repositoryWrite {
        local.deleteEvent(id)
    }
}

private fun Event.toRow(): goods.pocket.app.db.Event = goods.pocket.app.db.Event(
    id = id,
    title = title,
    event_type = eventType.name,
    target_date = targetDate,
    related_entry_id = relatedEntryId,
    location_or_store = locationOrStore,
    memo = memo,
    created_at = createdAt,
    updated_at = updatedAt,
)

private fun toDomain(row: goods.pocket.app.db.Event): Event = Event(
    id = row.id,
    title = row.title,
    eventType = EventType.valueOf(row.event_type),
    targetDate = row.target_date,
    relatedEntryId = row.related_entry_id,
    locationOrStore = row.location_or_store,
    memo = row.memo,
    createdAt = row.created_at,
    updatedAt = row.updated_at,
)
