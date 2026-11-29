@file:OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)

package goods.pocket.app.presentation.settings

import goods.pocket.app.domain.settings.AppPreference
import goods.pocket.app.domain.settings.SettingsRepository
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest

class SettingsRecoveryTest {
    @Test
    fun successfulLanguageWriteReflectsSavedPreferencesWhileFailedReadRestarts() = runTest {
        val repository = RecoverySettingsRepository(storedPreferences)
        val holder = SettingsStateHolder(repository, backgroundScope)
        repository.reads.send(Result.success(storedPreferences))
        runCurrent()
        repository.reads.send(Result.failure(IllegalStateException("Fixture read failure")))
        runCurrent()
        assertTrue(holder.state.value.hasLoadFailure)
        assertTrue(holder.state.value.canEdit)

        holder.updateLanguage("en")
        runCurrent()

        val saved = storedPreferences.copy(languageCode = "en")
        assertEquals(saved, repository.stored)
        assertEquals(saved, holder.state.value.preferences)
        assertEquals(listOf(saved), repository.attempts)
        assertFalse(holder.state.value.command.hasFailure)

        repository.reads.send(Result.success(saved))
        runCurrent()
        assertEquals(saved, holder.state.value.preferences)
        assertFalse(holder.state.value.isLoading)
        assertFalse(holder.state.value.hasLoadFailure)
    }

    @Test
    fun repeatedLanguageChangesUseLatestSavedPreferencesWhileReadIsDelayed() = runTest {
        val repository = RecoverySettingsRepository(storedPreferences)
        val holder = SettingsStateHolder(repository, backgroundScope)
        repository.reads.send(Result.success(storedPreferences))
        runCurrent()
        repository.reads.send(Result.failure(IllegalStateException("Fixture read failure")))
        runCurrent()

        for (languageCode in listOf("en", "ko", "en")) {
            holder.updateLanguage(languageCode)
            runCurrent()
            val saved = storedPreferences.copy(languageCode = languageCode)
            assertEquals(saved, repository.stored)
            assertEquals(saved, holder.state.value.preferences)
            assertTrue(holder.state.value.canEdit)
        }

        assertEquals(
            listOf("en", "ko", "en").map { storedPreferences.copy(languageCode = it) },
            repository.attempts,
        )
        repository.reads.send(Result.success(repository.stored))
        runCurrent()
        assertEquals(repository.stored, holder.state.value.preferences)
        assertFalse(holder.state.value.isLoading)
    }

    @Test
    fun failedLanguageWriteRetainsPreferencesAndRetriesOnlyLatestSelectedChoice() = runTest {
        val repository = RecoverySettingsRepository(storedPreferences)
        val holder = SettingsStateHolder(repository, backgroundScope)
        repository.reads.send(Result.success(storedPreferences))
        runCurrent()
        repository.reads.send(Result.failure(IllegalStateException("Fixture read failure")))
        runCurrent()
        repository.remainingWriteFailures = 2

        holder.updateLanguage("en")
        runCurrent()
        assertTrue(holder.state.value.command.hasFailure)
        assertEquals(storedPreferences, holder.state.value.preferences)
        assertEquals(storedPreferences, repository.stored)

        holder.updateLanguage("ko")
        runCurrent()
        assertTrue(holder.state.value.command.hasFailure)
        holder.command.retry()
        runCurrent()

        assertEquals(
            listOf(
                storedPreferences.copy(languageCode = "en"),
                storedPreferences,
                storedPreferences,
            ),
            repository.attempts,
        )
        assertEquals(storedPreferences, holder.state.value.preferences)
        assertEquals(storedPreferences, repository.stored)
        assertFalse(holder.state.value.command.hasFailure)
        repository.reads.send(Result.success(storedPreferences))
        runCurrent()
        assertFalse(holder.state.value.hasLoadFailure)
    }

    @Test
    fun readFailureAfterSuccessfulWriteKeepsSavedLanguageAndNeverReplaysWrite() = runTest {
        val repository = RecoverySettingsRepository(storedPreferences)
        val holder = SettingsStateHolder(repository, backgroundScope)
        repository.reads.send(Result.success(storedPreferences))
        runCurrent()

        holder.updateLanguage("en")
        runCurrent()
        repository.reads.send(Result.failure(IllegalStateException("Fixture refresh failure")))
        runCurrent()

        val saved = storedPreferences.copy(languageCode = "en")
        assertTrue(holder.state.value.hasLoadFailure)
        assertEquals(saved, holder.state.value.preferences)
        assertFalse(holder.state.value.command.hasFailure)
        holder.command.retry()
        runCurrent()
        assertEquals(listOf(saved), repository.attempts)

        holder.retryLoad()
        runCurrent()
        assertEquals(saved, holder.state.value.preferences)
        repository.reads.send(Result.success(saved))
        runCurrent()
        assertFalse(holder.state.value.hasLoadFailure)
        assertFalse(holder.state.value.isLoading)
        assertEquals(listOf(saved), repository.attempts)
    }

    @Test
    fun initialReadFailureBlocksLanguageWritesUntilPreferencesAreLoaded() = runTest {
        val repository = RecoverySettingsRepository(storedPreferences)
        val holder = SettingsStateHolder(repository, backgroundScope)
        repository.reads.send(Result.failure(IllegalStateException("Fixture initial read failure")))
        runCurrent()

        holder.updateLanguage("en")
        runCurrent()
        assertFalse(holder.state.value.canEdit)
        assertFalse(holder.state.value.hasLoaded)
        assertTrue(repository.attempts.isEmpty())

        holder.retryLoad()
        repository.reads.send(Result.success(storedPreferences))
        runCurrent()
        assertTrue(holder.state.value.canEdit)
        assertEquals(storedPreferences, holder.state.value.preferences)
        assertTrue(repository.attempts.isEmpty())
    }

    private val storedPreferences = AppPreference(
        currencyCode = "USD",
        dateFormat = "dd/MM/yyyy",
        languageCode = "ko",
    )
}

private class RecoverySettingsRepository(initial: AppPreference) : SettingsRepository {
    val reads = Channel<Result<AppPreference>>(Channel.UNLIMITED)
    val attempts = mutableListOf<AppPreference>()
    var stored = initial
        private set
    var remainingWriteFailures = 0

    override fun observePreferences(): Flow<AppPreference> = reads.receiveAsFlow().map {
        it.getOrThrow()
    }

    override suspend fun getAppPreferences(): AppPreference = stored

    override suspend fun updateAppPreferences(preferences: AppPreference) {
        attempts.add(preferences)
        if (remainingWriteFailures > 0) {
            remainingWriteFailures--
            error("Fixture write failure")
        }
        stored = preferences
    }
}
