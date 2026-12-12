package goods.pocket.app.data.repository

import goods.pocket.app.db.Collection_entry
import goods.pocket.app.domain.collection.CollectionEntry
import goods.pocket.app.domain.service.isIsoCalendarDate

internal fun CollectionEntry.validateSpendingDates(stored: Collection_entry?) {
    // A legacy date may be hidden by the current editor. Preserve it only if unchanged.
    val purchase = purchaseDate
    require(purchase == null || purchase == stored?.purchase_date || purchase.isIsoCalendarDate()) {
        "Invalid purchase date"
    }
    val order = reservation?.orderDate
    require(order == null || order == stored?.order_date || order.isIsoCalendarDate()) {
        "Invalid reservation order date"
    }
}
