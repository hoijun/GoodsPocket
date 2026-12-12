package goods.pocket.app.presentation.collection.editor

import goods.pocket.app.domain.collection.CollectionEntry
import goods.pocket.app.domain.collection.CollectionEntryStatus
import goods.pocket.app.domain.service.isIsoCalendarDate

data class CollectionDraft(
    val name: String = "",
    val category: String = "",
    val status: CollectionEntryStatus = CollectionEntryStatus.OWNED,
    val seriesName: String = "",
    val characterName: String = "",
    val purchaseStore: String = "",
    val releaseDate: String = "",
    val reservationStore: String = "",
    val note: String = "",
    val price: String = "",
    val purchaseDate: String = "",
    val orderDate: String = "",
    val storageLocationId: String = "",
    val relatedLink: String = "",
) {
    val isReserved: Boolean
        get() = status == CollectionEntryStatus.RESERVED

    val priceAmount: Long?
        get() = price.trim().toLongOrNull()

    val isPriceValid: Boolean
        get() = price.isBlank() ||
            (price.trim().all { it in '0'..'9' } && priceAmount != null)

    internal val spendingDate: String
        get() = if (isReserved) orderDate else purchaseDate

    // Null preserves the stored date exactly, including legacy text. A blank edit clears it.
    internal fun changedSpendingDate(original: CollectionEntry?): String? {
        val stored = if (isReserved) original?.reservation?.orderDate else original?.purchaseDate
        return spendingDate.takeUnless { it == stored }
    }

    val canSubmit: Boolean
        get() = canSubmit(original = null)

    internal fun canSubmit(original: CollectionEntry?): Boolean {
        if (name.isBlank() || category.isBlank() || !isPriceValid) return false
        if (isReserved && (reservationStore.isBlank() || !releaseDate.trim().isIsoCalendarDate())) {
            return false
        }
        val date = changedSpendingDate(original)
        return date.isNullOrBlank() || date.trim().isIsoCalendarDate()
    }
}
