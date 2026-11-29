package goods.pocket.app.data

import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import app.cash.sqldelight.db.SqlDriver
import app.cash.sqldelight.driver.jdbc.sqlite.JdbcSqliteDriver
import goods.pocket.app.createPresentationSessionOwner
import goods.pocket.app.data.local.GoodsPocketStore
import goods.pocket.app.db.GoodsPocketDatabase
import goods.pocket.app.di.GoodsPocketAppModule
import goods.pocket.app.domain.repository.RepositoryFailure
import goods.pocket.app.presentation.PresentationSessionViewModel
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.koin.core.KoinApplication
import org.koin.core.error.ClosedScopeException
import org.koin.dsl.koinApplication
import org.koin.dsl.module
import org.koin.ksp.generated.module

@OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
class DriverLifecycleTest {
    @Test
    fun `closing an unused store does not initialize a driver`() = runTest {
        var created = 0
        val store = GoodsPocketStore({
            created++
            error("Unexpected initialization")
        }, StandardTestDispatcher(testScheduler))

        store.close().join()
        store.close().join()

        assertEquals(0, created)
        assertFailsWith<RepositoryFailure> { store.read { } }
        assertEquals(0, created)
    }

    @Test
    fun `closing an opened store closes its driver once and rejects later operations`() = runTest {
        val native = JdbcSqliteDriver(JdbcSqliteDriver.IN_MEMORY)
        GoodsPocketDatabase.Schema.create(native)
        var closes = 0
        val driver = object : SqlDriver by native {
            override fun close() {
                closes++
                native.close()
            }
        }
        val store = GoodsPocketStore({ driver }, StandardTestDispatcher(testScheduler))
        store.read { it.goodsPocketDatabaseQueries.selectEntries().executeAsList() }

        val first = store.close()
        val repeated = store.close()
        first.join()
        repeated.join()

        assertEquals(1, closes)
        assertFailsWith<RepositoryFailure> { store.read { error("Read after close") } }
        assertFailsWith<RepositoryFailure> { store.write { error("Write after close") } }
    }

    @Test
    fun `failed initialization closes the created driver and allows a fresh retry`() = runTest {
        val attempts = AtomicInteger()
        val closes = AtomicInteger()
        val store = GoodsPocketStore({
            val native = JdbcSqliteDriver(JdbcSqliteDriver.IN_MEMORY)
            val attempt = attempts.incrementAndGet()
            if (attempt == 1) native.close()
            object : SqlDriver by native {
                override fun close() {
                    closes.incrementAndGet()
                    native.close()
                }
            }
        }, StandardTestDispatcher(testScheduler))

        assertFailsWith<RepositoryFailure> { store.read { } }
        assertEquals(1, closes.get())
        store.read { }
        store.close().join()

        assertEquals(2, attempts.get())
        assertEquals(2, closes.get())
    }

    @Test
    fun `final session owner closes driver before dropping the generated graph`() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        Dispatchers.setMain(dispatcher)
        val native = JdbcSqliteDriver(JdbcSqliteDriver.IN_MEMORY)
        GoodsPocketDatabase.Schema.create(native)
        var closes = 0
        var graphIsOpenAtDriverClose = false
        lateinit var graph: KoinApplication
        lateinit var store: GoodsPocketStore
        store = GoodsPocketStore({
            object : SqlDriver by native {
                override fun close() {
                    graphIsOpenAtDriverClose = graph.koin.get<GoodsPocketStore>() === store
                    closes++
                    native.close()
                }
            }
        }, dispatcher)
        graph = koinApplication {
            modules(GoodsPocketAppModule().module, module { single { store } })
        }
        val owners = ViewModelStore()
        val factory = viewModelFactory {
            initializer { createPresentationSessionOwner(graph) }
        }
        try {
            val owner = ViewModelProvider.create(
                owners,
                factory,
            )[PresentationSessionViewModel::class]
            runCurrent()
            assertTrue(owner.session.collection.state.value.hasLoaded)
            owners.clear()
            runCurrent()
            assertTrue(graphIsOpenAtDriverClose)
            assertEquals(1, closes)
            assertFailsWith<ClosedScopeException> { graph.koin.get<GoodsPocketStore>() }
            owners.clear()
            store.close().join()
            assertEquals(1, closes)
        } finally {
            owners.clear()
            store.close().join()
            graph.close()
            Dispatchers.resetMain()
        }
    }

    @Test
    fun `close waits for an in flight transaction on the data dispatcher`() = runTest {
        val native = JdbcSqliteDriver(JdbcSqliteDriver.IN_MEMORY)
        GoodsPocketDatabase.Schema.create(native)
        val entered = CountDownLatch(1)
        val release = CountDownLatch(1)
        val closes = AtomicInteger()
        val store = GoodsPocketStore({
            object : SqlDriver by native {
                override fun close() {
                    closes.incrementAndGet()
                    native.close()
                }
            }
        }, Dispatchers.IO)
        val write = async(Dispatchers.IO) {
            store.write { database ->
                database.transaction {
                    entered.countDown()
                    check(release.await(5, TimeUnit.SECONDS))
                    database.goodsPocketDatabaseQueries.selectEntries().executeAsList()
                }
            }
        }
        try {
            assertTrue(entered.await(5, TimeUnit.SECONDS))
            val close = store.close()
            assertEquals(0, closes.get())
            release.countDown()
            write.await()
            close.join()
            assertEquals(1, closes.get())
        } finally {
            release.countDown()
            store.close().join()
        }
    }
}
