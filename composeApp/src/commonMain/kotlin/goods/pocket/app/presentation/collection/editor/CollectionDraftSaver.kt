package goods.pocket.app.presentation.collection.editor

import androidx.compose.runtime.saveable.Saver
import goods.pocket.app.domain.collection.CollectionEntryStatus

internal val CollectionDraftSaver: Saver<CollectionDraft, Any> = Saver(
    save = {
        arrayListOf(
            it.name, it.category, it.status.name, it.seriesName, it.characterName,
            it.purchaseStore, it.releaseDate, it.reservationStore, it.note,
            it.price, it.purchaseDate, it.orderDate, it.storageLocationId, it.relatedLink,
        )
    },
    restore = restore@{ saved ->
        if (saved !is List<*> || saved.size !in 9..14) return@restore null
        val fields = saved.map { it as? String ?: return@restore null }
        val status = CollectionEntryStatus.entries.firstOrNull { it.name == fields[2] }
            ?: return@restore null
        CollectionDraft(
            name = fields[0],
            category = fields[1],
            status = status,
            seriesName = fields[3],
            characterName = fields[4],
            purchaseStore = fields[5],
            releaseDate = fields[6],
            reservationStore = fields[7],
            note = fields[8],
            price = fields.getOrNull(9).orEmpty(),
            purchaseDate = fields.getOrNull(10).orEmpty(),
            orderDate = fields.getOrNull(11).orEmpty(),
            storageLocationId = fields.getOrNull(12).orEmpty(),
            relatedLink = fields.getOrNull(13).orEmpty(),
        )
    },
)
