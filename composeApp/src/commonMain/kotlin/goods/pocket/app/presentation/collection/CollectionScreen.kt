package goods.pocket.app.presentation.collection

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import goods.pocket.app.domain.collection.CollectionEntry
import goods.pocket.app.domain.collection.CollectionEntryStatus
import goods.pocket.app.domain.money.sumAmountsOrNull
import goods.pocket.app.presentation.collection.CollectionSegment
import goods.pocket.app.presentation.component.MascotEmptyState
import goods.pocket.app.presentation.designsystem.GoodsPocketVisualTokens
import goods.pocket.app.presentation.i18n.formatCurrency
import goods.pocket.app.presentation.i18n.formatDate
import goods.pocket.app.presentation.i18n.localizedCategory
import goods.pocket.app.presentation.i18n.localizedLabel
import goods.pocket.app.presentation.i18n.tr
import goods.pocket.app.presentation.tutorial.tutorialSemantics
import goodspocket.composeapp.generated.resources.Res
import goodspocket.composeapp.generated.resources.collection_empty
import goodspocket.composeapp.generated.resources.collection_empty_search
import goodspocket.composeapp.generated.resources.collection_metric_monthly_spend
import goodspocket.composeapp.generated.resources.collection_reservation_store
import goodspocket.composeapp.generated.resources.collection_result_count
import goodspocket.composeapp.generated.resources.collection_search_placeholder
import goodspocket.composeapp.generated.resources.collection_segment_owned
import goodspocket.composeapp.generated.resources.collection_segment_reserved
import goodspocket.composeapp.generated.resources.collection_series_category
import goodspocket.composeapp.generated.resources.common_not_set
import goodspocket.composeapp.generated.resources.common_unknown
import goodspocket.composeapp.generated.resources.mascot_collection
import goodspocket.composeapp.generated.resources.mascot_search
import goodspocket.composeapp.generated.resources.nav_collection

@Composable
fun CollectionScreen(
    entries: List<CollectionEntry>,
    selectedSegment: CollectionSegment,
    query: String,
    isLoading: Boolean,
    hasLoadFailure: Boolean,
    hasLoaded: Boolean,
    onRetry: () -> Unit,
    onSegmentChange: (CollectionSegment) -> Unit,
    onQueryChange: (String) -> Unit,
    onEntryClick: (String) -> Unit,
    summaryCurrencyCode: String = "KRW",
) {
    val visibleEntries = remember(entries, query, selectedSegment) {
        visibleCollectionEntries(entries, query, selectedSegment)
    }
    val summary = remember(entries, summaryCurrencyCode) {
        collectionSummary(entries, summaryCurrencyCode)
    }
    val density = LocalDensity.current
    var headerHeight by remember { mutableStateOf(0.dp) }
    val hasFeedback = isLoading || hasLoadFailure
    val contentTop = if (hasLoaded) {
        maxOf(CollectionReferenceMetrics.GridTop, headerHeight + 12.dp)
    } else {
        headerHeight + 16.dp
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(GoodsPocketVisualTokens.BACKGROUND)),
    ) {
        LazyVerticalGrid(
            columns = GridCells.Fixed(3),
            modifier = Modifier.tutorialSemantics()
                .fillMaxSize()
                .padding(horizontal = CollectionReferenceMetrics.ScreenHorizontalPadding)
                .padding(
                    top = contentTop,
                    bottom = if (hasLoaded) {
                        CollectionReferenceMetrics.GridBottomClearance
                    } else {
                        16.dp
                    },
                )
                .clipToBounds(),
            horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(
                CollectionReferenceMetrics.GridSpacing,
            ),
            verticalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(
                CollectionReferenceMetrics.GridSpacing,
            ),
        ) {
            if (hasFeedback) {
                item(key = "collection-load-feedback", span = { GridItemSpan(maxLineSpan) }) {
                    CollectionLoadFeedback(isLoading = isLoading, onRetry = onRetry)
                }
            }
            if (hasLoaded && !hasFeedback && visibleEntries.isEmpty()) {
                item(span = { GridItemSpan(maxLineSpan) }) {
                    MascotEmptyState(
                        message = tr(
                            if (entries.isEmpty() && query.isBlank()) {
                                Res.string.collection_empty
                            } else {
                                Res.string.collection_empty_search
                            },
                        ),
                        illustration = if (query.isNotBlank()) {
                            Res.drawable.mascot_search
                        } else {
                            Res.drawable.mascot_collection
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = CollectionReferenceMetrics.EmptyStateHeight),
                    )
                }
            }
            items(
                items = visibleEntries,
                key = CollectionEntry::id,
            ) { entry ->
                val metadata = entry.collectionCardMetadata()
                CollectionGoodsCard(
                    entry = entry,
                    metadata = when (metadata) {
                        is CollectionCardMetadata.Catalog -> tr(
                            Res.string.collection_series_category,
                            metadata.seriesName ?: tr(Res.string.common_unknown),
                            entry.localizedCategory(),
                        )
                        is CollectionCardMetadata.Reservation -> tr(
                            Res.string.collection_reservation_store,
                            metadata.store ?: tr(Res.string.common_unknown),
                        )
                    },
                    secondaryMetadata = (metadata as? CollectionCardMetadata.Reservation)?.let {
                        it.releaseDate?.let { date -> formatDate(date) }
                            ?: tr(Res.string.common_not_set)
                    },
                    statusLabel = entry.status.localizedLabel(),
                    onClick = { onEntryClick(entry.id) },
                )
            }
        }

        CollectionHeader(
            title = tr(Res.string.nav_collection),
            segments = CollectionSegment.entries.map { it.localizedLabel() },
            selectedSegmentIndex = CollectionSegment.entries.indexOf(selectedSegment),
            query = query,
            searchPlaceholder = tr(Res.string.collection_search_placeholder),
            resultCount = if (hasLoaded) {
                tr(Res.string.collection_result_count, visibleEntries.size)
            } else {
                null
            },
            onSegmentChange = { index -> onSegmentChange(CollectionSegment.entries[index]) },
            onQueryChange = onQueryChange,
            modifier = Modifier.align(Alignment.TopCenter).onSizeChanged {
                headerHeight = with(density) { it.height.toDp() }
            },
        )

        if (hasLoaded) {
            CollectionSummaryBand(
                ownedLabel = tr(Res.string.collection_segment_owned),
                ownedValue = summary.ownedCount.toString(),
                reservedLabel = tr(Res.string.collection_segment_reserved),
                reservedValue = summary.reservedCount.toString(),
                amountLabel = tr(Res.string.collection_metric_monthly_spend),
                amountValue = formatCurrency(summary.totalPurchaseAmount, summaryCurrencyCode),
                modifier = Modifier
                    .align(Alignment.BottomCenter).tutorialSemantics()
                    .padding(
                        horizontal = CollectionReferenceMetrics.ScreenHorizontalPadding,
                        vertical = CollectionReferenceMetrics.SummaryBottomPadding,
                    ),
            )
        }
    }
}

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
    val ownedEntries = entries.filter { it.status == CollectionEntryStatus.OWNED }
    return CollectionSummary(
        ownedCount = ownedEntries.size,
        reservedCount = entries.count { it.status == CollectionEntryStatus.RESERVED },
        totalPurchaseAmount = entries.filter {
            it.status != CollectionEntryStatus.RESERVED && it.currencyCode == currencyCode
        }
            .map { it.recordedPrice ?: 0L }.sumAmountsOrNull(),
    )
}

internal fun visibleCollectionEntries(
    entries: List<CollectionEntry>,
    query: String,
    selectedSegment: CollectionSegment,
): List<CollectionEntry> = entries.filter { entry ->
    val matchesQuery = query.isBlank() ||
        entry.name.contains(query, ignoreCase = true) ||
        entry.seriesName?.contains(query, ignoreCase = true) == true ||
        entry.characterName?.contains(query, ignoreCase = true) == true
    val matchesSegment = when (selectedSegment) {
        CollectionSegment.OWNED -> entry.status != CollectionEntryStatus.RESERVED
        CollectionSegment.RESERVED -> entry.status == CollectionEntryStatus.RESERVED
        CollectionSegment.ALL -> true
    }
    matchesQuery && matchesSegment
}
