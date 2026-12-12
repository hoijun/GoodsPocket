package goods.pocket.app.presentation.notifications

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import goods.pocket.app.domain.notification.NotificationGateway
import goods.pocket.app.domain.notification.NotificationPermission
import goods.pocket.app.domain.notification.NotificationPreferences
import goods.pocket.app.domain.notification.NotificationPreferencesRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.withLock

/** Save, retry and acknowledgment state belongs to one notification settings screen. */
class NotificationSettingsViewModel(
    private val repository: NotificationPreferencesRepository,
    private val gateway: NotificationGateway,
    private val runtime: NotificationRuntime,
    scope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate),
) : ViewModel(scope) {
    private val editor = MutableStateFlow(EditorState())
    private var draftRevision = 0L
    private var pendingSave: PendingSave? = null
    val state: StateFlow<NotificationSettingsUiState> = combine(runtime.state, editor) {
            runtime,
            editor,
        ->
        NotificationSettingsUiState(
            preferences = runtime.preferences,
            permission = runtime.permission,
            hasLoaded = runtime.hasLoaded,
            isSaving = editor.isSaving,
            hasLoadFailure = runtime.hasLoadFailure,
            hasSaveFailure = editor.hasSaveFailure,
            hasSyncFailure = runtime.hasSyncFailure,
            scheduledCount = runtime.scheduledCount,
            totalReminderCount = runtime.totalReminderCount,
            schedulingLimit = runtime.schedulingLimit,
            saveRevision = editor.saveRevision,
        )
    }.stateIn(viewModelScope, SharingStarted.Eagerly, NotificationSettingsUiState())

    init {
        viewModelScope.launch {
            runtime.state.collect { result ->
                val pending = pendingSave ?: return@collect
                if (!pending.hasWritten) return@collect
                when {
                    result.syncRevision > pending.afterRevision &&
                        result.synchronizedPreferences == pending.preferences -> {
                        pendingSave = null
                        editor.update {
                            it.copy(isSaving = false, saveRevision = it.saveRevision + 1)
                        }
                    }
                    result.syncAttempt > pending.afterAttempt &&
                        (result.hasLoadFailure || result.hasSyncFailure) -> {
                        editor.update { it.copy(isSaving = false) }
                    }
                }
            }
        }
    }

    fun savePreferences(preferences: NotificationPreferences) {
        if (!runtime.state.value.hasLoaded || editor.value.isSaving) return
        pendingSave = null
        editor.update { it.copy(isSaving = true, hasSaveFailure = false) }
        val submittedRevision = draftRevision
        viewModelScope.launch { persist(preferences, submittedRevision) }
    }

    fun onDraftChanged() {
        // A queued edit can arrive while the write is still waiting for the runtime lock.
        draftRevision++
        if (pendingSave?.hasWritten != true) return
        clearPendingSave()
    }

    fun retrySave() {
        if (editor.value.isSaving) return
        val pending = pendingSave ?: return
        if (pending.hasWritten) {
            retrySync()
        } else {
            savePreferences(pending.preferences)
        }
    }

    fun retryLoad() = runtime.retryLoad()

    fun retrySync() {
        pendingSave?.takeIf { it.hasWritten }?.let {
            pendingSave = it.copy(afterAttempt = runtime.state.value.syncAttempt)
            editor.update { state -> state.copy(isSaving = true) }
        }
        runtime.requestSync()
    }

    fun openSystemSettings() = gateway.openSystemSettings()

    private suspend fun persist(preferences: NotificationPreferences, submittedRevision: Long) {
        try {
            runtime.operations.withLock {
                val state = runtime.state.value
                val pending = PendingSave(
                    preferences = preferences,
                    hasWritten = false,
                    afterRevision = state.syncRevision,
                    afterAttempt = state.syncAttempt,
                )
                pendingSave = pending
                require(preferences.isValid)
                if (!requestPermissionIfNeeded(current = state.preferences, next = preferences)) {
                    clearPendingSave()
                    return@withLock
                }
                repository.update(preferences)
                if (submittedRevision == draftRevision) {
                    pendingSave = pending.copy(hasWritten = true)
                } else {
                    clearPendingSave()
                }
                runtime.committedPreferences = preferences
                runtime.mutableState.update { it.copy(preferences = preferences) }
                val previous = state.preferences
                val disabledKind = (previous.eventsEnabled && !preferences.eventsEnabled) ||
                    (previous.reservationsEnabled && !preferences.reservationsEnabled)
                // A partial opt-out must reach the platform even if the next read is delayed.
                if (previous == preferences || (preferences.isEnabled && disabledKind)) {
                    runtime.requestSync()
                } else if (runtime.state.value.hasLoadFailure) {
                    runtime.retryLoad()
                }
            }
        } catch (exception: CancellationException) {
            throw exception
        } catch (_: Exception) {
            editor.update { it.copy(isSaving = false, hasSaveFailure = true) }
        }
    }

    private fun clearPendingSave() {
        pendingSave = null
        editor.update { it.copy(isSaving = false) }
    }

    private suspend fun requestPermissionIfNeeded(
        current: NotificationPreferences,
        next: NotificationPreferences,
    ): Boolean {
        val permission = gateway.permission()
        runtime.mutableState.update { it.copy(permission = permission) }
        val enablesNewKind = (next.reservationsEnabled && !current.reservationsEnabled) ||
            (next.eventsEnabled && !current.eventsEnabled)
        val needsFirstRequest = next.isEnabled && permission == NotificationPermission.NOT_REQUESTED
        if (!enablesNewKind && !needsFirstRequest) return true

        val requested = gateway.requestPermission()
        runtime.mutableState.update { it.copy(permission = requested) }
        return requested == NotificationPermission.GRANTED
    }

    private data class EditorState(
        val isSaving: Boolean = false,
        val hasSaveFailure: Boolean = false,
        val saveRevision: Int = 0,
    )

    private data class PendingSave(
        val preferences: NotificationPreferences,
        val hasWritten: Boolean,
        val afterRevision: Long,
        val afterAttempt: Long,
    )
}
