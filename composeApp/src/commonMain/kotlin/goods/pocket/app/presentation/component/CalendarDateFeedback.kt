package goods.pocket.app.presentation.component

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import goods.pocket.app.domain.service.isIsoCalendarDate
import goods.pocket.app.presentation.i18n.tr
import goodspocket.composeapp.generated.resources.Res
import goodspocket.composeapp.generated.resources.invalid_calendar_date

@Composable
internal fun CalendarDateFeedback(value: String) {
    if (value.isNotBlank() && !value.trim().isIsoCalendarDate()) {
        Text(
            text = tr(Res.string.invalid_calendar_date),
            color = MaterialTheme.colorScheme.error,
            style = MaterialTheme.typography.bodySmall,
        )
    }
}
