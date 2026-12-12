package goods.pocket.app.presentation.collection.editor

import goods.pocket.app.domain.collection.CollectionEntry
import goods.pocket.app.domain.collection.CollectionEntryStatus
import goods.pocket.app.domain.collection.ReservationDetails
import goods.pocket.app.domain.collection.allowedEditStatuses

internal fun collectionEditorDraft(entry: CollectionEntry): CollectionDraft = CollectionDraft(
    name = entry.name,
    category = entry.category,
    status = entry.status,
    seriesName = entry.seriesName.orEmpty(),
    characterName = entry.characterName.orEmpty(),
    purchaseStore = entry.purchaseStore.orEmpty(),
    releaseDate = entry.releaseDate.orEmpty(),
    reservationStore = entry.reservationStore.orEmpty(),
    note = entry.note.orEmpty(),
    price = entry.recordedPrice?.toString().orEmpty(),
    purchaseDate = entry.purchaseDate.orEmpty(),
    orderDate = entry.reservation?.orderDate.orEmpty(),
    storageLocationId = entry.storageLocationId.orEmpty(),
    relatedLink = entry.relatedLink.orEmpty(),
)

internal fun CollectionDraft.toEntry(
    original: CollectionEntry?,
    id: String,
    currencyCode: String,
    now: String,
): CollectionEntry {
    val changedDate = changedSpendingDate(original)
    val date = if (changedDate == null) spendingDate else changedDate.trim().ifBlank { null }
    // After receipt the price still belongs to the reservation, but the visible date is the purchase date.
    val reservation = original?.reservation ?: if (isReserved) ReservationDetails() else null
    return CollectionEntry(
        id = id,
        name = name.trim(),
        category = category.trim(),
        status = status,
        seriesName = seriesName.trim().ifBlank { null },
        characterName = characterName.trim().ifBlank { null },
        quantity = original?.quantity ?: 1,
        purchasePrice = if (reservation == null) priceAmount else original?.purchasePrice,
        purchaseDate = if (isReserved) original?.purchaseDate else date,
        purchaseStore = if (isReserved) {
            original?.purchaseStore
        } else {
            purchaseStore.trim().ifBlank { null }
        },
        storageLocationId = storageLocationId.trim().ifBlank { null },
        releaseDate = if (isReserved) releaseDate.trim() else original?.releaseDate,
        reservationStore = if (isReserved) reservationStore.trim() else original?.reservationStore,
        relatedLink = relatedLink.trim().ifBlank { null },
        note = note.trim().ifBlank { null },
        createdAt = original?.createdAt ?: now,
        updatedAt = now,
        reservation = reservation?.copy(
            orderDate = if (isReserved) date else reservation.orderDate,
            totalPrice = priceAmount,
        ),
        canceledAt = original?.canceledAt,
        currencyCode = currencyCode,
    )
}

internal fun editableCollectionStatuses(
    status: CollectionEntryStatus,
): List<CollectionEntryStatus> = status.allowedEditStatuses()
