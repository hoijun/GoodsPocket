package goods.pocket.app.presentation.notifications

import goods.pocket.app.domain.notification.NotificationPermission
import goods.pocket.app.domain.notification.NotificationPreferences
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.sync.Mutex

/** Shared native-operation ordering and synchronization results; owns no editor or coroutine scope. */
class NotificationRuntime {
    internal val operations = Mutex()
    internal val requests = Channel<NotificationRuntimeRequest>(Channel.UNLIMITED)
    internal val mutableState = MutableStateFlow(NotificationRuntimeState())
    val state: StateFlow<NotificationRuntimeState> = mutableState.asStateFlow()

    // The platform can finish scheduling before the database emits a saved change.
    private var awaitingObservation = false
    internal var pendingSync: NotificationPreferences? = null

    internal fun preferencesSaved(preferences: NotificationPreferences) {
        val previous = state.value.preferences
        if (previous != preferences) awaitingObservation = true
        pendingSync = preferences
        mutableState.update { it.copy(preferences = preferences) }

        val disabledKind = (previous.eventsEnabled && !preferences.eventsEnabled) ||
            (previous.reservationsEnabled && !preferences.reservationsEnabled)
        // Opt-outs need no fresh data. Saving unchanged values produces no new input.
        if (!preferences.isEnabled || previous == preferences || disabledKind) {
            requestSync()
        } else if (state.value.hasLoadFailure) {
            retryLoad()
        }
    }

    internal fun preferencesObserved(preferences: NotificationPreferences) {
        val previous = state.value
        if (awaitingObservation && preferences != previous.preferences) return
        awaitingObservation = false
        mutableState.update {
            it.copy(preferences = preferences, hasLoaded = true, hasLoadFailure = false)
        }
        val changed = !previous.hasLoaded || previous.preferences != preferences
        if (changed && !preferences.isEnabled) requestSync()
    }

    fun retryLoad() {
        requests.trySend(NotificationRuntimeRequest.RELOAD)
    }

    internal fun requestSync() {
        requests.trySend(NotificationRuntimeRequest.SYNC)
    }
}

data class NotificationRuntimeState(
    val preferences: NotificationPreferences = NotificationPreferences(),
    val permission: NotificationPermission = NotificationPermission.NOT_REQUESTED,
    val hasLoaded: Boolean = false,
    val hasLoadFailure: Boolean = false,
    val hasSyncFailure: Boolean = false,
    val scheduledCount: Int = 0,
    val totalReminderCount: Int = 0,
    val schedulingLimit: Int = 0,
    val syncRevision: Long = 0,
    val syncAttempt: Long = 0,
    val synchronizedPreferences: NotificationPreferences? = null,
    val openProblem: NotificationOpenProblem = NotificationOpenProblem.NONE,
)

internal enum class NotificationRuntimeRequest { RELOAD, SYNC }

enum class NotificationOpenProblem { NONE, MISSING, FAILED }
