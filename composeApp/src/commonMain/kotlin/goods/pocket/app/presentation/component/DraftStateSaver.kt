package goods.pocket.app.presentation.component

import androidx.compose.runtime.MutableState
import androidx.compose.runtime.State
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.Saver

/** Restored positional state can outlive a dismissed editor that never finished loading. */
internal fun <T : Any> Saver<T, Any>.draftStateSaver(
    targetId: String,
    visitKey: String,
): Saver<MutableState<T>, Any> {
    val draftSaver = this
    return Saver(
        save = { state ->
            with(draftSaver) { save(state.value) }?.let { arrayListOf(targetId, visitKey, it) }
        },
        restore = restore@{ raw ->
            if (raw !is List<*> || raw.size != 3 || raw[0] != targetId || raw[1] != visitKey) {
                return@restore null
            }
            draftSaver.restore(raw[2] ?: return@restore null)?.let { mutableStateOf(it) }
        },
    )
}

// Quick add already has a keyed composition. Keep its existing state representation.
internal fun <T : Any> Saver<T, Any>.quickAddStateSaver(): Saver<MutableState<T>, Any> {
    val draftSaver = this
    return Saver(
        save = { state ->
            with(draftSaver) { save(state.value) }?.let { mutableStateOf(it) }
        },
        restore = restore@{ raw ->
            val fields = (raw as? State<*>)?.value ?: return@restore null
            draftSaver.restore(fields)?.let { mutableStateOf(it) }
        },
    )
}
