package goods.pocket.app.data.repository

import goods.pocket.app.db.Collection_entry
import goods.pocket.app.domain.collection.CollectionEntry
import goods.pocket.app.domain.collection.CollectionEntryStatus
import goods.pocket.app.domain.collection.ReservationDetails

internal fun Collection_entry.toDomain(): CollectionEntry = CollectionEntry(
    id = id,
    name = name,
    category = category,
    status = CollectionEntryStatus.valueOf(status),
    seriesName = series_name,
    characterName = character_name,
    quantity = quantity.toInt(),
    purchasePrice = purchase_price,
    purchaseDate = purchase_date,
    purchaseStore = purchase_store,
    storageLocationId = storage_location_id,
    releaseDate = release_date,
    reservationStore = reservation_store,
    relatedLink = related_link,
    note = note,
    createdAt = created_at,
    updatedAt = updated_at,
    currencyCode = currency_code,
    canceledAt = canceled_at,
    reservation = if (has_reservation == 1L) {
        ReservationDetails(
            orderDate = order_date,
            totalPrice = total_price,
            shippingFee = shipping_fee,
            reservationNumber = reservation_number,
            receivedAt = received_at,
        )
    } else {
        null
    },
)

// Preserve inert legacy amounts when editing an installed database.
internal fun CollectionEntry.toRow(existing: Collection_entry?): Collection_entry =
    Collection_entry(
        id = id,
        name = name,
        category = category,
        status = status.name,
        series_name = seriesName,
        character_name = characterName,
        quantity = quantity.toLong(),
        purchase_price = purchasePrice,
        purchase_date = purchaseDate,
        purchase_store = purchaseStore,
        storage_location_id = storageLocationId,
        release_date = releaseDate,
        reservation_store = reservationStore,
        related_link = relatedLink,
        note = note,
        created_at = createdAt,
        updated_at = updatedAt,
        currency_code = currencyCode,
        canceled_at = canceledAt,
        has_reservation = if (reservation != null) 1 else 0,
        order_date = reservation?.orderDate,
        total_price = reservation?.totalPrice,
        deposit_price = existing?.deposit_price,
        remaining_price = existing?.remaining_price,
        shipping_fee = reservation?.shippingFee,
        reservation_number = reservation?.reservationNumber,
        received_at = reservation?.receivedAt,
    )
