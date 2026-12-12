package goods.pocket.app.presentation.collection

import goods.pocket.app.domain.collection.CollectionEntry
import goods.pocket.app.presentation.common.async.CommandState

data class CollectionUiState(
    val entries: List<CollectionEntry> = emptyList(),
    val query: String = "",
    val segment: CollectionSegment = CollectionSegment.OWNED,
    val isLoading: Boolean = true,
    val hasLoadFailure: Boolean = false,
    val command: CommandState = CommandState(),
    val hasLoaded: Boolean = false,
    val summaryCurrencyCode: String = "KRW",
) {
    fun entry(id: String): CollectionEntry? = entries.firstOrNull { it.id == id }
}
