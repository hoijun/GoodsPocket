package goods.pocket.app.domain.notification

import goods.pocket.app.domain.collection.CollectionEntry
import goods.pocket.app.domain.collection.CollectionEntryStatus
import goods.pocket.app.domain.collection.ReservationDetails
import goods.pocket.app.domain.event.Event
import goods.pocket.app.domain.event.EventType
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue
import kotlin.time.Instant
import kotlinx.datetime.TimeZone

class ReminderPlanTest {
    private val build = BuildReminderPlanUseCase()
    private val now = Instant.parse("2030-01-01T00:00:00Z")
    private val zone = TimeZone.of("Asia/Seoul")
    private val enabled = NotificationPreferences(reservationsEnabled = true, eventsEnabled = true)
    private val messages = ReminderMessages(
        "Reservation",
        "Event",
        "{name} tomorrow",
        "{name} today",
        "{name} tomorrow",
        "{name} today",
    )

    @Test
    fun schedulesBeforeAndOnTheDateAtTheSelectedLocalTime() {
        val result = build(listOf(entry()), listOf(event()), enabled, messages, now, zone)
        assertEquals(4, result.size)
        assertEquals(
            listOf("2030-01-01", "2030-01-01", "2030-01-02", "2030-01-02"),
            result.map { it.scheduledDate },
        )
        assertEquals(
            Instant.parse("2030-01-01T00:00:00Z").toEpochMilliseconds(),
            result.first().triggerAtMillis,
        )
        assertEquals(
            setOf("Bear tomorrow", "Bear today", "Visit tomorrow", "Visit today"),
            result.map { it.body }.toSet(),
        )
    }

    @Test
    fun singleDayChoicesKeepTheMatchingIdTimeAndMessageForEachKind() {
        val copy = messages.copy(
            reservationBefore = "Release tomorrow: {name}",
            reservationToday = "Release today: {name}",
            eventBefore = "Event tomorrow: {name}",
            eventToday = "Event today: {name}",
        )
        val reservations = listOf(entry())
        val events = listOf(event())
        val before = build(reservations, events, enabled.copy(dayOf = false), copy, now, zone)
        val today = build(reservations, events, enabled.copy(dayBefore = false), copy, now, zone)

        assertEquals(listOf("EVENT:event:1", "RESERVATION:same:1"), before.map { it.id })
        assertEquals(listOf("EVENT:event:0", "RESERVATION:same:0"), today.map { it.id })
        assertEquals(
            listOf("Event tomorrow: Visit", "Release tomorrow: Bear"),
            before.map { it.body },
        )
        assertEquals(listOf("Event today: Visit", "Release today: Bear"), today.map { it.body })
        assertTrue(before.all { it.triggerAtMillis == now.toEpochMilliseconds() })
        val nextDay = Instant.parse("2030-01-02T00:00:00Z")
        assertTrue(today.all { it.triggerAtMillis == nextDay.toEpochMilliseconds() })
    }

    @Test
    fun disabledSettingsAndInactiveReservationsHaveNoReminders() {
        assertTrue(
            build(
                listOf(entry()),
                listOf(event()),
                NotificationPreferences(),
                messages,
                now,
                zone,
            ).isEmpty(),
        )
        val inactive = listOf(
            entry().copy(status = CollectionEntryStatus.OWNED),
            entry().copy(id = "canceled", canceledAt = "2029-12-20T00:00:00Z"),
            entry().copy(
                id = "received",
                reservation = ReservationDetails(receivedAt = "2029-12-20T00:00:00Z"),
            ),
        )
        assertTrue(build(inactive, emptyList(), enabled, messages, now, zone).isEmpty())
    }

    @Test
    fun skipsPastInvalidAndMissingDatesWithoutInventingDates() {
        val entries =
            listOf(
                entry().copy(releaseDate = null),
                entry().copy(releaseDate = "2030-02-30"),
                entry().copy(releaseDate = "2029-12-30"),
            )
        assertTrue(
            build(
                entries,
                listOf(event().copy(targetDate = "bad")),
                enabled,
                messages,
                now,
                zone,
            ).isEmpty(),
        )
        assertEquals(
            2,
            build(
                listOf(entry()),
                listOf(event()),
                enabled,
                messages,
                Instant.parse("2030-01-01T00:00:00.001Z"),
                zone,
            ).size,
        )
    }

    @Test
    fun stableIdsKeepKindsSeparateAndChangesReplaceExistingReminder() {
        val initial =
            build(listOf(entry()), listOf(event().copy(id = "same")), enabled, messages, now, zone)
        assertEquals(4, initial.map { it.id }.toSet().size)
        val changed = build(
            listOf(entry().copy(name = "New", releaseDate = "2030-01-03")),
            listOf(event().copy(id = "same")),
            enabled.copy(hour = 18, minute = 25),
            messages,
            now,
            zone,
        )
        assertEquals(initial.map { it.id }.toSet(), changed.map { it.id }.toSet())
        assertTrue(
            changed.filter {
                it.target.kind == ReminderKind.RESERVATION
            }.all { it.body.startsWith("New") },
        )
        assertTrue(changed.all { it.hour == 18 && it.minute == 25 })
    }

    @Test
    fun handlesYearAndLeapDayBoundariesAndDstAsLocalDates() {
        val year = build(
            listOf(entry().copy(releaseDate = "2031-01-01")),
            emptyList(),
            enabled,
            messages,
            now,
            zone,
        )
        assertEquals(listOf("2030-12-31", "2031-01-01"), year.map { it.scheduledDate })
        val leap = build(
            listOf(entry().copy(releaseDate = "2032-03-01")),
            emptyList(),
            enabled,
            messages,
            now,
            zone,
        )
        assertEquals("2032-02-29", leap.first().scheduledDate)
        val dst = build(
            listOf(entry().copy(releaseDate = "2030-03-10")),
            emptyList(),
            enabled,
            messages,
            now,
            TimeZone.of("America/New_York"),
        )
        assertEquals(23 * 60 * 60 * 1000L, dst[1].triggerAtMillis - dst[0].triggerAtMillis)
    }

    @Test
    fun validatesSelectedTimeAndRequiresAtLeastOneDayWhenEnabled() {
        assertFailsWith<IllegalArgumentException> {
            build(emptyList(), emptyList(), enabled.copy(hour = 24), messages, now, zone)
        }
        assertFailsWith<IllegalArgumentException> {
            build(emptyList(), emptyList(), enabled.copy(minute = -1), messages, now, zone)
        }
        assertFailsWith<IllegalArgumentException> {
            build(
                emptyList(),
                emptyList(),
                enabled.copy(dayBefore = false, dayOf = false),
                messages,
                now,
                zone,
            )
        }
        assertTrue(
            build(
                emptyList(),
                emptyList(),
                NotificationPreferences(
                    dayBefore = false,
                    dayOf = false,
                ),
                messages,
                now,
                zone,
            ).isEmpty(),
        )
    }

    private fun entry() = CollectionEntry(
        "same",
        "Bear",
        "goods",
        CollectionEntryStatus.RESERVED,
        releaseDate = "2030-01-02",
        createdAt = "2029-01-01T00:00:00Z",
        updatedAt = "2029-01-01T00:00:00Z",
    )

    private fun event() = Event(
        "event",
        "Visit",
        EventType.OFFLINE_EVENT,
        "2030-01-02",
        createdAt = "2029-01-01T00:00:00Z",
        updatedAt = "2029-01-01T00:00:00Z",
    )
}
