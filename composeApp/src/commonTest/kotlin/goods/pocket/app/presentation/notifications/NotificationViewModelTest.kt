@file:OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)

package goods.pocket.app.presentation.notifications

import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import goods.pocket.app.data.InMemoryCollectionRepository
import goods.pocket.app.domain.collection.CollectionEntry
import goods.pocket.app.domain.collection.CollectionEntryStatus
import goods.pocket.app.domain.collection.CollectionRepository
import goods.pocket.app.domain.event.Event
import goods.pocket.app.domain.event.EventRepository
import goods.pocket.app.domain.event.EventType
import goods.pocket.app.domain.notification.NotificationFailure
import goods.pocket.app.domain.notification.NotificationGateway
import goods.pocket.app.domain.notification.NotificationPermission
import goods.pocket.app.domain.notification.NotificationPreferences
import goods.pocket.app.domain.notification.NotificationPreferencesRepository
import goods.pocket.app.domain.notification.ReminderKind
import goods.pocket.app.domain.notification.ReminderMessages
import goods.pocket.app.domain.notification.ReminderTarget
import goods.pocket.app.domain.notification.ScheduledReminder
import goods.pocket.app.domain.service.AppClock
import goods.pocket.app.domain.settings.AppPreference
import goods.pocket.app.domain.settings.SettingsRepository
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotSame
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.cancel
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest

class NotificationViewModelTest {
    @Test
    fun observationFailureDoesNotUnlockDismissalDuringAnActiveWrite() = runTest {
        val fixture = Fixture(backgroundScope)
        runCurrent()
        val gate = CompletableDeferred<Unit>()
        val started = CompletableDeferred<Unit>()
        fixture.preferences.writeGate = gate
        fixture.preferences.writeStarted = started
        fixture.editor.savePreferences(enabled)
        runCurrent()
        assertTrue(started.isCompleted)
        fixture.preferences.failReads.value = true
        runCurrent()
        assertTrue(fixture.holder.state.value.hasLoadFailure)
        assertTrue(fixture.editor.state.value.isSaving)
        fixture.preferences.failReads.value = false
        gate.complete(Unit)
        runCurrent()
        assertEquals(1, fixture.editor.state.value.saveRevision)
        assertFalse(fixture.editor.state.value.isSaving)
        assertEquals(1, fixture.preferences.writes)
    }

    @Test
    fun editsAfterFailedSyncPreventOldSaveFromClosingTheSheet() = runTest {
        val fixture = Fixture(backgroundScope)
        runCurrent()
        fixture.gateway.syncFailures = 1
        fixture.editor.savePreferences(enabled)
        runCurrent()
        assertTrue(fixture.editor.state.value.hasSyncFailure)
        fixture.editor.onDraftChanged()
        fixture.editor.retrySync()
        runCurrent()
        assertFalse(fixture.editor.state.value.hasSyncFailure)
        assertEquals(0, fixture.editor.state.value.saveRevision)
        assertEquals(1, fixture.preferences.writes)

        fixture.editor.savePreferences(enabled.copy(hour = 19))
        runCurrent()
        assertEquals(1, fixture.editor.state.value.saveRevision)
        assertEquals(2, fixture.preferences.writes)
        assertEquals(19, fixture.editor.state.value.preferences.hour)
    }

    @Test
    fun editDuringWriteKeepsDismissalLockedUntilCommitButDoesNotCloseNewDraft() = runTest {
        val fixture = Fixture(backgroundScope)
        runCurrent()
        val gate = CompletableDeferred<Unit>()
        fixture.preferences.writeGate = gate
        fixture.editor.savePreferences(enabled)
        runCurrent()
        fixture.editor.onDraftChanged()
        runCurrent()
        assertTrue(fixture.editor.state.value.isSaving)
        gate.complete(Unit)
        runCurrent()
        assertFalse(fixture.editor.state.value.isSaving)
        assertEquals(0, fixture.editor.state.value.saveRevision)
        assertEquals(enabled, fixture.preferences.stored.value)
        assertEquals(2, fixture.gateway.scheduled.size)

        val edited = enabled.copy(hour = 19)
        fixture.editor.savePreferences(edited)
        runCurrent()
        assertEquals(edited, fixture.preferences.stored.value)
        assertEquals(2, fixture.preferences.writes)
        assertEquals(1, fixture.editor.state.value.saveRevision)
    }

    @Test
    fun editDuringSyncRetryUnlocksDismissalAndKeepsTheNewDraftOpen() = runTest {
        val fixture = Fixture(backgroundScope)
        runCurrent()
        fixture.gateway.syncFailures = 1
        fixture.editor.savePreferences(enabled)
        runCurrent()
        assertTrue(fixture.editor.state.value.hasSyncFailure)

        val gate = CompletableDeferred<Unit>()
        fixture.gateway.replacementGate = gate
        fixture.editor.retrySync()
        runCurrent()
        assertTrue(fixture.editor.state.value.isSaving)
        fixture.editor.onDraftChanged()
        runCurrent()
        assertFalse(fixture.editor.state.value.isSaving)
        gate.complete(Unit)
        runCurrent()
        assertFalse(fixture.editor.state.value.hasSyncFailure)
        assertFalse(fixture.editor.state.value.isSaving)
        assertEquals(0, fixture.editor.state.value.saveRevision)
        assertEquals(1, fixture.preferences.writes)
        fixture.editor.savePreferences(enabled.copy(hour = 19))
        runCurrent()
        assertEquals(1, fixture.editor.state.value.saveRevision)
        assertEquals(19, fixture.editor.state.value.preferences.hour)
    }

    @Test
    fun missingLocalizedMessagesUnlockSaveAndRecoverWithoutAnotherWrite() = runTest {
        val fixture = Fixture(backgroundScope)
        runCurrent()
        val before = fixture.gateway.replacements
        fixture.settings.stored.value = AppPreference(languageCode = "en")
        runCurrent()
        fixture.editor.savePreferences(enabled)
        runCurrent()
        assertTrue(fixture.editor.state.value.hasSyncFailure)
        assertFalse(fixture.editor.state.value.isSaving)
        assertEquals(enabled, fixture.preferences.stored.value)
        fixture.editor.retrySync()
        runCurrent()
        assertFalse(fixture.editor.state.value.isSaving)
        fixture.holder.refresh()
        runCurrent()
        assertEquals(0, fixture.editor.state.value.saveRevision)
        assertEquals(before, fixture.gateway.replacements)

        fixture.holder.setMessages("en", messages.copy(reservationTitle = "English reservation"))
        runCurrent()
        assertEquals(1, fixture.preferences.writes)
        assertEquals(1, fixture.editor.state.value.saveRevision)
        assertFalse(fixture.editor.state.value.hasSyncFailure)
        assertEquals(2, fixture.gateway.scheduled.size)
        assertTrue(fixture.gateway.scheduled.all { it.title == "English reservation" })
    }

    @Test
    fun newSaveIsNotAcknowledgedByAnEarlierBackgroundRecovery() = runTest {
        val fixture = Fixture(backgroundScope)
        runCurrent()
        fixture.gateway.syncFailures = 1
        fixture.editor.savePreferences(enabled)
        runCurrent()
        val gate = CompletableDeferred<Unit>()
        val started = CompletableDeferred<Unit>()
        fixture.gateway.replacementStarted = started
        fixture.gateway.replacementGate = gate
        fixture.holder.refresh()
        runCurrent()
        assertTrue(started.isCompleted)
        fixture.editor.savePreferences(enabled.copy(hour = 11))
        gate.complete(Unit)
        runCurrent()
        assertEquals(1, fixture.editor.state.value.saveRevision)
        assertEquals(2, fixture.preferences.writes)
        assertTrue(fixture.gateway.scheduled.all { it.hour == 11 })
    }

    @Test
    fun closingFailedSaveDoesNotAcknowledgeItIntoTheNextEditor() = runTest {
        val fixture = Fixture(backgroundScope)
        runCurrent()
        fixture.gateway.syncFailures = 1
        fixture.editor.savePreferences(enabled)
        runCurrent()
        assertTrue(fixture.holder.state.value.hasSyncFailure)
        fixture.closeEditor()
        fixture.holder.refresh()
        runCurrent()
        assertEquals(0, fixture.editor.state.value.saveRevision)
        assertEquals(1, fixture.preferences.writes)
        assertEquals(2, fixture.gateway.scheduled.size)
    }

    @Test
    fun endingEditorDuringBackgroundRecoveryDiscardsItsLateSaveAcknowledgment() = runTest {
        val fixture = Fixture(backgroundScope)
        runCurrent()
        fixture.gateway.syncFailures = 1
        fixture.editor.savePreferences(enabled)
        runCurrent()
        val started = CompletableDeferred<Unit>()
        val gate = CompletableDeferred<Unit>()
        fixture.gateway.replacementStarted = started
        fixture.gateway.replacementGate = gate
        fixture.holder.refresh()
        runCurrent()
        assertTrue(started.isCompleted)
        fixture.closeEditor()
        gate.complete(Unit)
        runCurrent()
        assertEquals(0, fixture.editor.state.value.saveRevision)
        assertFalse(fixture.holder.state.value.hasSyncFailure)
    }

    @Test
    fun restoredEnabledPreferencesCanRequestPermissionOnExplicitSave() = runTest {
        val fixture = Fixture(backgroundScope, initial = enabled)
        fixture.gateway.currentPermission = NotificationPermission.NOT_REQUESTED
        runCurrent()
        assertEquals(0, fixture.gateway.requests)
        assertTrue(fixture.gateway.scheduled.isEmpty())
        fixture.editor.savePreferences(enabled.copy(hour = 10))
        runCurrent()
        assertEquals(1, fixture.gateway.requests)
        assertEquals(NotificationPermission.GRANTED, fixture.holder.state.value.permission)
        assertEquals(2, fixture.gateway.scheduled.size)
        assertEquals(1, fixture.editor.state.value.saveRevision)
    }

    @Test
    fun disabledDefaultsNeverRequestPermissionAndDenyingEnableDoesNotPersist() = runTest {
        val fixture = Fixture(backgroundScope)
        runCurrent()
        assertTrue(fixture.holder.state.value.hasLoaded)
        assertEquals(0, fixture.gateway.requests)
        fixture.gateway.requestResult = NotificationPermission.DENIED
        fixture.editor.savePreferences(enabled)
        runCurrent()
        assertEquals(1, fixture.gateway.requests)
        assertEquals(0, fixture.preferences.writes)
        assertFalse(fixture.holder.state.value.preferences.reservationsEnabled)
        assertEquals(NotificationPermission.DENIED, fixture.holder.state.value.permission)
        assertEquals(0, fixture.editor.state.value.saveRevision)
        assertFalse(fixture.editor.state.value.isSaving)
    }

    @Test
    fun schedulingRetryAfterSuccessfulWriteNeverWritesPreferencesAgain() = runTest {
        val fixture = Fixture(backgroundScope)
        runCurrent()
        fixture.gateway.syncFailures = 1
        fixture.editor.savePreferences(enabled)
        runCurrent()
        assertEquals(1, fixture.preferences.writes)
        assertTrue(fixture.holder.state.value.hasSyncFailure)
        assertEquals(0, fixture.editor.state.value.saveRevision)
        assertFalse(fixture.editor.state.value.isSaving)
        fixture.editor.retrySync()
        runCurrent()
        assertEquals(1, fixture.preferences.writes)
        assertFalse(fixture.holder.state.value.hasSyncFailure)
        assertEquals(1, fixture.editor.state.value.saveRevision)
        assertEquals(2, fixture.gateway.scheduled.size)
    }

    @Test
    fun failedWriteRetainsDraftAndRetrySavesThatDraft() = runTest {
        val fixture = Fixture(backgroundScope)
        runCurrent()
        fixture.preferences.writeFailures = 1
        val draft = enabled.copy(hour = 15, minute = 20)
        fixture.editor.savePreferences(draft)
        runCurrent()
        assertTrue(fixture.editor.state.value.hasSaveFailure)
        assertEquals(NotificationPreferences(), fixture.preferences.stored.value)
        fixture.editor.retrySave()
        runCurrent()
        assertEquals(draft, fixture.preferences.stored.value)
        assertEquals(2, fixture.preferences.writes)
        assertEquals(1, fixture.editor.state.value.saveRevision)
    }

    @Test
    fun repositoryChangesRescheduleAndNearestLimitIsVisible() = runTest {
        val fixture = Fixture(backgroundScope, initial = enabled)
        fixture.gateway.limit = 1
        runCurrent()
        assertEquals(1, fixture.gateway.scheduled.size)
        assertEquals("2030-01-01", fixture.gateway.scheduled.single().scheduledDate)
        assertEquals(2, fixture.holder.state.value.totalReminderCount)
        assertEquals(1, fixture.holder.state.value.scheduledCount)
        assertEquals(1, fixture.holder.state.value.schedulingLimit)
        fixture.collection.updateEntry(entry.copy(releaseDate = "2030-02-02"))
        runCurrent()
        assertEquals("2030-02-01", fixture.gateway.scheduled.single().scheduledDate)
        fixture.collection.cancelReservation(entry.id, "2030-01-01T00:00:00Z")
        runCurrent()
        assertTrue(fixture.gateway.scheduled.isEmpty())
    }

    @Test
    fun localeChangeWaitsForMatchingCopyBeforeReplacingReminders() = runTest {
        val fixture = Fixture(backgroundScope, initial = enabled)
        runCurrent()
        val before = fixture.gateway.replacements
        fixture.settings.stored.value = AppPreference(languageCode = "en")
        runCurrent()
        assertEquals(before, fixture.gateway.replacements)
        fixture.holder.setMessages("en", messages.copy(reservationTitle = "English reservation"))
        runCurrent()
        assertTrue(fixture.gateway.scheduled.all { it.title == "English reservation" })
    }

    @Test
    fun refreshRechecksSystemPermissionAndClearsRevokedNativeSchedule() = runTest {
        val fixture = Fixture(backgroundScope, initial = enabled)
        runCurrent()
        assertEquals(2, fixture.gateway.scheduled.size)
        fixture.gateway.currentPermission = NotificationPermission.DENIED
        fixture.holder.refresh()
        runCurrent()
        assertTrue(fixture.gateway.scheduled.isEmpty())
        assertEquals(enabled, fixture.preferences.stored.value)
        assertEquals(NotificationPermission.DENIED, fixture.holder.state.value.permission)
        fixture.gateway.currentPermission = NotificationPermission.GRANTED
        fixture.holder.refresh()
        runCurrent()
        assertEquals(2, fixture.gateway.scheduled.size)
        assertEquals(0, fixture.gateway.requests)
    }

    @Test
    fun failedReadKeepsExistingNativeScheduleAndExplicitRetryRestartsObservation() = runTest {
        val fixture = Fixture(backgroundScope, initial = enabled)
        runCurrent()
        val valid = fixture.gateway.scheduled
        fixture.preferences.failReads.value = true
        runCurrent()
        assertTrue(fixture.holder.state.value.hasLoadFailure)
        assertEquals(valid, fixture.gateway.scheduled)
        fixture.preferences.failReads.value = false
        fixture.holder.retryLoad()
        runCurrent()
        assertFalse(fixture.holder.state.value.hasLoadFailure)
        assertEquals(valid, fixture.gateway.scheduled)
    }

    @Test
    fun cancellingOwnerStopsObservationsAndFutureNativeChanges() = runTest {
        val owner = CoroutineScope(backgroundScope.coroutineContext + kotlinx.coroutines.Job())
        val fixture = Fixture(owner, initial = enabled)
        runCurrent()
        val before = fixture.gateway.replacements
        owner.cancel()
        fixture.collection.deleteEntry(entry.id)
        fixture.holder.refresh()
        runCurrent()
        assertEquals(before, fixture.gateway.replacements)
    }

    @Test
    fun coldOpenWaitsForRoutingAndDeletedTargetShowsMissing() = runTest {
        val fixture = Fixture(backgroundScope)
        val target = ReminderTarget(ReminderKind.RESERVATION, entry.id)
        fixture.gateway.opens.send(target)
        runCurrent()
        assertEquals(target, fixture.holder.pendingOpen.value)
        assertEquals(target, fixture.holder.resolvePendingOpen())
        assertNull(fixture.holder.pendingOpen.value)
        fixture.collection.deleteEntry(entry.id)
        fixture.gateway.opens.send(target)
        runCurrent()
        assertNull(fixture.holder.resolvePendingOpen())
        assertEquals(NotificationOpenProblem.MISSING, fixture.holder.state.value.openProblem)
        assertNull(fixture.holder.pendingOpen.value)
        fixture.holder.dismissOpenProblem()
        assertEquals(NotificationOpenProblem.NONE, fixture.holder.state.value.openProblem)
    }

    @Test
    fun canceledReservationCannotOpenAndReceivedEntryCanOpen() = runTest {
        val fixture = Fixture(backgroundScope)
        val target = ReminderTarget(ReminderKind.RESERVATION, entry.id)
        fixture.collection.cancelReservation(entry.id, "2030-01-01T00:00:00Z")
        fixture.gateway.opens.send(target)
        runCurrent()
        assertNull(fixture.holder.resolvePendingOpen())
        fixture.collection.deleteEntry(entry.id)
        fixture.collection.createEntry(entry.copy(status = CollectionEntryStatus.OWNED))
        fixture.gateway.opens.send(target)
        runCurrent()
        assertEquals(target, fixture.holder.resolvePendingOpen())
    }

    @Test
    fun failedOpenKeepsRawTargetForRetryWithoutConsumingIt() = runTest {
        val fixture = Fixture(backgroundScope)
        fixture.events.stored.value =
            listOf(
                Event(
                    "event",
                    "Visit",
                    EventType.OFFLINE_EVENT,
                    "2030-01-02",
                    createdAt = "2029-01-01T00:00:00Z",
                    updatedAt = "2029-01-01T00:00:00Z",
                ),
            )
        val target = ReminderTarget(ReminderKind.EVENT, "event")
        fixture.gateway.opens.send(target)
        runCurrent()
        fixture.events.getFailures = 1
        assertNull(fixture.holder.resolvePendingOpen())
        assertEquals(target, fixture.holder.pendingOpen.value)
        assertEquals(NotificationOpenProblem.FAILED, fixture.holder.state.value.openProblem)
        assertEquals(target, fixture.holder.resolvePendingOpen())
        assertNull(fixture.holder.pendingOpen.value)
        assertEquals(NotificationOpenProblem.NONE, fixture.holder.state.value.openProblem)
    }

    @Test
    fun failedSelectiveCancellationCanRetryWithoutRewritingPreferences() = runTest {
        val fixture = Fixture(backgroundScope, initial = enabled.copy(eventsEnabled = true))
        runCurrent()
        assertEquals(2, fixture.gateway.scheduled.size)
        fixture.settings.stored.value = AppPreference(languageCode = "en")
        runCurrent()
        fixture.gateway.syncFailures = 1
        fixture.editor.savePreferences(NotificationPreferences(eventsEnabled = true))
        runCurrent()
        assertTrue(fixture.editor.state.value.hasSyncFailure)
        assertFalse(fixture.editor.state.value.isSaving)
        assertEquals(2, fixture.gateway.scheduled.size)

        fixture.editor.retrySync()
        runCurrent()
        assertTrue(fixture.gateway.scheduled.isEmpty())
        assertEquals(1, fixture.preferences.writes)
        assertFalse(fixture.editor.state.value.isSaving)
        assertEquals(0, fixture.editor.state.value.saveRevision)
        fixture.holder.setMessages("en", messages)
        runCurrent()
        assertEquals(1, fixture.editor.state.value.saveRevision)
        assertFalse(fixture.editor.state.value.hasSyncFailure)
    }

    @Test
    fun changingTimeAndKindsKeepsTheLanguageAndUnaffectedDataSubscriptions() = runTest {
        val both = enabled.copy(eventsEnabled = true)
        val fixture = Fixture(backgroundScope, initial = both)
        fixture.events.stored.value = listOf(releaseEvent)
        runCurrent()
        assertEquals(4, fixture.gateway.scheduled.size)
        fixture.settings.failNewReads = true

        fixture.editor.savePreferences(both.copy(hour = 12, dayBefore = false))
        runCurrent()
        assertEquals(2, fixture.gateway.scheduled.size)
        assertTrue(fixture.gateway.scheduled.all { it.hour == 12 })
        fixture.editor.savePreferences(both.copy(reservationsEnabled = false))
        runCurrent()
        assertEquals(2, fixture.gateway.scheduled.size)
        assertTrue(fixture.gateway.scheduled.all { it.target.kind == ReminderKind.EVENT })
        assertEquals(1, fixture.events.subscriptions)

        fixture.editor.savePreferences(enabled)
        runCurrent()
        assertEquals(2, fixture.gateway.scheduled.size)
        assertTrue(fixture.gateway.scheduled.all { it.target.kind == ReminderKind.RESERVATION })
        assertEquals(1, fixture.settings.subscriptions)
        assertEquals(3, fixture.editor.state.value.saveRevision)
        assertFalse(fixture.holder.state.value.hasLoadFailure)
        assertFalse(fixture.holder.state.value.hasSyncFailure)
    }

    @Test
    fun disablingReservationsCancelsThemBeforeTheFirstLanguageValueArrives() = runTest {
        val fixture = Fixture(backgroundScope, initial = enabled.copy(eventsEnabled = true))
        fixture.events.stored.value = listOf(releaseEvent)
        runCurrent()
        val events = fixture.gateway.scheduled.filter { it.target.kind == ReminderKind.EVENT }
        assertEquals(4, fixture.gateway.scheduled.size)
        val gate = CompletableDeferred<Unit>()
        fixture.settings.readGate = gate
        fixture.holder.retryLoad()
        runCurrent()

        fixture.editor.savePreferences(NotificationPreferences(eventsEnabled = true))
        runCurrent()
        assertEquals(events, fixture.gateway.scheduled)
        assertEquals(0, fixture.editor.state.value.saveRevision)
        assertFalse(fixture.editor.state.value.hasSyncFailure)

        gate.complete(Unit)
        runCurrent()
        assertEquals(events, fixture.gateway.scheduled)
        assertEquals(1, fixture.editor.state.value.saveRevision)
        assertEquals(1, fixture.preferences.writes)
    }

    @Test
    fun disablingEventsWhileLanguageReadFailsKeepsReservationsAndRetriesWithoutWriting() = runTest {
        val fixture = Fixture(backgroundScope, initial = enabled.copy(eventsEnabled = true))
        fixture.events.stored.value = listOf(releaseEvent)
        runCurrent()
        val retained = fixture.gateway.scheduled.filter {
            it.target.kind == ReminderKind.RESERVATION
        }
        assertEquals(4, fixture.gateway.scheduled.size)
        fixture.settings.failNewReads = true
        fixture.holder.retryLoad()
        runCurrent()
        assertTrue(fixture.holder.state.value.hasLoadFailure)

        fixture.editor.savePreferences(enabled)
        runCurrent()
        assertEquals(enabled, fixture.preferences.stored.value)
        assertEquals(retained, fixture.gateway.scheduled)
        assertTrue(fixture.editor.state.value.hasSyncFailure)
        assertFalse(fixture.editor.state.value.isSaving)
        assertEquals(0, fixture.editor.state.value.saveRevision)

        fixture.settings.failNewReads = false
        fixture.editor.retrySync()
        runCurrent()
        assertEquals(retained, fixture.gateway.scheduled)
        assertEquals(1, fixture.preferences.writes)
        assertEquals(1, fixture.editor.state.value.saveRevision)
        assertFalse(fixture.editor.state.value.hasSyncFailure)
    }

    @Test
    fun disablingEventsRemovesThemEvenWhenEventReadsFail() = runTest {
        val fixture = Fixture(backgroundScope, initial = enabled.copy(eventsEnabled = true))
        fixture.events.stored.value = listOf(releaseEvent)
        runCurrent()
        val reservations = fixture.gateway.scheduled.filter {
            it.target.kind == ReminderKind.RESERVATION
        }
        assertEquals(4, fixture.gateway.scheduled.size)

        fixture.events.failObservation = true
        fixture.editor.savePreferences(enabled)
        runCurrent()

        assertEquals(reservations, fixture.gateway.scheduled)
        assertEquals(1, fixture.editor.state.value.saveRevision)
        assertFalse(fixture.holder.state.value.hasLoadFailure)
        assertFalse(fixture.holder.state.value.hasSyncFailure)
    }

    @Test
    fun turningOffEventsDuringLanguageMismatchKeepsOnlyReservationSchedules() {
        verifySelectiveCancellation(ReminderKind.EVENT)
    }

    @Test
    fun turningOffReservationsDuringLanguageMismatchKeepsOnlyEventSchedules() {
        verifySelectiveCancellation(ReminderKind.RESERVATION)
    }

    private fun verifySelectiveCancellation(disabled: ReminderKind) = runTest {
        val both = enabled.copy(eventsEnabled = true)
        val fixture = Fixture(backgroundScope, initial = both)
        fixture.events.stored.value = listOf(releaseEvent)
        runCurrent()
        assertEquals(4, fixture.gateway.scheduled.size)
        val retained = fixture.gateway.scheduled.filterNot { it.target.kind == disabled }
        assertEquals(2, retained.size)
        val replacements = fixture.gateway.replacements
        fixture.settings.stored.value = AppPreference(languageCode = "en")
        runCurrent()
        val changed = when (disabled) {
            ReminderKind.EVENT -> both.copy(eventsEnabled = false)
            ReminderKind.RESERVATION -> both.copy(reservationsEnabled = false)
        }

        fixture.editor.savePreferences(changed)
        runCurrent()
        assertEquals(retained, fixture.gateway.scheduled)
        assertEquals(2, fixture.editor.state.value.scheduledCount)
        assertFalse(fixture.editor.state.value.isSaving)
        assertTrue(fixture.editor.state.value.hasSyncFailure)
        fixture.editor.retrySync()
        runCurrent()
        assertEquals(retained, fixture.gateway.scheduled)
        assertEquals(replacements, fixture.gateway.replacements)
        assertEquals(0, fixture.editor.state.value.saveRevision)

        fixture.holder.setMessages("en", messages)
        runCurrent()
        assertEquals(1, fixture.preferences.writes)
        assertEquals(retained, fixture.gateway.scheduled)
        assertFalse(fixture.editor.state.value.hasSyncFailure)
        assertEquals(1, fixture.editor.state.value.saveRevision)
    }

    @Test
    fun turningRemindersBackOnDoesNotWaitForThePreviousOffValue() = runTest {
        val fixture = Fixture(backgroundScope, initial = enabled)
        runCurrent()
        val original = fixture.gateway.scheduled
        assertEquals(2, original.size)
        val gate = CompletableDeferred<Unit>()
        fixture.preferences.readGate = gate

        fixture.editor.savePreferences(NotificationPreferences())
        runCurrent()
        assertTrue(fixture.gateway.scheduled.isEmpty())
        assertEquals(1, fixture.editor.state.value.saveRevision)

        fixture.reopenEditor()
        runCurrent()
        fixture.editor.savePreferences(enabled)
        runCurrent()
        assertEquals(enabled, fixture.preferences.stored.value)
        assertEquals(original, fixture.gateway.scheduled)
        assertFalse(fixture.editor.state.value.isSaving)
        assertEquals(1, fixture.editor.state.value.saveRevision)

        val replacements = fixture.gateway.replacements
        gate.complete(Unit)
        runCurrent()
        assertEquals(original, fixture.gateway.scheduled)
        assertEquals(replacements, fixture.gateway.replacements)
        assertEquals(2, fixture.preferences.writes)
    }

    @Test
    fun observingAllOffBeforeSaveReturnsDoesNotRepeatCancellation() = runTest {
        val fixture = Fixture(backgroundScope, initial = enabled)
        runCurrent()
        val gate = CompletableDeferred<Unit>()
        fixture.preferences.writeGate = gate
        fixture.gateway.syncFailures = 1
        fixture.editor.savePreferences(NotificationPreferences())
        runCurrent()
        fixture.preferences.stored.value = NotificationPreferences()
        runCurrent()
        gate.complete(Unit)
        runCurrent()

        assertTrue(fixture.editor.state.value.hasSyncFailure)
        assertEquals(2, fixture.gateway.scheduled.size)
        fixture.editor.retrySync()
        runCurrent()
        assertTrue(fixture.gateway.scheduled.isEmpty())
        assertEquals(1, fixture.editor.state.value.saveRevision)
        assertEquals(1, fixture.preferences.writes)
    }

    @Test
    fun disablingAllClearsBothKindsWhenAnOlderReadArrivesAndTheNextReadFails() = runTest {
        val fixture = Fixture(backgroundScope, initial = enabled.copy(eventsEnabled = true))
        fixture.events.stored.value = listOf(releaseEvent)
        runCurrent()
        assertEquals(4, fixture.gateway.scheduled.size)
        val gate = CompletableDeferred<Unit>()
        fixture.preferences.writeGate = gate
        fixture.editor.savePreferences(NotificationPreferences())
        runCurrent()
        fixture.holder.retryLoad()
        runCurrent()
        fixture.preferences.failReads.value = true
        gate.complete(Unit)
        runCurrent()

        assertEquals(NotificationPreferences(), fixture.preferences.stored.value)
        assertEquals(NotificationPreferences(), fixture.editor.state.value.preferences)
        assertTrue(fixture.gateway.scheduled.isEmpty())
        assertEquals(0, fixture.editor.state.value.scheduledCount)
        assertTrue(fixture.editor.state.value.hasLoadFailure)
        assertFalse(fixture.editor.state.value.hasSyncFailure)
        assertEquals(1, fixture.editor.state.value.saveRevision)

        fixture.preferences.failReads.value = false
        fixture.holder.retryLoad()
        runCurrent()
        assertFalse(fixture.editor.state.value.hasLoadFailure)
        assertTrue(fixture.gateway.scheduled.isEmpty())
        assertEquals(1, fixture.preferences.writes)
    }

    @Test
    fun disablingDuringLanguageMismatchRemovesExistingRemindersWithoutWaitingForCopy() = runTest {
        val fixture = Fixture(backgroundScope, initial = enabled)
        runCurrent()
        assertEquals(2, fixture.gateway.scheduled.size)
        fixture.settings.stored.value = AppPreference(languageCode = "en")
        runCurrent()
        assertEquals(2, fixture.gateway.scheduled.size)

        fixture.editor.savePreferences(NotificationPreferences())
        runCurrent()
        assertEquals(NotificationPreferences(), fixture.preferences.stored.value)
        assertTrue(fixture.gateway.scheduled.isEmpty())
        assertEquals(0, fixture.editor.state.value.scheduledCount)
        assertFalse(fixture.editor.state.value.hasSyncFailure)
        assertFalse(fixture.editor.state.value.isSaving)
        assertEquals(1, fixture.editor.state.value.saveRevision)

        fixture.holder.setMessages("en", messages)
        runCurrent()
        assertTrue(fixture.gateway.scheduled.isEmpty())
        assertEquals(1, fixture.preferences.writes)
    }

    @Test
    fun disablingClearsRegisteredNotificationsWithoutRequestingPermission() = runTest {
        val fixture = Fixture(backgroundScope, initial = enabled)
        runCurrent()
        fixture.editor.savePreferences(NotificationPreferences())
        runCurrent()
        assertTrue(fixture.gateway.scheduled.isEmpty())
        assertEquals(0, fixture.gateway.requests)
        assertEquals(1, fixture.editor.state.value.saveRevision)
    }

    @Test
    fun eventsAloneDoNotReadCollectionsAndKeepFollowingEventChanges() = runTest {
        val fixture = Fixture(
            backgroundScope,
            initial = NotificationPreferences(eventsEnabled = true),
            collection = unreadableCollection(),
        )
        runCurrent()
        assertFalse(fixture.holder.state.value.hasLoadFailure)
        fixture.events.stored.value = listOf(releaseEvent)
        runCurrent()
        assertEquals(2, fixture.gateway.scheduled.size)
        assertTrue(fixture.gateway.scheduled.all { it.target.kind == ReminderKind.EVENT })
        fixture.events.stored.value = emptyList()
        runCurrent()
        assertTrue(fixture.gateway.scheduled.isEmpty())
    }

    private fun unreadableCollection() =
        object : CollectionRepository by InMemoryCollectionRepository() {
            override fun observeAllEntries(): Flow<List<CollectionEntry>> =
                error("Unexpected collection observation")
        }

    @Test
    fun disabledDefaultsDoNotReadLanguageCollectionsEventsOrClock() = runTest {
        val gateway = NotificationGatewayFake()
        val settings = object : SettingsRepository by NotificationSettingsFake() {
            override fun observePreferences(): Flow<AppPreference> =
                error("Unexpected language observation")
        }
        val forbiddenClock = object : AppClock {
            override fun currentDate(): String = error("Unexpected date read")
            override fun currentTimestamp(): String = error("Unexpected clock read")
        }
        val holder =
            NotificationViewModel(
                NotificationPreferencesFake(NotificationPreferences()),
                unreadableCollection(),
                NotificationEventsFake().apply { failObservation = true },
                settings,
                gateway,
                forbiddenClock,
                scope = backgroundScope,
            )
        holder.setMessages("ko", messages)
        runCurrent()
        assertTrue(holder.state.value.hasLoaded)
        assertFalse(holder.state.value.hasLoadFailure)
        assertFalse(holder.state.value.hasSyncFailure)
        assertTrue(gateway.scheduled.isEmpty())
    }

    @Test
    fun enabledPreferencesWaitForMatchingMessagesBeforeObservingCollections() = runTest {
        var observations = 0
        val memory = InMemoryCollectionRepository(listOf(entry))
        val collection = object : CollectionRepository by memory {
            override fun observeAllEntries(): Flow<List<CollectionEntry>> {
                observations++
                return memory.observeAllEntries()
            }
        }
        val gateway = NotificationGatewayFake()
        val holder = NotificationViewModel(
            NotificationPreferencesFake(enabled),
            collection,
            NotificationEventsFake(),
            NotificationSettingsFake(),
            gateway,
            clock,
            scope = backgroundScope,
        )
        holder.setMessages("en", messages)
        runCurrent()
        assertEquals(0, observations)
        assertEquals(0, gateway.replacements)
        holder.setMessages("ko", messages)
        runCurrent()
        assertEquals(1, observations)
        assertEquals(2, gateway.scheduled.size)
    }

    @Test
    fun newerTapReplacesTargetWhileCollectionLookupIsSuspended() = runTest {
        val gate = CompletableDeferred<Unit>()
        val memory = InMemoryCollectionRepository(listOf(entry))
        val collection = object : CollectionRepository by memory {
            override suspend fun getEntry(id: String): CollectionEntry? {
                gate.await()
                return memory.getEntry(id)
            }
        }
        val gateway = NotificationGatewayFake()
        val holder =
            NotificationViewModel(
                NotificationPreferencesFake(NotificationPreferences()),
                collection,
                NotificationEventsFake(),
                NotificationSettingsFake(),
                gateway,
                clock,
                scope = backgroundScope,
            )
        val first = ReminderTarget(ReminderKind.RESERVATION, entry.id)
        val second = ReminderTarget(ReminderKind.EVENT, "newer")
        gateway.opens.send(first)
        runCurrent()
        val lookup = async { holder.resolvePendingOpen() }
        runCurrent()
        gateway.opens.send(second)
        runCurrent()
        gate.complete(Unit)
        assertNull(lookup.await())
        assertEquals(second, holder.pendingOpen.value)
    }

    @Test
    fun discardingWhileEventLookupIsSuspendedPreventsOpeningAfterCompletion() = runTest {
        val fixture = Fixture(backgroundScope)
        fixture.events.stored.value =
            listOf(
                Event(
                    "event",
                    "Visit",
                    EventType.OFFLINE_EVENT,
                    "2030-01-02",
                    createdAt = "2029-01-01T00:00:00Z",
                    updatedAt = "2029-01-01T00:00:00Z",
                ),
            )
        fixture.events.getGate = CompletableDeferred()
        fixture.gateway.opens.send(ReminderTarget(ReminderKind.EVENT, "event"))
        runCurrent()
        val lookup = async { fixture.holder.resolvePendingOpen() }
        runCurrent()
        fixture.holder.discardPendingOpen()
        requireNotNull(fixture.events.getGate).complete(Unit)
        assertNull(lookup.await())
        assertNull(fixture.holder.pendingOpen.value)
        assertEquals(NotificationOpenProblem.NONE, fixture.holder.state.value.openProblem)
    }

    @Test
    fun invalidTimeAndMissingReminderDaysAreRejectedBeforeWriting() = runTest {
        val fixture = Fixture(backgroundScope)
        runCurrent()
        for (invalid in listOf(
            enabled.copy(hour = 24),
            enabled.copy(minute = -1),
            enabled.copy(dayBefore = false, dayOf = false),
        )) {
            fixture.editor.savePreferences(invalid)
            runCurrent()
            assertTrue(fixture.editor.state.value.hasSaveFailure)
            assertFalse(fixture.editor.state.value.isSaving)
        }
        assertEquals(0, fixture.preferences.writes)
        assertEquals(0, fixture.gateway.requests)
    }

    @Test
    fun closingSettingsCancelsOnlyEditorAndReopeningStartsWithoutOldSaveState() = runTest {
        val fixture = Fixture(backgroundScope, initial = enabled)
        runCurrent()
        val editor = fixture.editor
        val job = requireNotNull(editor.viewModelScope.coroutineContext[Job])
        val before = fixture.gateway.replacements
        fixture.closeEditor()
        assertTrue(job.isCancelled)
        fixture.collection.updateEntry(entry.copy(releaseDate = "2030-02-02"))
        runCurrent()
        assertTrue(fixture.gateway.replacements > before)
        fixture.reopenEditor()
        runCurrent()
        assertNotSame(editor, fixture.editor)
        assertFalse(fixture.editor.state.value.isSaving)
        assertFalse(fixture.editor.state.value.hasSaveFailure)
        assertEquals(0, fixture.editor.state.value.saveRevision)
        assertTrue(fixture.editor.state.value.hasLoaded)
    }

    @Test
    fun repeatedSynchronizationFailureUnlocksRetryWithoutRewritingPreferences() = runTest {
        val fixture = Fixture(backgroundScope)
        runCurrent()
        fixture.gateway.syncFailures = 2
        fixture.editor.savePreferences(enabled)
        runCurrent()
        assertFalse(fixture.editor.state.value.isSaving)
        fixture.editor.retrySync()
        runCurrent()
        assertTrue(fixture.editor.state.value.hasSyncFailure)
        assertFalse(fixture.editor.state.value.isSaving)
        assertEquals(1, fixture.preferences.writes)
        fixture.editor.retrySync()
        runCurrent()
        assertFalse(fixture.editor.state.value.hasSyncFailure)
        assertEquals(1, fixture.editor.state.value.saveRevision)
        assertEquals(1, fixture.preferences.writes)
    }

    @Test
    fun editorPermissionAndWriteWaitForTheActiveNativeReplacement() = runTest {
        val fixture = Fixture(backgroundScope, initial = enabled)
        runCurrent()
        val gate = CompletableDeferred<Unit>()
        val started = CompletableDeferred<Unit>()
        fixture.gateway.replacementGate = gate
        fixture.gateway.replacementStarted = started
        fixture.holder.refresh()
        runCurrent()
        assertTrue(started.isCompleted)
        fixture.gateway.currentPermission = NotificationPermission.NOT_REQUESTED
        fixture.editor.savePreferences(enabled.copy(hour = 11))
        runCurrent()
        assertEquals(0, fixture.gateway.requests)
        assertEquals(0, fixture.preferences.writes)
        gate.complete(Unit)
        runCurrent()
        assertEquals(1, fixture.gateway.requests)
        assertEquals(1, fixture.preferences.writes)
        assertEquals(1, fixture.editor.state.value.saveRevision)
    }

    @Test
    fun settingsOpenFailureCanBeRetriedWithoutSavingOrRequestingPermission() = runTest {
        val fixture = Fixture(backgroundScope)
        fixture.gateway.currentPermission = NotificationPermission.DENIED
        fixture.gateway.settingsUnavailable = true
        runCurrent()

        val initial = fixture.editor.state.value

        assertEquals(NotificationPermission.DENIED, initial.permission)
        fixture.editor.openSystemSettings()
        runCurrent()

        assertEquals(initial.copy(hasSettingsOpenFailure = true), fixture.editor.state.value)

        fixture.gateway.settingsUnavailable = false
        fixture.editor.openSystemSettings()
        runCurrent()

        assertEquals(initial, fixture.editor.state.value)
        assertEquals(2, fixture.gateway.settingsAttempts)
        assertEquals(0, fixture.gateway.requests)
        assertEquals(0, fixture.preferences.writes)
    }

    private class Fixture(
        private val scope: CoroutineScope,
        initial: NotificationPreferences = NotificationPreferences(),
        val collection: CollectionRepository = InMemoryCollectionRepository(listOf(entry)),
    ) {
        val preferences = NotificationPreferencesFake(initial)
        val events = NotificationEventsFake()
        val settings = NotificationSettingsFake()
        val gateway = NotificationGatewayFake()
        val runtime = NotificationRuntime()
        private val editorStore = ViewModelStore()
        var editor = createEditor()
            private set
        fun closeEditor() {
            editorStore.clear()
        }
        fun reopenEditor() {
            closeEditor()
            editor = createEditor()
        }
        private fun createEditor(): NotificationSettingsViewModel = ViewModelProvider.create(
            editorStore,
            viewModelFactory {
                initializer {
                    NotificationSettingsViewModel(
                        preferences,
                        gateway,
                        runtime,
                        CoroutineScope(scope.coroutineContext + Job(scope.coroutineContext[Job])),
                    )
                }
            },
        )[NotificationSettingsViewModel::class]
        val holder = NotificationViewModel(
            preferences,
            collection,
            events,
            settings,
            gateway,
            clock,
            runtime,
            scope,
        ).apply {
            setMessages("ko", messages)
        }
    }

    companion object {
        private val enabled = NotificationPreferences(reservationsEnabled = true)
        private val entry =
            CollectionEntry(
                "reserved",
                "Bear",
                "goods",
                CollectionEntryStatus.RESERVED,
                releaseDate = "2030-01-02",
                createdAt = "2029-01-01T00:00:00Z",
                updatedAt = "2029-01-01T00:00:00Z",
            )
        private val releaseEvent = Event(
            id = "event",
            title = "Release",
            eventType = EventType.RELEASE,
            targetDate = "2030-01-03",
            createdAt = "2029-12-31T23:00:00Z",
            updatedAt = "2029-12-31T23:00:00Z",
        )
        private val messages =
            ReminderMessages(
                "Reservation",
                "Event",
                "{name} tomorrow",
                "{name} today",
                "{name} tomorrow",
                "{name} today",
            )
        private val clock = object : AppClock {
            override fun currentDate(): String = "2030-01-01"
            override fun currentTimestamp(): String = "2029-12-31T23:00:00Z"
        }
    }
}

private class NotificationPreferencesFake(initial: NotificationPreferences) :
    NotificationPreferencesRepository {
    val stored = MutableStateFlow(initial)
    val failReads = MutableStateFlow(false)
    var readGate: CompletableDeferred<Unit>? = null
    var writes = 0
    var writeFailures = 0
    var writeGate: CompletableDeferred<Unit>? = null
    var writeStarted: CompletableDeferred<Unit>? = null
    override fun observe(): Flow<NotificationPreferences> = flow {
        kotlinx.coroutines.flow.combine(stored, failReads) { preferences, shouldFail ->
            if (shouldFail) throw fixtureFailure()
            preferences
        }.collect {
            readGate?.await()
            emit(it)
        }
    }
    override suspend fun get(): NotificationPreferences = stored.value
    override suspend fun update(preferences: NotificationPreferences) {
        writes++
        writeStarted?.complete(Unit)
        writeGate?.await()
        if (writeFailures-- > 0) throw fixtureFailure()
        stored.value = preferences
    }
}

private class NotificationGatewayFake : NotificationGateway {
    val opens = Channel<ReminderTarget>(Channel.BUFFERED)
    override val openedTargets: Flow<ReminderTarget> = opens.receiveAsFlow()
    var currentPermission = NotificationPermission.GRANTED
    var requestResult = NotificationPermission.GRANTED
    var requests = 0
    var replacements = 0
    var syncFailures = 0
    var replacementStarted: CompletableDeferred<Unit>? = null
    var replacementGate: CompletableDeferred<Unit>? = null
    var limit = 64
    var scheduled = emptyList<ScheduledReminder>()
    override val schedulingLimit: Int get() = limit
    override fun timeZoneId(): String = "Asia/Seoul"
    override suspend fun permission(): NotificationPermission = currentPermission
    override suspend fun requestPermission(): NotificationPermission {
        requests++
        currentPermission = requestResult
        return currentPermission
    }
    override suspend fun cancelScheduled(kind: ReminderKind): Int {
        if (syncFailures-- > 0) throw fixtureFailure()
        scheduled = scheduled.filterNot { it.target.kind == kind }
        return scheduled.size
    }

    override suspend fun replaceScheduled(reminders: List<ScheduledReminder>) {
        replacements++
        if (syncFailures-- > 0) throw fixtureFailure()
        replacementStarted?.complete(Unit)
        replacementGate?.await()
        scheduled = reminders
    }

    var settingsUnavailable = false
    var settingsAttempts = 0

    override suspend fun openSystemSettings() {
        settingsAttempts++

        if (settingsUnavailable) throw fixtureFailure()
    }
}

private class NotificationEventsFake : EventRepository {
    val stored = MutableStateFlow<List<Event>>(emptyList())
    var getFailures = 0
    var getGate: CompletableDeferred<Unit>? = null
    var failObservation = false
    var subscriptions = 0
    override fun observeEvents(): Flow<List<Event>> {
        subscriptions++
        if (failObservation) throw fixtureFailure()
        return stored
    }
    override suspend fun getEvents(): List<Event> {
        if (getFailures-- > 0) throw fixtureFailure()
        getGate?.await()
        return stored.value
    }
    override suspend fun createEvent(event: Event): Event? {
        val existing = stored.value.firstOrNull { it.id == event.id }
        if (existing != null) return existing.takeIf { it.matchesCreation(event) }
        storeEvent(event)
        return event
    }

    private fun storeEvent(event: Event) {
        stored.value =
            stored.value.filterNot { it.id == event.id } + event
    }
    override suspend fun updateEventDetails(event: Event): Event? {
        if (stored.value.none { it.id == event.id }) return null
        storeEvent(event)
        return event
    }
    override suspend fun deleteEvent(id: String) {
        stored.value =
            stored.value.filterNot { it.id == id }
    }
}

private class NotificationSettingsFake : SettingsRepository {
    val stored = MutableStateFlow(AppPreference())
    var subscriptions = 0
    var failNewReads = false
    var readGate: CompletableDeferred<Unit>? = null
    override fun observePreferences(): Flow<AppPreference> = flow {
        subscriptions++
        readGate?.await()
        if (failNewReads) throw fixtureFailure()
        stored.collect { emit(it) }
    }
    override suspend fun getAppPreferences(): AppPreference = stored.value
    override suspend fun updateAppPreferences(preferences: AppPreference) {
        stored.value =
            preferences
    }
}

private fun fixtureFailure(): NotificationFailure =
    NotificationFailure(IllegalStateException("Fixture failure"))
