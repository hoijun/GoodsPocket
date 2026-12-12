package goods.pocket.app.presentation.notifications

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import goods.pocket.app.domain.collection.CollectionEntry
import goods.pocket.app.domain.collection.CollectionRepository
import goods.pocket.app.domain.event.Event
import goods.pocket.app.domain.event.EventRepository
import goods.pocket.app.domain.notification.BuildReminderPlanUseCase
import goods.pocket.app.domain.notification.NotificationGateway
import goods.pocket.app.domain.notification.NotificationPermission
import goods.pocket.app.domain.notification.NotificationPreferences
import goods.pocket.app.domain.notification.NotificationPreferencesRepository
import goods.pocket.app.domain.notification.ReminderKind
import goods.pocket.app.domain.notification.ReminderMessages
import goods.pocket.app.domain.notification.ReminderTarget
import goods.pocket.app.domain.service.AppClock
import goods.pocket.app.domain.settings.SettingsRepository
import kotlin.coroutines.cancellation.CancellationException
import kotlin.time.Instant
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.selects.select
import kotlinx.coroutines.sync.withLock
import kotlinx.datetime.TimeZone

class NotificationViewModel(
    private val preferencesRepository: NotificationPreferencesRepository,
    private val collection: CollectionRepository,
    private val events: EventRepository,
    private val settings: SettingsRepository,
    private val gateway: NotificationGateway,
    private val clock: AppClock,
    private val runtime: NotificationRuntime = NotificationRuntime(),
    scope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate),
) : ViewModel(scope) {
    private val _state = runtime.mutableState
    val state: StateFlow<NotificationRuntimeState> = runtime.state
    private val _pendingOpen = MutableStateFlow<ReminderTarget?>(null)
    val pendingOpen: StateFlow<ReminderTarget?> = _pendingOpen.asStateFlow()
    private val messages = MutableStateFlow<LocalizedMessages?>(null)
    private val latestInput = MutableStateFlow<ReminderInput?>(null)
    private val synchronizationRequests = Channel<Unit>(Channel.CONFLATED)
    private var observation: Job? = null

    init {
        _state.update { it.copy(schedulingLimit = gateway.schedulingLimit) }
        viewModelScope.launch {
            while (true) {
                select<Unit> {
                    runtime.requests.onReceive { request ->
                        when (request) {
                            NotificationRuntimeRequest.RELOAD -> startObservation()
                            NotificationRuntimeRequest.SYNC,
                            NotificationRuntimeRequest.REFRESH,
                            -> {
                                if (_state.value.hasLoadFailure) startObservation()
                                synchronize()
                            }
                        }
                    }
                    synchronizationRequests.onReceive { synchronize() }
                }
            }
        }
        startObservation()
        viewModelScope.launch {
            try {
                gateway.openedTargets.collect { target ->
                    _pendingOpen.value = target
                    _state.update { it.copy(openProblem = NotificationOpenProblem.NONE) }
                }
            } catch (exception: CancellationException) {
                throw exception
            } catch (_: Exception) {
                _state.update { it.copy(openProblem = NotificationOpenProblem.FAILED) }
            }
        }
    }

    fun setMessages(languageCode: String, messages: ReminderMessages) {
        this.messages.value = LocalizedMessages(languageCode, messages)
    }

    fun retryLoad() = runtime.retryLoad()

    fun retrySync() = runtime.retrySync()

    fun refresh() = runtime.refresh()

    suspend fun resolvePendingOpen(): ReminderTarget? {
        val target = _pendingOpen.value ?: return null
        return try {
            val exists = when (target.kind) {
                ReminderKind.RESERVATION -> collection.getEntry(target.id)?.let {
                    it.canceledAt ==
                        null
                } ==
                    true
                ReminderKind.EVENT -> events.getEvents().any { it.id == target.id }
            }
            if (exists) {
                if (_pendingOpen.compareAndSet(target, null)) {
                    _state.update { it.copy(openProblem = NotificationOpenProblem.NONE) }
                    target
                } else {
                    null
                }
            } else {
                if (_pendingOpen.compareAndSet(target, null)) {
                    _state.update { it.copy(openProblem = NotificationOpenProblem.MISSING) }
                }
                null
            }
        } catch (exception: CancellationException) {
            throw exception
        } catch (_: Exception) {
            if (_pendingOpen.value == target) {
                _state.update { it.copy(openProblem = NotificationOpenProblem.FAILED) }
            }
            null
        }
    }

    fun dismissOpenProblem() {
        _state.update { it.copy(openProblem = NotificationOpenProblem.NONE) }
    }

    fun discardPendingOpen() {
        _pendingOpen.value = null
        dismissOpenProblem()
    }

    private fun startObservation() {
        observation?.cancel()
        latestInput.value = null
        observation = viewModelScope.launch {
            try {
                combine(
                    preferencesRepository.observe(),
                    settings.observePreferences(),
                    messages,
                ) { preferences, appPrefs, localized ->
                    ObservationSettings(
                        preferences = preferences,
                        messages = localized?.takeIf {
                            preferences.isEnabled() && it.languageCode == appPrefs.languageCode
                        }?.messages,
                    )
                }.distinctUntilChanged().collectLatest { configuration ->
                    latestInput.value = null
                    _state.update {
                        it.copy(
                            preferences = configuration.preferences,
                            hasLoaded = true,
                            hasLoadFailure = false,
                        )
                    }
                    val copy = configuration.messages
                    // Clearing all schedules requires neither localized text nor collection data.
                    if (copy == null) {
                        acceptInput(
                            ReminderInput(
                                emptyList(),
                                emptyList(),
                                configuration.preferences,
                                copy,
                            ),
                        )
                    } else {
                        combine(collection.observeAllEntries(), events.observeEvents()) {
                                entries,
                                eventList,
                            ->
                            ReminderInput(entries, eventList, configuration.preferences, copy)
                        }.conflate().collect(::acceptInput)
                    }
                }
            } catch (exception: CancellationException) {
                throw exception
            } catch (_: Exception) {
                latestInput.value = null
                _state.update {
                    it.copy(
                        hasLoadFailure = true,
                        syncAttempt = it.syncAttempt + 1,
                        hasSyncFailure = it.hasSyncFailure || runtime.committedPreferences != null,
                    )
                }
            }
        }
    }

    private fun acceptInput(input: ReminderInput) {
        latestInput.value = input
        synchronizationRequests.trySend(Unit)
    }

    private suspend fun synchronize() = runtime.operations.withLock {
        val committed = runtime.committedPreferences
        val input = latestInput.value ?: return@withLock
        if (committed != null && committed != input.preferences) return@withLock
        try {
            if (input.preferences.isEnabled() && input.messages == null) {
                // Removing a kind needs no translated text. Keep the other native requests intact.
                cancelDisabledKind(input.preferences)
                if (committed != null) reportSyncFailure()
                return@withLock
            }
            val permission = gateway.permission()
            _state.update { it.copy(permission = permission) }
            val plan = if (input.messages != null) {
                BuildReminderPlanUseCase()(
                    entries = input.entries,
                    events = input.events,
                    preferences = input.preferences,
                    messages = input.messages,
                    now = Instant.parse(clock.currentTimestamp()),
                    timeZone = TimeZone.of(gateway.timeZoneId()),
                )
            } else {
                emptyList()
            }
            val desired = if (permission == NotificationPermission.GRANTED) {
                plan.take(gateway.schedulingLimit.coerceAtLeast(0))
            } else {
                emptyList()
            }
            gateway.replaceScheduled(desired)
            if (runtime.committedPreferences == input.preferences) {
                runtime.committedPreferences = null
            }
            _state.update {
                it.copy(
                    hasSyncFailure = false,
                    scheduledCount = desired.size,
                    totalReminderCount = plan.size,
                    schedulingLimit = gateway.schedulingLimit,
                    syncRevision = it.syncRevision + 1,
                    syncAttempt = it.syncAttempt + 1,
                    synchronizedPreferences = input.preferences,
                )
            }
        } catch (exception: CancellationException) {
            throw exception
        } catch (_: Exception) {
            reportSyncFailure()
        }
    }

    private suspend fun cancelDisabledKind(preferences: NotificationPreferences) {
        val disabled = when {
            !preferences.eventsEnabled -> ReminderKind.EVENT
            !preferences.reservationsEnabled -> ReminderKind.RESERVATION
            else -> return
        }
        val remaining = gateway.cancelScheduled(disabled)
        _state.update { it.copy(scheduledCount = remaining, totalReminderCount = remaining) }
    }

    private fun reportSyncFailure() {
        _state.update { it.copy(hasSyncFailure = true, syncAttempt = it.syncAttempt + 1) }
    }

    private data class LocalizedMessages(val languageCode: String, val messages: ReminderMessages)
    private data class ObservationSettings(
        val preferences: NotificationPreferences,
        val messages: ReminderMessages?,
    )
    private data class ReminderInput(
        val entries: List<CollectionEntry>,
        val events: List<Event>,
        val preferences: NotificationPreferences,
        val messages: ReminderMessages?,
    )
}

private fun NotificationPreferences.isEnabled(): Boolean = reservationsEnabled || eventsEnabled
