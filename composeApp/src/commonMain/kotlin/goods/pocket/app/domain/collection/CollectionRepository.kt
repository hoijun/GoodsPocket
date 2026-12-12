package goods.pocket.app.domain.collection

import kotlinx.coroutines.flow.Flow

interface CollectionRepository {
    fun observeEntries(): Flow<List<CollectionEntry>>

    /** Includes archived reservations. Order by updatedAt instant descending, then ID ascending. */
    fun observeAllEntries(): Flow<List<CollectionEntry>>
    suspend fun getEntries(): List<CollectionEntry>
    suspend fun getAllEntries(): List<CollectionEntry>
    suspend fun getEntry(id: String): CollectionEntry?

    /** Repeating the same create request is safe. Never replace a different stored record. */
    suspend fun createEntry(entry: CollectionEntry)

    /** Only a live, existing record can be edited. */
    suspend fun updateEntry(entry: CollectionEntry)

    suspend fun deleteEntry(id: String)
    suspend fun cancelReservation(id: String, canceledAt: String): ReservationResult
    suspend fun receiveReservation(
        id: String,
        receivedAt: String,
        receivedDate: String,
    ): ReservationResult
}

enum class ReservationResult {
    UPDATED,
    NOT_FOUND,
    NOT_RESERVED,
    ALREADY_RECEIVED,
}
