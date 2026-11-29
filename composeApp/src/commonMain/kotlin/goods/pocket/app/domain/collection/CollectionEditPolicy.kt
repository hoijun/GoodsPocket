package goods.pocket.app.domain.collection

internal fun CollectionEntryStatus.allowedEditStatuses(): List<CollectionEntryStatus> =
    when (this) {
        CollectionEntryStatus.RESERVED -> listOf(CollectionEntryStatus.RESERVED)
        CollectionEntryStatus.OWNED, CollectionEntryStatus.PLANNED_CLEANUP ->
            listOf(CollectionEntryStatus.OWNED, CollectionEntryStatus.PLANNED_CLEANUP)
    }
