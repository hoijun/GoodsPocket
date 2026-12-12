package goods.pocket.app.presentation.time

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combineTransform

internal data class MonthlyProjection<T>(val month: String, val value: T)

internal data class DailyProjection<T>(val date: String, val value: T)

/** The two date observers can update in either order when the month changes. */
internal fun <M, D, R> combineForSameMonth(
    monthly: Flow<MonthlyProjection<M>>,
    daily: Flow<DailyProjection<D>>,
    project: (M, D, String) -> R,
): Flow<R> = combineTransform(monthly, daily) { summary, calendar ->
    if (summary.month == calendar.date.take(7)) {
        emit(project(summary.value, calendar.value, calendar.date))
    }
}
