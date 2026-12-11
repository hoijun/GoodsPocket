package goods.pocket.app.data.repository

import goods.pocket.app.data.local.CollectionLocalDataSource
import goods.pocket.app.domain.collection.CollectionEntry
import goods.pocket.app.domain.collection.CollectionEntryStatus
import goods.pocket.app.domain.collection.CollectionRepository
import goods.pocket.app.domain.collection.ReservationResult
import goods.pocket.app.domain.collection.allowedEditStatuses
import goods.pocket.app.domain.collection.collectionRecencyOrder
import goods.pocket.app.domain.service.isIsoCalendarDate
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext

class SqlCollectionRepository(
    private val local: CollectionLocalDataSource,
    private val dispatcher: CoroutineDispatcher,
) : CollectionRepository {
    override fun observeEntries(): Flow<List<CollectionEntry>> = local.observeEntries()
        .map { rows -> rows.map { it.toDomain() }.sortedWith(collectionRecencyOrder) }
        .repositoryReads().flowOn(dispatcher)

    override fun observeAllEntries(): Flow<List<CollectionEntry>> = local.observeAllEntries()
        .map { rows -> rows.map { it.toDomain() }.sortedWith(collectionRecencyOrder) }
        .repositoryReads().flowOn(dispatcher)

    override suspend fun getEntries(): List<CollectionEntry> = repositoryRead {
        withContext(dispatcher) {
            local.getEntries().map { it.toDomain() }.sortedWith(collectionRecencyOrder)
        }
    }

    override suspend fun getAllEntries(): List<CollectionEntry> = repositoryRead {
        withContext(dispatcher) {
            local.getAllEntries().map { it.toDomain() }.sortedWith(collectionRecencyOrder)
        }
    }

    override suspend fun getEntry(id: String): CollectionEntry? = repositoryRead {
        withContext(dispatcher) { local.getEntry(id)?.toDomain() }
    }

    override suspend fun saveEntry(entry: CollectionEntry): Unit = repositoryWrite {
        local.transaction {
            val stored = getEntry(entry.id)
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
            val row = entry.toRow(stored)
            if (stored == null) insert(row) else update(row)
        }
    }

    override suspend fun deleteEntry(id: String): Unit = repositoryWrite {
        local.transaction {
            clearEventLinks(id)
            deleteEntry(id)
        }
    }

    override suspend fun cancelReservation(id: String, canceledAt: String): ReservationResult =
        repositoryWrite {
            local.transaction {
                val row = getEntry(id)
                    ?: return@transaction ReservationResult.NOT_FOUND
                if (row.status != "RESERVED" || row.canceled_at != null) {
                    return@transaction ReservationResult.NOT_RESERVED
                }
                cancelReservation(id, canceledAt)
                ReservationResult.UPDATED
            }
        }

    override suspend fun receiveReservation(
        id: String,
        receivedAt: String,
        receivedDate: String,
    ): ReservationResult = repositoryWrite {
        local.transaction {
            val row = getEntry(id)
                ?: return@transaction ReservationResult.NOT_FOUND
            if (row.received_at !=
                null
            ) {
                return@transaction ReservationResult.ALREADY_RECEIVED
            }
            if (row.status != "RESERVED" || row.canceled_at != null) {
                return@transaction ReservationResult.NOT_RESERVED
            }
            receiveReservation(id, receivedAt, receivedDate)
            ReservationResult.UPDATED
        }
    }
}
