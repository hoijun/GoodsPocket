package goods.pocket.app.presentation.collection.editor

import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.listSaver
import goods.pocket.app.domain.collection.CollectionEntryStatus

internal val CollectionDraftSaver: Saver<CollectionDraft, Any> = listSaver(
    save = {
        listOf(
            it.name, it.category, it.status.name, it.seriesName, it.characterName,
            it.purchaseStore, it.releaseDate, it.reservationStore, it.note,
            it.price, it.purchaseDate, it.orderDate, it.storageLocationId, it.relatedLink,
        )
    },
    restore = {
        CollectionDraft(
            name = it[0],
            category = it[1],
            status = CollectionEntryStatus.valueOf(it[2]),
            seriesName = it[3],
            characterName = it[4],
            purchaseStore = it[5],
            releaseDate = it[6],
            reservationStore = it[7],
            note = it[8],
            price = it.getOrNull(9).orEmpty(),
            purchaseDate = it.getOrNull(10).orEmpty(),
            orderDate = it.getOrNull(11).orEmpty(),
            storageLocationId = it.getOrNull(12).orEmpty(),
            relatedLink = it.getOrNull(13).orEmpty(),
        )
    },
)
