@file:OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)

package goods.pocket.app.presentation.settings

import goods.pocket.app.domain.settings.AppPreference
import goods.pocket.app.domain.settings.SettingsRepository
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest

class SettingsFormatTest {
    @Test
    fun selectingCurrencyDoesNotSaveUntilConfirmedAndPreservesOtherPreferences() = runTest {
        val repository = FormatSettingsRepository()
        val holder = SettingsViewModel(repository, backgroundScope)
        runCurrent()
        holder.openFormatEditor(SettingsFormat.CURRENCY)
        holder.selectFormat("USD")
        assertEquals("KRW", repository.stored.value.currencyCode)
        holder.saveFormat()
        runCurrent()
        assertEquals(AppPreference(currencyCode = "USD"), repository.stored.value)
        assertNull(holder.state.value.formatEditor)
    }

    @Test
    fun dateFormatFailureRetainsDraftAndRetrySavesOnce() = runTest {
        val repository = FormatSettingsRepository().apply { failNextWrite = true }
        val holder = SettingsViewModel(repository, backgroundScope)
        runCurrent()
        holder.openFormatEditor(SettingsFormat.DATE)
        holder.selectFormat("dd/MM/yyyy")
        var savedCount = 0
        holder.saveFormat { savedCount++ }
        runCurrent()
        assertEquals(0, savedCount)
        assertTrue(holder.state.value.command.hasFailure)
        assertEquals("dd/MM/yyyy", holder.state.value.formatEditor?.selectedValue)
        assertEquals("yyyy-MM-dd", repository.stored.value.dateFormat)
        holder.command.retry()
        runCurrent()
        assertEquals(1, savedCount)
        assertEquals("dd/MM/yyyy", repository.stored.value.dateFormat)
        assertEquals("KRW", repository.stored.value.currencyCode)
        assertNull(holder.state.value.formatEditor)
        assertFalse(holder.state.value.command.hasFailure)
        holder.command.retry()
        runCurrent()
        assertEquals(2, repository.attempts)
    }

    @Test
    fun dismissingFormatSelectionDoesNotWriteAndUnsupportedValuesAreIgnored() = runTest {
        val repository = FormatSettingsRepository()
        val holder = SettingsViewModel(repository, backgroundScope)
        runCurrent()
        holder.openFormatEditor(SettingsFormat.CURRENCY)
        holder.selectFormat("INVALID")
        runCurrent()
        assertEquals("KRW", holder.state.value.formatEditor?.selectedValue)
        holder.selectFormat("JPY")
        holder.dismissFormatEditor()
        runCurrent()
        assertNull(holder.state.value.formatEditor)
        assertEquals(0, repository.attempts)
    }
}

private class FormatSettingsRepository : SettingsRepository {
    val stored = MutableStateFlow(AppPreference())
    var failNextWrite = false
    var attempts = 0
    override fun observePreferences(): Flow<AppPreference> = stored
    override suspend fun getAppPreferences(): AppPreference = stored.value
    override suspend fun updateAppPreferences(preferences: AppPreference) {
        attempts++
        if (failNextWrite) {
            failNextWrite = false
            error("Fixture write failure")
        }
        stored.value = preferences
    }
}
