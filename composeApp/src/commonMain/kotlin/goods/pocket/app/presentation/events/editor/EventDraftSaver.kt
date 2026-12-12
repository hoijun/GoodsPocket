package goods.pocket.app.presentation.events.editor

import androidx.compose.runtime.saveable.Saver
import goods.pocket.app.domain.event.EventType

internal val EventDraftSaver: Saver<EventDraft, Any> = Saver(
    save = {
        arrayListOf(
            it.title,
            it.targetDate,
            it.eventType.name,
            it.locationOrStore,
            it.memo,
            it.relatedEntryId.orEmpty(),
        )
    },
    restore = restore@{ saved ->
        if (saved !is List<*> || saved.size !in 3..6) return@restore null
        val fields = saved.map { it as? String ?: return@restore null }
        val eventType = EventType.entries.firstOrNull { it.name == fields[2] }
            ?: return@restore null
        EventDraft(
            title = fields[0],
            targetDate = fields[1],
            eventType = eventType,
            locationOrStore = fields.getOrNull(3).orEmpty(),
            memo = fields.getOrNull(4).orEmpty(),
            relatedEntryId = fields.getOrNull(5)?.takeIf(String::isNotBlank),
        )
    },
)
