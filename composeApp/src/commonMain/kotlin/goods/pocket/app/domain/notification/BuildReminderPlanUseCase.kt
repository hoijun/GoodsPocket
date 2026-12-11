package goods.pocket.app.domain.notification

import goods.pocket.app.domain.collection.CollectionEntry
import goods.pocket.app.domain.collection.CollectionEntryStatus
import goods.pocket.app.domain.event.Event
import goods.pocket.app.domain.service.isIsoCalendarDate
import kotlin.time.Instant
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.TimeZone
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
        require(preferences.hour in 0..23 && preferences.minute in 0..59)
        require(
            (!preferences.reservationsEnabled && !preferences.eventsEnabled) ||
                preferences.dayBefore ||
                preferences.dayOf,
        )
        val result = mutableListOf<ScheduledReminder>()
        if (preferences.reservationsEnabled) {
            entries.filter {
                it.status == CollectionEntryStatus.RESERVED &&
                    it.canceledAt == null &&
                    it.reservation?.receivedAt == null
            }.forEach { entry ->
                result += reminders(
                    ReminderTarget(ReminderKind.RESERVATION, entry.id), entry.name,
                    entry.releaseDate, preferences, messages.reservationTitle,
                    messages.reservationBefore, messages.reservationToday, now, timeZone,
                )
            }
        }
        if (preferences.eventsEnabled) {
            events.forEach { event ->
                result += reminders(
                    ReminderTarget(ReminderKind.EVENT, event.id), event.title, event.targetDate,
                    preferences, messages.eventTitle, messages.eventBefore, messages.eventToday,
                    now, timeZone,
                )
            }
        }
        return result.distinctBy { it.id }
            .sortedWith(compareBy<ScheduledReminder> { it.triggerAtMillis }.thenBy { it.id })
    }
}

private fun reminders(
    target: ReminderTarget,
    name: String,
    targetDate: String?,
    preferences: NotificationPreferences,
    title: String,
    beforeMessage: String,
    todayMessage: String,
    now: Instant,
    timeZone: TimeZone,
): List<ScheduledReminder> {
    if (targetDate == null || !targetDate.isIsoCalendarDate()) return emptyList()
    val date = LocalDate.parse(targetDate)
    return buildList {
        for (daysBefore in listOf(1, 0)) {
            if (daysBefore == 1 &&
                !preferences.dayBefore ||
                daysBefore == 0 &&
                !preferences.dayOf
            ) {
                continue
            }
            val scheduledDate = date.minus(daysBefore, DateTimeUnit.DAY)
            val instant = LocalDateTime(
                scheduledDate.year,
                scheduledDate.month,
                scheduledDate.day,
                preferences.hour,
                preferences.minute,
            ).toInstant(timeZone)
            if (instant < now) continue
            add(
                ScheduledReminder(
                    id = "${target.kind.name}:${target.id}:$daysBefore",
                    target = target,
                    title = title,
                    body = (if (daysBefore == 1) beforeMessage else todayMessage)
                        .replace("{name}", name),
                    scheduledDate = scheduledDate.toString(),
                    hour = preferences.hour,
                    minute = preferences.minute,
                    triggerAtMillis = instant.toEpochMilliseconds(),
                ),
            )
        }
    }
}
