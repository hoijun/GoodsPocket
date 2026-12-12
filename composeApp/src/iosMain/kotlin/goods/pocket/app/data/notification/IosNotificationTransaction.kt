package goods.pocket.app.data.notification

import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/** Owns completion of one native notification reconciliation across presentation owners. */
internal object IosNotificationTransaction {
    // All gateways address the same process-wide UNUserNotificationCenter resource.
    private val mutex = Mutex()

    suspend fun <T> run(block: suspend () -> T): T {
        currentCoroutineContext().ensureActive()
        return mutex.withLock {
            currentCoroutineContext().ensureActive()
            // Native callback operations cannot be canceled. Complete the current desired-set
            // reconciliation before a replacement owner can begin applying a newer one.
            val result = withContext(NonCancellable) { block() }
            currentCoroutineContext().ensureActive()
            result
        }
    }
}
