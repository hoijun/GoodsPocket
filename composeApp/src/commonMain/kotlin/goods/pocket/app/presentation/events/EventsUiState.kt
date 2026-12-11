package goods.pocket.app.presentation.events

import goods.pocket.app.domain.event.Event
import goods.pocket.app.domain.event.EventType
import goods.pocket.app.presentation.common.async.CommandState

data class EventsUiState(
    val events: List<Event> = emptyList(),
    val selectedType: EventType? = null,
    val currentDate: String = "",
    val isLoading: Boolean = true,
    val hasLoadFailure: Boolean = false,
    val command: CommandState = CommandState(),
    val savedEvents: Map<String, Event> = emptyMap(),
    val hasLoaded: Boolean = false,
) {
    fun event(id: String): Event? = savedEvents[id] ?: events.firstOrNull { it.id == id }
}
