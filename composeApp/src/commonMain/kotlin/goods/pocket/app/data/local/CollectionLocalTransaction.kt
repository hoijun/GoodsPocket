package goods.pocket.app.data.local

import goods.pocket.app.db.Collection_entry
import goods.pocket.app.db.GoodsPocketDatabaseQueries

class CollectionLocalTransaction internal constructor(
    private val queries: GoodsPocketDatabaseQueries,
) {
    fun getEntry(id: String): Collection_entry? = queries.selectEntry(id).executeAsOneOrNull()

    fun insert(row: Collection_entry) {
        queries.upsertEntry(row)
    }

    fun update(row: Collection_entry) {
        queries.updateEntry(
            id = row.id,
            name = row.name,
            category = row.category,
            status = row.status,
            series_name = row.series_name,
            character_name = row.character_name,
            quantity = row.quantity,
            purchase_price = row.purchase_price,
            purchase_date = row.purchase_date,
            purchase_store = row.purchase_store,
            storage_location_id = row.storage_location_id,
            release_date = row.release_date,
            reservation_store = row.reservation_store,
            related_link = row.related_link,
            note = row.note,
            updated_at = row.updated_at,
            currency_code = row.currency_code,
            canceled_at = row.canceled_at,
            has_reservation = row.has_reservation,
            order_date = row.order_date,
            total_price = row.total_price,
            deposit_price = row.deposit_price,
            remaining_price = row.remaining_price,
            shipping_fee = row.shipping_fee,
            reservation_number = row.reservation_number,
            received_at = row.received_at,
        )
    }

    fun clearEventLinks(id: String) {
        queries.clearEventLinks(id)
    }

    fun deleteEntry(id: String) {
        queries.deleteEntry(id)
    }

    fun cancelReservation(id: String, canceledAt: String) {
        queries.cancelEntry(canceledAt, id)
    }

    fun receiveReservation(id: String, receivedAt: String, receivedDate: String) {
        queries.receiveEntry(receivedAt = receivedAt, receivedDate = receivedDate, id = id)
    }
}
