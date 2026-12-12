package goods.pocket.app.domain.collection

/** Each visible record counts once, regardless of quantity or currency. */
internal class InventoryCounts {
    var total: Int = 0
        private set
    var owned: Int = 0
        private set
    var reserved: Int = 0
        private set

    fun record(status: CollectionEntryStatus) {
        total++
        when (status) {
            CollectionEntryStatus.OWNED -> owned++
            CollectionEntryStatus.RESERVED -> reserved++
            CollectionEntryStatus.PLANNED_CLEANUP -> Unit
        }
    }
}
