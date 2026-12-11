package goods.pocket.app.data.local

import goods.pocket.app.db.Event
import kotlinx.coroutines.flow.Flow

class EventLocalDataSource(private val store: GoodsPocketStore) {
    fun observeEvents(): Flow<List<Event>> = store.observe {
        it.goodsPocketDatabaseQueries.selectEvents()
    }

    suspend fun getEvents(): List<Event> = store.read {
        it.goodsPocketDatabaseQueries.selectEvents().executeAsList()
    }

    suspend fun saveEvent(row: Event): Unit = store.write { database ->
        database.transaction {
            val queries = database.goodsPocketDatabaseQueries
            if (queries.selectEvent(row.id).executeAsOneOrNull() == null) {
                queries.upsertEvent(row)
            } else {
                queries.updateEvent(
                    id = row.id,
                    title = row.title,
                    event_type = row.event_type,
                    target_date = row.target_date,
                    related_entry_id = row.related_entry_id,
                    location_or_store = row.location_or_store,
                    memo = row.memo,
                    updated_at = row.updated_at,
                )
            }
        }
    }

    suspend fun updateEventDetails(row: Event): Event? = store.write { database ->
        database.transactionWithResult {
            val queries = database.goodsPocketDatabaseQueries
            queries.updateEventDetails(
                id = row.id,
                title = row.title,
                event_type = row.event_type,
                target_date = row.target_date,
                related_entry_id = row.related_entry_id,
                location_or_store = row.location_or_store,
                memo = row.memo,
                updated_at = row.updated_at,
            )
            queries.selectEvent(row.id).executeAsOneOrNull()
        }
    }

    suspend fun deleteEvent(id: String): Unit = store.write {
        it.goodsPocketDatabaseQueries.deleteEvent(id)
    }
}
