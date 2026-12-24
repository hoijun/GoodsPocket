package goods.pocket.app.domain.collection

import goods.pocket.app.domain.repository.RepositoryFailure
import goods.pocket.app.domain.repository.RepositoryOperation
import kotlinx.coroutines.flow.Flow

interface CollectionRepository {
    fun observeEntries(): Flow<List<CollectionEntry>>

    /** Includes archived reservations. Order by updatedAt instant descending, then ID ascending. */
    fun observeAllEntries(): Flow<List<CollectionEntry>>
    suspend fun getEntries(): List<CollectionEntry>
    suspend fun getAllEntries(): List<CollectionEntry>
    suspend fun getEntry(id: String): CollectionEntry?

    /** 같은 요청은 저장된 원본을 반환하고 다른 내용으로 ID가 충돌하면 쓰기 실패로 처리한다. */
    suspend fun createEntry(entry: CollectionEntry): CollectionEntry =
        createEntryFromDraft(entry) ?: throw RepositoryFailure(
            RepositoryOperation.WRITE,
            IllegalArgumentException("Collection ID already in use"),
        )

    /** 새 항목 또는 이미 저장된 원본을 반환한다. 같은 ID의 내용이 다르면 덮어쓰지 않고 null을 반환한다. */
    suspend fun createEntryFromDraft(entry: CollectionEntry): CollectionEntry?

    /** Only a live, existing record can be edited. */
    suspend fun updateEntry(entry: CollectionEntry)

    suspend fun deleteEntry(id: String)
    suspend fun cancelReservation(id: String, canceledAt: String): ReservationResult

    /** Returns the entry from the same transaction that records receipt. */
    suspend fun receiveReservation(
        id: String,
        receivedAt: String,
        receivedDate: String,
    ): ReceiptResult
}

enum class ReservationResult {
    UPDATED,
    NOT_FOUND,
    NOT_RESERVED,
}

sealed interface ReceiptResult {
    data class Updated(val entry: CollectionEntry) : ReceiptResult
    data class AlreadyReceived(val entry: CollectionEntry) : ReceiptResult
    data object NotFound : ReceiptResult
    data object NotReserved : ReceiptResult
}
