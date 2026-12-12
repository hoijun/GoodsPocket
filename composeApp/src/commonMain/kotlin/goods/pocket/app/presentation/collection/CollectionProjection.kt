package goods.pocket.app.presentation.collection

import goods.pocket.app.domain.collection.CollectionEntry
import goods.pocket.app.domain.collection.CollectionEntryStatus
import goods.pocket.app.domain.collection.InventoryCounts
import goods.pocket.app.domain.money.plusAmountOrNull

internal sealed interface CollectionCardMetadata {
    data class Catalog(val seriesName: String?, val category: String) : CollectionCardMetadata

    data class Reservation(val store: String?, val releaseDate: String?) : CollectionCardMetadata
}

internal fun CollectionEntry.collectionCardMetadata(): CollectionCardMetadata =
    if (status == CollectionEntryStatus.RESERVED) {
        CollectionCardMetadata.Reservation(
            store = reservationStore,
            releaseDate = releaseDate,
        )
    } else {
        CollectionCardMetadata.Catalog(
            seriesName = seriesName,
            category = category,
        )
    }

internal data class CollectionSummary(
    val ownedCount: Int,
    val reservedCount: Int,
    val totalPurchaseAmount: Long?,
)

internal fun collectionSummary(
    entries: List<CollectionEntry>,
    currencyCode: String = "KRW",
): CollectionSummary {
    val inventory = InventoryCounts()
    var total: Long? = 0L
    for (entry in entries) {
        inventory.record(entry.status)
        if (entry.status == CollectionEntryStatus.RESERVED) continue
        if (entry.currencyCode != currencyCode) continue
        val amount = entry.recordedPrice ?: continue
        total = total.plusAmountOrNull(amount)
    }
    return CollectionSummary(
        ownedCount = inventory.owned,
        reservedCount = inventory.reserved,
        totalPurchaseAmount = total,
    )
}

internal fun visibleCollectionEntries(
    entries: List<CollectionEntry>,
    query: String,
    selectedSegment: CollectionSegment,
): List<CollectionEntry> {
    val hasQuery = query.isNotBlank()
    return entries.filter { entry ->
        val matchesSegment = when (selectedSegment) {
            CollectionSegment.OWNED -> entry.status != CollectionEntryStatus.RESERVED
            CollectionSegment.RESERVED -> entry.status == CollectionEntryStatus.RESERVED
            CollectionSegment.ALL -> true
        }
        if (!matchesSegment) return@filter false
        !hasQuery ||
            entry.name.contains(query, ignoreCase = true) ||
            entry.seriesName?.contains(query, ignoreCase = true) == true ||
            entry.characterName?.contains(query, ignoreCase = true) == true
    }
}
