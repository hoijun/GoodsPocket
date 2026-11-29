package goods.pocket.app.domain.collection

import kotlin.time.Instant

// ISO timestamps can use different fractional precision; text order is not chronological order.
internal val collectionRecencyOrder: Comparator<CollectionEntry> =
    compareByDescending<CollectionEntry> { Instant.parse(it.updatedAt) }.thenBy { it.id }
