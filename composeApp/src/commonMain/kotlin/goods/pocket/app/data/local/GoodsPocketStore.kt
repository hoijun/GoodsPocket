package goods.pocket.app.data.local

import app.cash.sqldelight.Query
import app.cash.sqldelight.coroutines.asFlow
import app.cash.sqldelight.db.SqlDriver
import goods.pocket.app.db.GoodsPocketDatabase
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

    suspend fun <T> read(block: (GoodsPocketDatabase) -> T): T = execute(block)

    suspend fun <T> write(block: (GoodsPocketDatabase) -> T): T = execute(block)

    fun <Row : Any> observe(query: (GoodsPocketDatabase) -> Query<Row>): Flow<List<Row>> = flow {
        val observable = read(query)
        emitAll(
            observable.asFlow().map { currentQuery ->
                read {
                    currentQuery.executeAsList()
                }
            },
        )
    }.catch { error -> throw storageFailure(error) }.flowOn(dispatcher)

    private suspend fun <T> execute(block: (GoodsPocketDatabase) -> T): T =
        withContext(dispatcher) {
            mutex.withLock {
                try {
                    block(database())
                } catch (error: Exception) {
                    throw storageFailure(error)
                }
            }
        }
}

private fun storageFailure(error: Throwable): Throwable = when (error) {
    is CancellationException, is LocalStorageFailure -> error
    else -> LocalStorageFailure(error)
}
