@file:OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)

package goods.pocket.app.presentation.tutorial

import goods.pocket.app.domain.tutorial.TutorialRepository
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.withContext

class TutorialStateHolderTest {
    @Test
    fun firstReadWaitsForTheHostBeforeStartingTheGuide() = runTest {
        val repository = FakeTutorialRepository()
        val holder = TutorialStateHolder(repository, backgroundScope)

        assertTrue(holder.state.value.isLoading)
        assertFalse(holder.startAutomatically())
        runCurrent()

        assertFalse(holder.state.value.isLoading)
        assertTrue(holder.state.value.shouldAutoStart)
        assertNull(holder.state.value.step)
        assertTrue(holder.startAutomatically())
        assertEquals(TutorialStep.OpenQuickAdd, holder.state.value.step)
        assertFalse(holder.startAutomatically())
        assertEquals(0, repository.writeCalls)
    }

    @Test
    fun aSeenGuideDoesNotAutoStartButCanBeReplayedWithoutClearingItsHistory() = runTest {
        val repository = FakeTutorialRepository(seen = true)
        val holder = TutorialStateHolder(repository, backgroundScope)
        runCurrent()

        assertFalse(holder.state.value.shouldAutoStart)
        assertFalse(holder.startAutomatically())
        assertTrue(holder.startAgain())
        assertEquals(TutorialStep.OpenQuickAdd, holder.state.value.step)
        assertTrue(repository.seen)
        assertEquals(0, repository.writeCalls)
    }

    @Test
    fun onlyTheCurrentAcknowledgedActionAdvancesAndOldActionsCannotSkipSteps() = runTest {
        val repository = FakeTutorialRepository()
        val holder = TutorialStateHolder(repository, backgroundScope)
        runCurrent()
        holder.startAutomatically()

        holder.onActionCompleted(TutorialStep.OpenCollection)
        assertEquals(TutorialStep.OpenQuickAdd, holder.state.value.step)
        for (step in TutorialStep.entries.dropLast(1)) {
            holder.onActionCompleted(step)
            val next = holder.state.value.step
            holder.onActionCompleted(step)
            assertEquals(next, holder.state.value.step)
        }

        assertEquals(TutorialStep.Finish, holder.state.value.step)
        assertEquals(0, repository.writeCalls)
        holder.onActionCompleted(TutorialStep.Finish)
        assertEquals(TutorialStep.Finish, holder.state.value.step)
    }

    @Test
    fun closingTheAddSheetBeforeChoosingReservationContinuesAtCollection() = runTest {
        val repository = FakeTutorialRepository()
        val holder = TutorialStateHolder(repository, backgroundScope)
        runCurrent()
        holder.startAutomatically()
        holder.onQuickAddDismissed()
        assertEquals(TutorialStep.OpenQuickAdd, holder.state.value.step)
        holder.onActionCompleted(TutorialStep.OpenQuickAdd)

        holder.onQuickAddDismissed()
        holder.onQuickAddDismissed()

        assertEquals(TutorialStep.OpenCollection, holder.state.value.step)
        assertEquals(0, repository.writeCalls)
    }

    @Test
    fun closingTheAddSheetAfterChoosingReservationAdvancesOnce() = runTest {
        val repository = FakeTutorialRepository()
        val holder = TutorialStateHolder(repository, backgroundScope)
        runCurrent()
        holder.startAutomatically()
        holder.onActionCompleted(TutorialStep.OpenQuickAdd)
        holder.onActionCompleted(TutorialStep.ChooseReserved)
        assertEquals(TutorialStep.CloseQuickAdd, holder.state.value.step)

        holder.onQuickAddDismissed()
        holder.onQuickAddDismissed()

        assertEquals(TutorialStep.OpenCollection, holder.state.value.step)
        assertEquals(0, repository.writeCalls)
    }

    @Test
    fun finishingRequiresTheLastStepAndStoresHistoryBeforeClosing() = runTest {
        val repository = FakeTutorialRepository()
        val holder = TutorialStateHolder(repository, backgroundScope)
        runCurrent()
        holder.startAutomatically()
        holder.finish()
        runCurrent()
        assertEquals(0, repository.writeCalls)
        advanceToFinish(holder)

        holder.finish()
        assertTrue(holder.state.value.isSaving)
        assertEquals(TutorialStep.Finish, holder.state.value.step)
        runCurrent()

        assertTrue(repository.seen)
        assertEquals(1, repository.writeCalls)
        assertNull(holder.state.value.step)
        assertFalse(holder.state.value.isSaving)
        assertFalse(holder.state.value.shouldAutoStart)
    }

    @Test
    fun completionKeepsReturningHomePendingUntilTheHostAcknowledgesIt() = runTest {
        for (finish in listOf(false, true)) {
            val repository = FakeTutorialRepository().apply { writeGate = CompletableDeferred() }
            val holder = TutorialStateHolder(repository, backgroundScope)
            runCurrent()
            holder.startAutomatically()
            if (finish) advanceToFinish(holder)

            if (finish) holder.finish() else holder.skip()
            runCurrent()
            assertFalse(holder.state.value.shouldReturnHome)
            repository.writeGate?.complete(Unit)
            runCurrent()

            assertTrue(repository.seen)
            assertFalse(holder.state.value.isActive)
            assertTrue(holder.state.value.shouldReturnHome)
            assertFalse(holder.startAgain())
            holder.onActionCompleted(TutorialStep.OpenQuickAdd)
            holder.retryLoad()
            runCurrent()
            assertTrue(holder.state.value.shouldReturnHome)

            holder.acknowledgeReturnHome()
            holder.acknowledgeReturnHome()
            assertFalse(holder.state.value.shouldReturnHome)
            assertEquals(1, repository.writeCalls)
            assertTrue(holder.startAgain())
        }
    }

    @Test
    fun skipStoresOnceAndIgnoresRapidActionsWhileTheWriteIsRunning() = runTest {
        val repository = FakeTutorialRepository().apply { writeGate = CompletableDeferred() }
        val holder = TutorialStateHolder(repository, backgroundScope)
        runCurrent()
        holder.startAutomatically()
        holder.onActionCompleted(TutorialStep.OpenQuickAdd)

        holder.skip()
        holder.skip()
        holder.onActionCompleted(TutorialStep.ChooseReserved)
        assertFalse(holder.startAgain())
        runCurrent()

        assertEquals(1, repository.writeCalls)
        assertEquals(TutorialStep.ChooseReserved, holder.state.value.step)
        assertTrue(holder.state.value.isSaving)
        repository.writeGate?.complete(Unit)
        runCurrent()
        assertTrue(repository.seen)
        assertFalse(holder.state.value.isActive)
    }

    @Test
    fun failedFinishKeepsTheGuideAndRetryOnlyRepeatsTheHistoryWrite() = runTest {
        val repository = FakeTutorialRepository().apply { writeFailures = 1 }
        val holder = TutorialStateHolder(repository, backgroundScope)
        runCurrent()
        holder.startAutomatically()
        advanceToFinish(holder)

        holder.finish()
        runCurrent()
        assertTrue(holder.state.value.hasSaveFailure)
        assertFalse(holder.state.value.isSaving)
        assertEquals(TutorialStep.Finish, holder.state.value.step)
        assertFalse(repository.seen)
        holder.retrySave()
        runCurrent()

        assertTrue(repository.seen)
        assertNull(holder.state.value.step)
        assertFalse(holder.state.value.hasSaveFailure)
        assertEquals(2, repository.writeCalls)
        assertEquals(1, repository.readCalls)
    }

    @Test
    fun failedSkipCanRetryWithoutAdvancingOrReplayingOtherActions() = runTest {
        val repository = FakeTutorialRepository().apply { writeFailures = 1 }
        val holder = TutorialStateHolder(repository, backgroundScope)
        runCurrent()
        holder.startAutomatically()
        holder.skip()
        runCurrent()

        assertEquals(TutorialStep.OpenQuickAdd, holder.state.value.step)
        holder.onActionCompleted(TutorialStep.OpenQuickAdd)
        assertEquals(TutorialStep.OpenQuickAdd, holder.state.value.step)
        holder.retrySave()
        runCurrent()

        assertNull(holder.state.value.step)
        assertTrue(repository.seen)
        assertEquals(2, repository.writeCalls)
    }

    @Test
    fun continuingAfterWriteFailureOnlySuppressesTheGuideForThisSession() = runTest {
        val repository = FakeTutorialRepository().apply { writeFailures = 1 }
        val holder = TutorialStateHolder(repository, backgroundScope)
        runCurrent()
        holder.startAutomatically()
        holder.skip()
        runCurrent()

        holder.continueWithoutSaving()
        runCurrent()

        assertNull(holder.state.value.step)
        assertFalse(holder.state.value.shouldAutoStart)
        assertFalse(holder.state.value.hasSaveFailure)
        assertTrue(holder.state.value.shouldReturnHome)
        assertFalse(holder.startAgain())
        holder.acknowledgeReturnHome()
        assertFalse(holder.state.value.shouldReturnHome)
        assertFalse(holder.startAutomatically())
        assertFalse(repository.seen)
        assertEquals(1, repository.writeCalls)
        val nextSession = TutorialStateHolder(repository, backgroundScope)
        runCurrent()
        assertTrue(nextSession.state.value.shouldAutoStart)
    }

    @Test
    fun initialReadFailureOffersRetryWithoutPretendingTheGuideWasSeen() = runTest {
        val repository = FakeTutorialRepository().apply { readFailures = 1 }
        val holder = TutorialStateHolder(repository, backgroundScope)
        runCurrent()

        assertTrue(holder.state.value.hasLoadFailure)
        assertFalse(holder.startAutomatically())
        holder.retryLoad()
        runCurrent()

        assertFalse(holder.state.value.hasLoadFailure)
        assertTrue(holder.state.value.shouldAutoStart)
        assertEquals(2, repository.readCalls)
        assertEquals(0, repository.writeCalls)
    }

    @Test
    fun continuingAfterReadFailureDoesNotWriteOrRestartTheGuide() = runTest {
        val repository = FakeTutorialRepository().apply { readFailures = 1 }
        val holder = TutorialStateHolder(repository, backgroundScope)
        runCurrent()

        holder.continueWithoutSaving()
        holder.retryLoad()
        runCurrent()

        assertNull(holder.state.value.step)
        assertFalse(holder.state.value.hasLoadFailure)
        assertFalse(holder.state.value.shouldAutoStart)
        assertFalse(holder.state.value.shouldReturnHome)
        holder.acknowledgeReturnHome()
        assertFalse(holder.state.value.shouldReturnHome)
        assertEquals(1, repository.readCalls)
        assertEquals(0, repository.writeCalls)
    }

    @Test
    fun lateInitialReadCannotOverwriteAReplayedGuide() = runTest {
        val repository = FakeTutorialRepository().apply {
            readGate = CompletableDeferred()
            uncancellableRead = true
        }
        val holder = TutorialStateHolder(repository, backgroundScope)
        runCurrent()

        assertTrue(holder.startAgain())
        holder.onActionCompleted(TutorialStep.OpenQuickAdd)
        repository.readGate?.complete(false)
        runCurrent()

        assertEquals(TutorialStep.ChooseReserved, holder.state.value.step)
        assertFalse(holder.state.value.isLoading)
        assertFalse(holder.state.value.shouldAutoStart)
    }

    @Test
    fun disposingAnUnfinishedGuideDoesNotRecordHistory() = runTest {
        val repository = FakeTutorialRepository()
        val owner = CoroutineScope(backgroundScope.coroutineContext + SupervisorJob())
        val holder = TutorialStateHolder(repository, owner)
        runCurrent()
        holder.startAutomatically()
        holder.onActionCompleted(TutorialStep.OpenQuickAdd)

        owner.cancel()
        runCurrent()

        assertFalse(repository.seen)
        assertEquals(0, repository.writeCalls)
        assertFalse(holder.startAgain())
    }

    @Test
    fun disposingDuringAWriteCancelsItWithoutRecordingHistory() = runTest {
        val repository = FakeTutorialRepository().apply { writeGate = CompletableDeferred() }
        val owner = CoroutineScope(backgroundScope.coroutineContext + SupervisorJob())
        val holder = TutorialStateHolder(repository, owner)
        runCurrent()
        holder.startAutomatically()
        holder.skip()
        runCurrent()

        owner.cancel()
        repository.writeGate?.complete(Unit)
        runCurrent()

        assertFalse(repository.seen)
        assertEquals(1, repository.writeCalls)
        assertFalse(holder.state.value.isSaving)
    }

    private fun advanceToFinish(holder: TutorialStateHolder) {
        TutorialStep.entries.dropLast(1).forEach(holder::onActionCompleted)
    }
}

private class FakeTutorialRepository(var seen: Boolean = false) : TutorialRepository {
    var readCalls = 0
    var writeCalls = 0
    var readFailures = 0
    var writeFailures = 0
    var readGate: CompletableDeferred<Boolean>? = null
    var writeGate: CompletableDeferred<Unit>? = null
    var uncancellableRead = false

    override suspend fun hasSeenIntro(): Boolean {
        readCalls++
        if (readFailures-- > 0) error("Fixture read failure")
        val gate = readGate
        return if (uncancellableRead && gate != null) {
            withContext(NonCancellable) { gate.await() }
        } else {
            gate?.await() ?: seen
        }
    }

    override suspend fun markIntroSeen() {
        writeCalls++
        writeGate?.await()
        if (writeFailures-- > 0) error("Fixture write failure")
        seen = true
    }
}
