package goods.pocket.app.domain.collection

import goods.pocket.app.domain.service.AppClock

class MarkPreorderReceivedUseCase(
    private val collectionRepository: CollectionRepository,
    private val clock: AppClock,
) {
    suspend operator fun invoke(id: String): ReceiptResult {
        val entry = collectionRepository.getEntry(id) ?: return ReceiptResult.NotFound
        if (entry.reservation?.receivedAt != null) return ReceiptResult.AlreadyReceived(entry)
        if (entry.status != CollectionEntryStatus.RESERVED || entry.canceledAt != null) {
            return ReceiptResult.NotReserved
        }
        return collectionRepository.receiveReservation(
            id,
            clock.currentTimestamp(),
            clock.currentDate(),
        )
    }
}
