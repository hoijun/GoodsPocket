package goods.pocket.app.data.local

import goods.pocket.app.db.Collection_entry
import kotlinx.coroutines.flow.Flow

class CollectionLocalDataSource(private val store: GoodsPocketStore) {
    fun observeEntries(): Flow<List<Collection_entry>> =
        store.observe { it.goodsPocketDatabaseQueries.selectEntries() }

    fun observeAllEntries(): Flow<List<Collection_entry>> =
        store.observe { it.goodsPocketDatabaseQueries.selectAllEntries() }

    suspend fun getEntries(): List<Collection_entry> = store.read {
        it.goodsPocketDatabaseQueries.selectEntries().executeAsList()
    }

    suspend fun getAllEntries(): List<Collection_entry> = store.read {
        it.goodsPocketDatabaseQueries.selectAllEntries().executeAsList()
    }

    suspend fun getEntry(id: String): Collection_entry? = store.read {
        it.goodsPocketDatabaseQueries.selectEntry(id).executeAsOneOrNull()
    }

    // The callback cannot suspend: reads, repository decisions and writes share one lock/transaction.
    suspend fun <T> transaction(block: CollectionLocalTransaction.() -> T): T =
        store.write { database ->
            database.transactionWithResult {
                CollectionLocalTransaction(database.goodsPocketDatabaseQueries).block()
            }
        }
}
