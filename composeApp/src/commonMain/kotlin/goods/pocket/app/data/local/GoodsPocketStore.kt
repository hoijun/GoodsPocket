package goods.pocket.app.data.local

import app.cash.sqldelight.Query
import app.cash.sqldelight.coroutines.asFlow
import app.cash.sqldelight.db.SqlDriver
import goods.pocket.app.db.GoodsPocketDatabase
import goods.pocket.app.domain.repository.RepositoryFailure
import goods.pocket.app.domain.repository.RepositoryOperation
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

class GoodsPocketStore(
    private val driverProvider: () -> SqlDriver,
    private val dispatcher: CoroutineDispatcher,
) {
    private val mutex = Mutex()
    private var driver: SqlDriver? = null
    private var database: GoodsPocketDatabase? = null
    private var isClosed = false
    private val closeJob: Deferred<Unit> by lazy {
        // Teardown outlives the canceled presentation scope, then releases its own scope.
        val closingScope = CoroutineScope(SupervisorJob() + dispatcher)
        closingScope.async<Unit> {
            mutex.withLock {
                isClosed = true
                val openedDriver = driver
                driver = null
                database = null
                openedDriver?.close()
            }
        }.also { job -> job.invokeOnCompletion { closingScope.cancel() } }
    }

    fun close(): Deferred<Unit> = closeJob

    private fun database(): GoodsPocketDatabase {
        check(!isClosed) { "GoodsPocket store is closed" }
        database?.let { return it }
        val openedDriver = driverProvider()
        try {
            openedDriver.execute(null, "PRAGMA foreign_keys = ON", 0)
            return GoodsPocketDatabase(openedDriver).also {
                driver = openedDriver
                database = it
            }
        } catch (error: Exception) {
            try {
                openedDriver.close()
            } catch (closeError: Exception) {
                error.addSuppressed(closeError)
            }
            throw error
        }
    }

    suspend fun <T> read(block: (GoodsPocketDatabase) -> T): T =
        execute(RepositoryOperation.READ, block)

    suspend fun <T> write(block: (GoodsPocketDatabase) -> T): T =
        execute(RepositoryOperation.WRITE, block)

    fun <Row : Any, Model> observe(
        query: (GoodsPocketDatabase) -> Query<Row>,
        mapper: (Row) -> Model,
        order: Comparator<Model>? = null,
    ): Flow<List<Model>> = flow {
        val observable = read(query)
        emitAll(
            observable.asFlow().map { currentQuery ->
                read {
                    val models = currentQuery.executeAsList().map(mapper)
                    if (order == null) models else models.sortedWith(order)
                }
            },
        )
    }.flowOn(dispatcher).catch { error -> throw translated(RepositoryOperation.READ, error) }

    private suspend fun <T> execute(
        operation: RepositoryOperation,
        block: (GoodsPocketDatabase) -> T,
    ): T = withContext(dispatcher) {
        mutex.withLock {
            try {
                block(database())
            } catch (error: Exception) {
                throw translated(operation, error)
            }
        }
    }
}

private fun translated(operation: RepositoryOperation, error: Throwable): Throwable = when (error) {
    is CancellationException, is RepositoryFailure -> error
    else -> RepositoryFailure(operation, error)
}
