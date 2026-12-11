package goods.pocket.app.presentation.collection

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import goods.pocket.app.presentation.collection.CollectionSegment
import goods.pocket.app.presentation.tutorial.LocalTutorialInteraction
import goods.pocket.app.presentation.tutorial.TutorialStep

@Composable
fun CollectionRoute(viewModel: CollectionViewModel, onEntryClick: (String) -> Unit) {
    val tutorial = LocalTutorialInteraction.current
    val state by viewModel.state.collectAsStateWithLifecycle()
    CollectionScreen(
        entries = state.entries,
        summaryCurrencyCode = state.summaryCurrencyCode,
        selectedSegment = state.segment,
        query = state.query,
        isLoading = state.isLoading,
        hasLoadFailure = state.hasLoadFailure,
        hasLoaded = state.hasLoaded,
        onRetry = viewModel::retryLoad,
        onSegmentChange = {
            viewModel.selectSegment(it)
            if (viewModel.state.value.segment == CollectionSegment.RESERVED) {
                tutorial?.onActionCompleted?.invoke(TutorialStep.ChooseReservedFilter)
            }
        },
        onQueryChange = viewModel::updateQuery,
        onEntryClick = onEntryClick,
    )
}
