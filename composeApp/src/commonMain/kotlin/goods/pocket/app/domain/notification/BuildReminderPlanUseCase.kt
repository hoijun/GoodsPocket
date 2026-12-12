package goods.pocket.app.domain.notification

import goods.pocket.app.domain.collection.CollectionEntry
import goods.pocket.app.domain.collection.CollectionEntryStatus
import goods.pocket.app.domain.event.Event
import goods.pocket.app.domain.service.isoCalendarDateOrNull
import kotlin.time.Instant
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.LocalTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.atTime
import kotlinx.datetime.minus
import kotlinx.datetime.toInstant

class BuildReminderPlanUseCase {
    operator fun invoke(
        entries: List<CollectionEntry>,
        events: List<Event>,
        preferences: NotificationPreferences,
        messages: ReminderMessages,
        now: Instant,
        timeZone: TimeZone,
    ): List<ScheduledReminder> {
        require(preferences.isValid)
        val time = LocalTime(preferences.hour, preferences.minute)
        val days = messages.selectedDays(preferences)
        val result = mutableListOf<ScheduledReminder>()

        fun schedule(target: ReminderTarget, name: String, targetDate: String?) {
            val date = targetDate?.isoCalendarDateOrNull() ?: return
            val isReservation = target.kind == ReminderKind.RESERVATION
            for (day in days) {
                val scheduledDate = date.minus(day.daysBefore, DateTimeUnit.DAY)
                val instant = scheduledDate.atTime(time).toInstant(timeZone)
                if (instant < now) continue
                val template = if (isReservation) day.reservationMessage else day.eventMessage
                result += ScheduledReminder(
                    id = "${target.kind.name}:${target.id}:${day.daysBefore}",
                    target = target,
                    title = if (isReservation) messages.reservationTitle else messages.eventTitle,
                    body = template.replace("{name}", name),
                    scheduledDate = scheduledDate.toString(),
                    hour = time.hour,
                    minute = time.minute,
                    triggerAtMillis = instant.toEpochMilliseconds(),
                )
            }
        }

        if (preferences.reservationsEnabled) {
            for (entry in entries) {
                if (!entry.isAwaitingRelease) continue
                schedule(
                    target = ReminderTarget(ReminderKind.RESERVATION, entry.id),
                    name = entry.name,
                    targetDate = entry.releaseDate,
                )
            }
        }
        if (preferences.eventsEnabled) {
            for (event in events) {
                schedule(
                    target = ReminderTarget(ReminderKind.EVENT, event.id),
                    name = event.title,
                    targetDate = event.targetDate,
                )
            }
        }
        return result.distinctBy { it.id }
            .sortedWith(compareBy<ScheduledReminder> { it.triggerAtMillis }.thenBy { it.id })
    }
}

private val CollectionEntry.isAwaitingRelease: Boolean
    get() = status == CollectionEntryStatus.RESERVED &&
        canceledAt == null &&
        reservation?.receivedAt == null

private fun ReminderMessages.selectedDays(preferences: NotificationPreferences): List<ReminderDay> =
    buildList {
        if (preferences.dayBefore) {
            add(
                ReminderDay(
                    daysBefore = 1,
                    reservationMessage = reservationBefore,
                    eventMessage = eventBefore,
                ),
            )
        }
        if (preferences.dayOf) {
            add(
                ReminderDay(
                    daysBefore = 0,
                    reservationMessage = reservationToday,
                    eventMessage = eventToday,
                ),
            )
        }
    }

private data class ReminderDay(
    val daysBefore: Int,
    val reservationMessage: String,
    val eventMessage: String,
)
