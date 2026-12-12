package goods.pocket.app.domain.dashboard

import goods.pocket.app.domain.collection.CollectionEntry
import goods.pocket.app.domain.collection.CollectionEntryStatus
import goods.pocket.app.domain.collection.collectionRecencyOrder

class GetRecentActivitiesUseCase {
    operator fun invoke(entries: List<CollectionEntry>, limit: Int): List<ActivityRecord> =
        entries.visible().sortedWith(collectionRecencyOrder).activities(limit)

    internal fun fromNewestFirst(entries: List<CollectionEntry>, limit: Int): List<ActivityRecord> =
        entries.visible().activities(limit)

    private fun List<CollectionEntry>.visible(): Sequence<CollectionEntry> =
        asSequence().filter { it.canceledAt == null }

    private fun Sequence<CollectionEntry>.activities(limit: Int): List<ActivityRecord> =
        take(limit).map { entry ->
            ActivityRecord(
                id = entry.id,
                title = entry.name,
                kind = when {
                    entry.reservation?.receivedAt != null -> ActivityKind.RECEIVED
                    entry.status == CollectionEntryStatus.RESERVED -> ActivityKind.RESERVED
                    else -> ActivityKind.ADDED
                },
                happenedAt = entry.updatedAt,
                storeName = entry.reservationStore,
                seriesName = entry.seriesName,
            )
        }.toList()
}
