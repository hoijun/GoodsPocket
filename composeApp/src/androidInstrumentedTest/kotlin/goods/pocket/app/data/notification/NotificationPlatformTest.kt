package goods.pocket.app.data.notification

import android.content.Context
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import goods.pocket.app.domain.notification.ReminderKind
import goods.pocket.app.domain.notification.ReminderTarget
import goods.pocket.app.domain.notification.ScheduledReminder
import java.util.TimeZone
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertSame
import kotlin.test.assertTrue
import kotlinx.coroutines.CancellationException
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class NotificationPlatformTest {
    @Test
    fun selectiveCancellationPreservesOtherAlarmsAndTheirDeliveryStateAcrossReopening() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val preferencesName = "notification-platform-selective-test"
        var now = 0L
        fun openRegistry() = AndroidReminderRegistry(
            context,
            preferencesName,
            nowMillis = { now },
            timeZone = { TimeZone.getTimeZone("UTC") },
        )
        val registry = openRegistry()
        try {
            for (disabled in ReminderKind.entries) {
                now = 0L
                val enabled = ReminderKind.entries.single { it != disabled }
                val removed = sampleReminder().copy(
                    id = "selective-remove",
                    target = ReminderTarget(disabled, "shared"),
                )
                val retained = removed.copy(
                    id = "selective-retain",
                    target = ReminderTarget(enabled, "shared"),
                )
                val future = retained.copy(id = "selective-future", hour = 10)
                registry.replace(listOf(removed, retained, future))
                val before = registry.reminders()
                now = before.first().triggerAtMillis
                assertTrue(registry.deliver(retained.id, now) {})

                assertEquals(1, registry.cancelScheduled(disabled))
                val reopened = openRegistry()
                assertEquals(before.drop(1), reopened.reminders())
                assertEquals(1, reopened.cancelScheduled(disabled))
                assertFalse(reopened.deliver(removed.id, now) {})
                assertFalse(reopened.deliver(retained.id, now) {})
                now = before.last().triggerAtMillis
                assertTrue(reopened.deliver(future.id, now) {})
                assertEquals(0, reopened.cancelScheduled(enabled))
                assertTrue(registry.reminders().isEmpty())
            }
        } finally {
            registry.replace(emptyList())
            context.getSharedPreferences(
                preferencesName,
                Context.MODE_PRIVATE,
            ).edit().clear().commit()
        }
    }

    @Test
    fun completeDesiredScheduleSurvivesReopeningAndEmptyScheduleRemovesIt() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val preferencesName = "notification-platform-test"
        val registry = AndroidReminderRegistry(context, preferencesName)
        val reminder = ScheduledReminder(
            id = "event/id-with-delimiters:day-before",
            target = ReminderTarget(ReminderKind.EVENT, "event/id-with-delimiters"),
            title = "Event reminder",
            body = "Event tomorrow",
            scheduledDate = "2040-06-21",
            hour = 9,
            minute = 30,
            triggerAtMillis = 0,
        )
        try {
            registry.replace(listOf(reminder))
            val reopened = AndroidReminderRegistry(context, preferencesName)
            val saved = reopened.reminders().single()
            assertEquals(reminder.copy(triggerAtMillis = saved.triggerAtMillis), saved)
            reopened.replace(emptyList())
            assertEquals(emptyList(), registry.reminders())
        } finally {
            registry.replace(emptyList())
            context.getSharedPreferences(
                preferencesName,
                Context.MODE_PRIVATE,
            ).edit().clear().commit()
        }
    }

    @Test
    fun removedOrRescheduledIntentsCannotDeliverAndCurrentIntentDeliversOnlyOnce() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val preferencesName = "notification-platform-stale-test"
        var now = 0L
        val registry =
            AndroidReminderRegistry(context, preferencesName, {
                now
            }, { TimeZone.getTimeZone("UTC") })
        val reminder = sampleReminder()
        val posted = mutableListOf<ScheduledReminder>()
        try {
            registry.replace(listOf(reminder))
            val previous = registry.reminders().single()
            registry.replace(listOf(reminder.copy(hour = 10)))
            val current = registry.reminders().single()
            now = current.triggerAtMillis
            assertFalse(registry.deliver(previous.id, previous.triggerAtMillis, posted::add))
            assertTrue(registry.deliver(current.id, current.triggerAtMillis, posted::add))
            assertFalse(registry.deliver(current.id, current.triggerAtMillis, posted::add))
            assertEquals(listOf(current), posted)
            registry.replace(emptyList())
            assertFalse(registry.deliver(current.id, current.triggerAtMillis, posted::add))
        } finally {
            registry.replace(emptyList())
            context.getSharedPreferences(
                preferencesName,
                Context.MODE_PRIVATE,
            ).edit().clear().commit()
        }
    }

    @Test
    fun failedPostingRemainsRetryableWithoutReintroducingRemovedReminders() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val preferencesName = "notification-platform-retry-test"
        var now = 0L
        val registry =
            AndroidReminderRegistry(context, preferencesName, {
                now
            }, { TimeZone.getTimeZone("UTC") })
        try {
            registry.replace(listOf(sampleReminder()))
            val saved = registry.reminders().single()
            now = saved.triggerAtMillis
            assertFailsWith<IllegalStateException> {
                registry.deliver(saved.id, saved.triggerAtMillis) { error("Posting failed") }
            }

            val cancellation = CancellationException("Posting canceled")
            val thrown = assertFailsWith<CancellationException> {
                registry.deliver(saved.id, saved.triggerAtMillis) { throw cancellation }
            }

            assertSame(cancellation, thrown)
            assertTrue(registry.deliver(saved.id, saved.triggerAtMillis) {})
            assertFalse(registry.deliver(saved.id, saved.triggerAtMillis) {})
        } finally {
            registry.replace(emptyList())
            context.getSharedPreferences(
                preferencesName,
                Context.MODE_PRIVATE,
            ).edit().clear().commit()
        }
    }

    @Test
    fun restorationRecomputesLocalWallTimeAndDropsExpiredRequests() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val preferencesName = "notification-platform-zone-test"
        var now = 0L
        var zone = TimeZone.getTimeZone("UTC")
        val registry = AndroidReminderRegistry(context, preferencesName, { now }, { zone })
        try {
            registry.replace(listOf(sampleReminder()))
            val original = registry.reminders().single()
            zone = TimeZone.getTimeZone("Asia/Seoul")
            registry.restore()
            val moved = registry.reminders().single()
            assertEquals(original.triggerAtMillis - 9 * 60 * 60 * 1_000L, moved.triggerAtMillis)
            now = moved.triggerAtMillis + 1
            registry.restore()
            assertTrue(registry.reminders().isEmpty())
        } finally {
            registry.replace(emptyList())
            context.getSharedPreferences(
                preferencesName,
                Context.MODE_PRIVATE,
            ).edit().clear().commit()
        }
    }
}

private fun sampleReminder(): ScheduledReminder = ScheduledReminder(
    id = "stable-event-reminder",
    target = ReminderTarget(ReminderKind.EVENT, "stable-event"),
    title = "Event reminder",
    body = "Event today",
    scheduledDate = "2040-06-21",
    hour = 9,
    minute = 0,
    triggerAtMillis = 0,
)
