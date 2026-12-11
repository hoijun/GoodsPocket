package goods.pocket.app.presentation.collection.editor

import goods.pocket.app.domain.collection.CollectionEntry
import goods.pocket.app.domain.collection.CollectionEntryStatus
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

internal fun editableCollectionStatuses(
    status: CollectionEntryStatus,
): List<CollectionEntryStatus> = status.allowedEditStatuses()
