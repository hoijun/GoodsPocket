package goods.pocket.app.presentation.events

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle

@Composable
fun EventsRoute(viewModel: EventsViewModel, onEventClick: (String) -> Unit) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    EventsScreen(
        events = state.events,
        selectedType = state.selectedType,
        currentDate = state.currentDate,
        isLoading = state.isLoading,
        hasLoadFailure = state.hasLoadFailure,
        hasLoaded = state.hasLoaded,
        onRetry = viewModel::retryLoad,
        onTypeChange = viewModel::updateType,
        onEventClick = onEventClick,
    )
}
