package goods.pocket.app.data.repository

import goods.pocket.app.data.local.GoodsPocketStore
import goods.pocket.app.data.local.save
import goods.pocket.app.data.local.toDomain
import goods.pocket.app.domain.collection.CollectionEntry
import goods.pocket.app.domain.collection.CollectionEntryStatus
import goods.pocket.app.domain.collection.CollectionRepository
import goods.pocket.app.domain.collection.ReservationResult
import goods.pocket.app.domain.collection.allowedEditStatuses
import goods.pocket.app.domain.collection.collectionRecencyOrder
import goods.pocket.app.domain.service.isIsoCalendarDate
import kotlinx.coroutines.flow.Flow

class SqlCollectionRepository(private val store: GoodsPocketStore) : CollectionRepository {
    override fun observeEntries(): Flow<List<CollectionEntry>> = store.observe(
        query = { it.goodsPocketDatabaseQueries.selectEntries() },
        mapper = { it.toDomain() },
        order = collectionRecencyOrder,
    )

    override fun observeAllEntries(): Flow<List<CollectionEntry>> = store.observe(
        query = { it.goodsPocketDatabaseQueries.selectAllEntries() },
        mapper = { it.toDomain() },
        order = collectionRecencyOrder,
    )

    override suspend fun getEntries(): List<CollectionEntry> = store.read {
        it.goodsPocketDatabaseQueries.selectEntries().executeAsList().map { row -> row.toDomain() }
            .sortedWith(collectionRecencyOrder)
    }

    override suspend fun getAllEntries(): List<CollectionEntry> = store.read {
        it.goodsPocketDatabaseQueries.selectAllEntries().executeAsList().map { row ->
            row.toDomain()
        }.sortedWith(collectionRecencyOrder)
    }

    override suspend fun getEntry(id: String): CollectionEntry? = store.read {
        it.goodsPocketDatabaseQueries.selectEntry(id).executeAsOneOrNull()?.toDomain()
    }

    override suspend fun saveEntry(entry: CollectionEntry): Unit = store.write {
        val queries = it.goodsPocketDatabaseQueries
        it.transaction {
            val stored = queries.selectEntry(entry.id).executeAsOneOrNull()
            require(
                stored == null ||
                    entry.status in
                    CollectionEntryStatus.valueOf(stored.status).allowedEditStatuses(),
            ) { "Invalid collection edit status transition" }
            val releaseDate = entry.releaseDate
            if (releaseDate == null) {
                require(entry.status != CollectionEntryStatus.RESERVED) {
                    "Missing reservation release date"
                }
            } else if (!releaseDate.isIsoCalendarDate()) {
                // A received item can have a legacy date that its editor no longer exposes.
                require(
                    entry.status != CollectionEntryStatus.RESERVED &&
                        stored?.release_date == releaseDate,
                ) { "Invalid reservation release date" }
            }
            queries.save(entry, existing = stored)
        }
    }

    override suspend fun deleteEntry(id: String): Unit = store.write { database ->
        database.transaction {
            database.goodsPocketDatabaseQueries.clearEventLinks(id)
            database.goodsPocketDatabaseQueries.deleteEntry(id)
        }
    }

    override suspend fun cancelReservation(id: String, canceledAt: String): ReservationResult =
        store.write { database ->
            database.transactionWithResult {
                val queries = database.goodsPocketDatabaseQueries
                val row = queries.selectEntry(id).executeAsOneOrNull()
                    ?: return@transactionWithResult ReservationResult.NOT_FOUND
                if (row.status != "RESERVED" || row.canceled_at != null) {
                    return@transactionWithResult ReservationResult.NOT_RESERVED
                }
                queries.cancelEntry(canceledAt, id)
                ReservationResult.UPDATED
            }
        }

    override suspend fun receiveReservation(
        id: String,
        receivedAt: String,
        receivedDate: String,
    ): ReservationResult = store.write { database ->
        database.transactionWithResult {
            val queries = database.goodsPocketDatabaseQueries
            val row = queries.selectEntry(id).executeAsOneOrNull()
                ?: return@transactionWithResult ReservationResult.NOT_FOUND
            if (row.received_at !=
                null
            ) {
                return@transactionWithResult ReservationResult.ALREADY_RECEIVED
            }
            if (row.status != "RESERVED" || row.canceled_at != null) {
                return@transactionWithResult ReservationResult.NOT_RESERVED
            }
            queries.receiveEntry(receivedAt = receivedAt, receivedDate = receivedDate, id = id)
            ReservationResult.UPDATED
        }
    }
}
