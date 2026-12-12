package goods.pocket.app.data.local

import goods.pocket.app.db.Event
import goods.pocket.app.db.GoodsPocketDatabaseQueries

internal class EventLocalTransaction(private val queries: GoodsPocketDatabaseQueries) {
    fun existingEntryId(id: String): String? = queries.selectEntry(id).executeAsOneOrNull()?.id

    fun insertOrGetEvent(row: Event): Event =
        queries.selectEvent(row.id).executeAsOneOrNull() ?: row.also { queries.insertEvent(it) }
}
