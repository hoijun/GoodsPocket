package goods.pocket.app.data.repository

import goods.pocket.app.data.local.LocalStorageFailure
import goods.pocket.app.domain.repository.RepositoryFailure
import goods.pocket.app.domain.repository.RepositoryOperation
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch

internal suspend fun <T> repositoryRead(block: suspend () -> T): T =
    repositoryOperation(RepositoryOperation.READ, block)

internal suspend fun <T> repositoryWrite(block: suspend () -> T): T =
    repositoryOperation(RepositoryOperation.WRITE, block)

internal fun <T> Flow<T>.repositoryReads(): Flow<T> =
    catch { error -> throw translated(RepositoryOperation.READ, error) }

private suspend fun <T> repositoryOperation(
    operation: RepositoryOperation,
    block: suspend () -> T,
): T = try {
    block()
} catch (error: Exception) {
    throw translated(operation, error)
}

private fun translated(operation: RepositoryOperation, error: Throwable): Throwable = when (error) {
    is CancellationException, is RepositoryFailure -> error
    is LocalStorageFailure -> RepositoryFailure(operation, error.failure)
    else -> RepositoryFailure(operation, error)
}
