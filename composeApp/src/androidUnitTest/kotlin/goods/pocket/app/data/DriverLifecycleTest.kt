package goods.pocket.app.data

import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import app.cash.sqldelight.db.SqlDriver
import app.cash.sqldelight.driver.jdbc.sqlite.JdbcSqliteDriver
import goods.pocket.app.AppGraphOwner
import goods.pocket.app.createAppGraphOwner
import goods.pocket.app.data.local.GoodsPocketStore
import goods.pocket.app.data.local.LocalStorageFailure
import goods.pocket.app.db.GoodsPocketDatabase
import goods.pocket.app.di.GoodsPocketAppModule
import goods.pocket.app.presentation.collection.CollectionViewModel
import goods.pocket.app.presentation.home.HomeViewModel
import goods.pocket.app.presentation.preferences.AppPreferencesViewModel
import goods.pocket.app.presentation.time.CurrentDateViewModel
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.koin.core.KoinApplication
import org.koin.core.error.ClosedScopeException
import org.koin.core.parameter.parametersOf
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
        assertFailsWith<LocalStorageFailure> { store.read { } }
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
        assertFailsWith<LocalStorageFailure> { store.read { error("Read after close") } }
        assertFailsWith<LocalStorageFailure> { store.write { error("Write after close") } }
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

        assertFailsWith<LocalStorageFailure> { store.read { } }
        assertEquals(1, closes.get())
        store.read { }
        store.close().join()

        assertEquals(2, attempts.get())
        assertEquals(2, closes.get())
    }

    @Test
    fun `final graph owner closes driver before dropping the generated graph`() = runTest {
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
            modules(
                GoodsPocketAppModule().module,
                module {
                    single { store }
                    single<CoroutineDispatcher> { dispatcher }
                    single<goods.pocket.app.domain.notification.NotificationGateway> {
                        goods.pocket.app.testing.TestNotificationGateway()
                    }
                },
            )
        }
        val owners = ViewModelStore()
        val factory = viewModelFactory {
            initializer { createAppGraphOwner(graph) }
        }
        try {
            val owner = ViewModelProvider.create(
                owners,
                factory,
            )[AppGraphOwner::class]
            val preferences = ViewModelProvider.create(
                owner.viewModelStore,
                viewModelFactory {
                    initializer { owner.koin.get<AppPreferencesViewModel>() }
                },
            )[AppPreferencesViewModel::class]
            val date = ViewModelProvider.create(
                owner.viewModelStore,
                viewModelFactory {
                    initializer { owner.koin.get<CurrentDateViewModel>() }
                },
            )[CurrentDateViewModel::class]
            val collection = ViewModelProvider.create(
                owner.viewModelStore,
                viewModelFactory {
                    initializer {
                        owner.koin.get<CollectionViewModel> {
                            parametersOf(preferences.currencyCode)
                        }
                    }
                },
            )[CollectionViewModel::class]
            val home = ViewModelProvider.create(
                owner.viewModelStore,
                viewModelFactory {
                    initializer {
                        owner.koin.get<HomeViewModel> {
                            parametersOf(date.date, preferences.currencyCode)
                        }
                    }
                },
            )[HomeViewModel::class]
            runCurrent()
            assertTrue(preferences.state.value.hasLoaded)
            assertTrue(collection.state.value.hasLoaded)
            assertTrue(home.state.value.hasLoaded)
            assertEquals(preferences.currencyCode.value, home.state.value.summary.currencyCode)
            assertEquals(date.date.value, home.state.value.currentDate)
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
