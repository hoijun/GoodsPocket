package goods.pocket.app.presentation.notifications

import goods.pocket.app.domain.notification.NotificationPermission
import goods.pocket.app.domain.notification.NotificationPreferences
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.sync.Mutex

/** 두 ViewModel의 네이티브 작업 순서와 동기화 결과만 공유한다. */
class NotificationRuntime {
    internal val operations = Mutex()
    internal val requests = Channel<NotificationRuntimeRequest>(Channel.UNLIMITED)
    private val _state = MutableStateFlow(NotificationRuntimeState())
    val state: StateFlow<NotificationRuntimeState> = _state.asStateFlow()

    // 저장 결과가 DB에서 관찰되기 전에 플랫폼 예약이 끝날 수 있다.
    private var awaitingObservation = false
    internal var pendingSync: NotificationPreferences? = null
        private set

    internal fun setSchedulingLimit(limit: Int) {
        _state.update { it.copy(schedulingLimit = limit) }
    }

    internal fun setPermission(permission: NotificationPermission) {
        _state.update { it.copy(permission = permission) }
    }

    internal fun setOpenProblem(problem: NotificationOpenProblem) {
        _state.update { it.copy(openProblem = problem) }
    }

    internal fun loadFailed() {
        _state.update {
            it.copy(
                hasLoadFailure = true,
                syncAttempt = it.syncAttempt + 1,
                hasSyncFailure = it.hasSyncFailure || pendingSync != null,
            )
        }
    }

    internal fun syncFailed() {
        _state.update { it.copy(hasSyncFailure = true, syncAttempt = it.syncAttempt + 1) }
    }

    internal fun kindCancelled(remaining: Int) {
        _state.update { it.copy(scheduledCount = remaining, totalReminderCount = remaining) }
    }

    internal fun syncSucceeded(
        preferences: NotificationPreferences,
        scheduled: Int,
        total: Int,
        limit: Int,
    ) {
        pendingSync = null
        _state.update {
            it.copy(
                hasSyncFailure = false,
                scheduledCount = scheduled,
                totalReminderCount = total,
                schedulingLimit = limit,
                syncRevision = it.syncRevision + 1,
                syncAttempt = it.syncAttempt + 1,
                synchronizedPreferences = preferences,
            )
        }
    }

    internal fun preferencesSaved(preferences: NotificationPreferences) {
        val previous = state.value.preferences

        if (previous != preferences) awaitingObservation = true
        pendingSync = preferences
        _state.update { it.copy(preferences = preferences) }

        val disabledKind = (previous.eventsEnabled && !preferences.eventsEnabled) ||
            (previous.reservationsEnabled && !preferences.reservationsEnabled)

        // 알림 해제나 같은 값 저장은 새 입력을 기다릴 필요가 없다.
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
        _state.update {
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

internal fun reportNotificationFailure(operation: String, failure: Exception) {
    // 시스템 예외 메시지에는 알림 본문이 포함될 수 있어 원인 유형만 남긴다.
    val causes = generateSequence<Throwable>(failure) { it.cause }
        .joinToString(" -> ") { it::class.simpleName.orEmpty() }

    println("Notification $operation failed ($causes)")
}

internal enum class NotificationRuntimeRequest { RELOAD, SYNC }

enum class NotificationOpenProblem { NONE, MISSING, FAILED }
