package goods.pocket.app.presentation.events

import goods.pocket.app.domain.event.Event
import goods.pocket.app.domain.event.EventType
import kotlinx.datetime.LocalDate

internal class EventJournalOverview(val headlineMonth: String, visibleEvents: List<Event>) {
    val visibleCount: Int = visibleEvents.size
    val featuredEvent: Event? = visibleEvents.firstOrNull()
    val timelineEvents: List<Event> = visibleEvents.drop(1)
}

internal fun buildEventJournalOverview(
    events: List<Event>,
    selectedType: EventType?,
    currentDate: String,
): EventJournalOverview {
    val today = currentDate.journalDateOrNull()
    val upcoming = mutableListOf<DatedEvent>()
    val past = mutableListOf<DatedEvent>()
    val undated = mutableListOf<Event>()
    for (event in events) {
        if (selectedType != null && event.eventType != selectedType) continue
        val date = event.targetDate.journalDateOrNull()
        when {
            date == null -> undated.add(event)
            today != null && date < today -> past.add(DatedEvent(event, date))
            else -> upcoming.add(DatedEvent(event, date))
        }
    }

    upcoming.sortBy { it.date }
    past.sortByDescending { it.date }
    return EventJournalOverview(
        headlineMonth = today?.let {
            "${it.year}.${(it.month.ordinal + 1).toString().padStart(2, '0')}"
        }.orEmpty(),
        visibleEvents = buildList {
            upcoming.mapTo(this) { it.event }
            past.mapTo(this) { it.event }
            addAll(undated)
        },
    )
}

private data class DatedEvent(val event: Event, val date: LocalDate)

private fun String.journalDateOrNull(): LocalDate? =
    LocalDate.Formats.ISO.parseOrNull(replace('.', '-'))
