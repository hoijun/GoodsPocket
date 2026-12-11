package goods.pocket.app.presentation.notifications

import goods.pocket.app.domain.notification.NotificationPermission
import goods.pocket.app.domain.notification.NotificationPreferences
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex

/** Shared native-operation ordering and synchronization results; owns no editor or coroutine scope. */
class NotificationRuntime {
    internal val operations = Mutex()
    internal val requests = Channel<NotificationRuntimeRequest>(Channel.UNLIMITED)
    internal val mutableState = MutableStateFlow(NotificationRuntimeState())
    val state: StateFlow<NotificationRuntimeState> = mutableState.asStateFlow()

    // A committed preference change must not be replaced by an older observation.
    internal var committedPreferences: NotificationPreferences? = null

    fun retryLoad() {
        requests.trySend(NotificationRuntimeRequest.RELOAD)
    }

    fun retrySync() {
        requests.trySend(NotificationRuntimeRequest.SYNC)
    }

    fun refresh() {
        requests.trySend(NotificationRuntimeRequest.REFRESH)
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

internal enum class NotificationRuntimeRequest { RELOAD, SYNC, REFRESH }

enum class NotificationOpenProblem { NONE, MISSING, FAILED }
