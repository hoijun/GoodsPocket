package goods.pocket.app.presentation.notifications

import androidx.compose.runtime.MutableState
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.Saver
import goods.pocket.app.domain.notification.NotificationPreferences

internal data class NotificationDraft(
    val reservationsEnabled: Boolean,
    val eventsEnabled: Boolean,
    val dayBefore: Boolean,
    val dayOf: Boolean,
    val hourText: String,
    val minuteText: String,
) {
    val hour: Int? get() = hourText.timeValue(23)
    val minute: Int? get() = minuteText.timeValue(59)

    constructor(preferences: NotificationPreferences) : this(
        reservationsEnabled = preferences.reservationsEnabled,
        eventsEnabled = preferences.eventsEnabled,
        dayBefore = preferences.dayBefore,
        dayOf = preferences.dayOf,
        hourText = preferences.hour.toString(),
        minuteText = preferences.minute.toString(),
    )
}

// Only user edits are saved. An untouched form follows the first loaded preferences.
internal val NotificationDraftSaver: Saver<MutableState<NotificationDraft?>, Any> = Saver(
    save = { state ->
        state.value?.let { draft ->
            arrayListOf(
                draft.reservationsEnabled,
                draft.eventsEnabled,
                draft.dayBefore,
                draft.dayOf,
                draft.hourText,
                draft.minuteText,
            )
        }
    },
    restore = restore@{ raw ->
        if (raw !is List<*> || raw.size != 6) return@restore null
        val hour = raw[4] as? String ?: return@restore null
        val minute = raw[5] as? String ?: return@restore null
        val draft = NotificationDraft(
            reservationsEnabled = raw[0] as? Boolean ?: return@restore null,
            eventsEnabled = raw[1] as? Boolean ?: return@restore null,
            dayBefore = raw[2] as? Boolean ?: return@restore null,
            dayOf = raw[3] as? Boolean ?: return@restore null,
            hourText = hour,
            minuteText = minute,
        )
        if (hour.isNotEmpty() && draft.hour == null) return@restore null
        if (minute.isNotEmpty() && draft.minute == null) return@restore null
        mutableStateOf<NotificationDraft?>(draft)
    },
)

private fun String.timeValue(max: Int): Int? =
    toIntOrNull()?.takeIf { it in 0..max && all(Char::isDigit) }
