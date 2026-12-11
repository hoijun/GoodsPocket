@file:OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)

package goods.pocket.app.data.notification

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest

class IosNotificationTransactionTest {
    @Test
    fun replacementOwnerWaitsForCanceledOwnersNativeCallbackTransaction() = runTest {
        val pendingIds = mutableSetOf("existing")
        val firstStarted = CompletableDeferred<Unit>()
        val firstCallback = CompletableDeferred<Unit>()
        val firstOwner = CoroutineScope(
            backgroundScope.coroutineContext + Job(backgroundScope.coroutineContext[Job]),
        )
        val first = firstOwner.launch {
            IosNotificationTransaction.run {
                pendingIds.clear()
                firstStarted.complete(Unit)
                firstCallback.await()
                pendingIds += "old"
            }
        }
        runCurrent()
        assertTrue(firstStarted.isCompleted)
        firstOwner.cancel()
        assertFalse(first.isCompleted)
        val replacement = backgroundScope.launch {
            IosNotificationTransaction.run {
                pendingIds.clear()
                pendingIds += "new"
            }
        }
        runCurrent()
        firstCallback.complete(Unit)
        runCurrent()
        first.join()
        replacement.join()

        assertEquals(setOf("new"), pendingIds)
        assertTrue(first.isCancelled)
    }

    @Test
    fun canceledWaitingOwnerDoesNotApplyItsStaleDesiredSet() = runTest {
        val firstStarted = CompletableDeferred<Unit>()
        val firstCallback = CompletableDeferred<Unit>()
        val first = backgroundScope.launch {
            IosNotificationTransaction.run {
                firstStarted.complete(Unit)
                firstCallback.await()
            }
        }
        runCurrent()
        assertTrue(firstStarted.isCompleted)
        var staleBlockRan = false
        val waitingOwner = CoroutineScope(
            backgroundScope.coroutineContext + Job(backgroundScope.coroutineContext[Job]),
        )
        val waiting = waitingOwner.launch {
            IosNotificationTransaction.run { staleBlockRan = true }
        }
        runCurrent()
        waitingOwner.cancel()
        firstCallback.complete(Unit)
        runCurrent()
        first.join()
        waiting.join()

        assertFalse(staleBlockRan)
        assertTrue(waiting.isCancelled)
    }

    @Test
    fun failingNativeTransactionReleasesTheGateForTheNextDesiredSet() = runTest {
        val pendingIds = mutableSetOf("existing")
        val failure = assertFailsWith<IllegalStateException> {
            IosNotificationTransaction.run {
                pendingIds.clear()
                error("Native callback failed")
            }
        }
        IosNotificationTransaction.run {
            pendingIds.clear()
            pendingIds += "new"
        }

        assertEquals("Native callback failed", failure.message)
        assertEquals(setOf("new"), pendingIds)
    }
}
