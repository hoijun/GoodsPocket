package goods.pocket.app.presentation.events.editor

import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.listSaver
import goods.pocket.app.domain.event.EventType

internal val EventDraftSaver: Saver<EventDraft, Any> = listSaver(
    save = {
        listOf(
            it.title,
            it.targetDate,
            it.eventType.name,
            it.locationOrStore,
            it.memo,
            it.relatedEntryId.orEmpty(),
        )
    },
    restore = {
        EventDraft(
            title = it[0],
            targetDate = it[1],
            eventType = EventType.valueOf(it[2]),
            locationOrStore = it.getOrNull(3).orEmpty(),
            memo = it.getOrNull(4).orEmpty(),
            relatedEntryId = it.getOrNull(5)?.takeIf(String::isNotBlank),
        )
    },
)
