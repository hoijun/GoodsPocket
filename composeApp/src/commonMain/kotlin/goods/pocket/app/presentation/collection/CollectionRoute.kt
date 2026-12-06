package goods.pocket.app.presentation.collection

import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import goods.pocket.app.presentation.state.CollectionSegment
import goods.pocket.app.presentation.tutorial.LocalTutorialInteraction
import goods.pocket.app.presentation.tutorial.TutorialStep

@Composable
fun CollectionRoute(holder: CollectionStateHolder, onEntryClick: (String) -> Unit) {
    val tutorial = LocalTutorialInteraction.current
    val state by holder.state.collectAsState()
    CollectionScreen(
        entries = state.entries,
        summaryCurrencyCode = state.summaryCurrencyCode,
        selectedSegment = state.segment,
        query = state.query,
        isLoading = state.isLoading,
        hasLoadFailure = state.hasLoadFailure,
        hasLoaded = state.hasLoaded,
        onRetry = holder::retryLoad,
        onSegmentChange = {
            holder.selectSegment(it)
            if (holder.state.value.segment == CollectionSegment.RESERVED) {
                tutorial?.onActionCompleted?.invoke(TutorialStep.ChooseReservedFilter)
            }
        },
        onQueryChange = holder::updateQuery,
        onEntryClick = onEntryClick,
    )
}
