package goods.pocket.app.presentation.time

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import goods.pocket.app.domain.service.AppClock
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

class CurrentDateViewModel(
    private val clock: AppClock,
    scope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate),
) : ViewModel(scope) {
    private val _date = MutableStateFlow(clock.currentDate())
    val date: StateFlow<String> = _date.asStateFlow()

    init {
        viewModelScope.launch {
            while (isActive) {
                delay(DATE_REFRESH_INTERVAL_MILLIS)
                refresh()
            }
        }
    }

    fun refresh() {
        _date.value = clock.currentDate()
    }
}

private const val DATE_REFRESH_INTERVAL_MILLIS: Long = 60_000L
