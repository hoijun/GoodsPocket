package goods.pocket.app.data.notification

import android.Manifest
import android.app.Activity
import android.app.Notification
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.ParcelFileDescriptor
import android.service.notification.StatusBarNotification
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import goods.pocket.app.MainActivity
import goods.pocket.app.domain.notification.ReminderKind
import goods.pocket.app.domain.notification.ReminderTarget
import goods.pocket.app.domain.notification.ScheduledReminder
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import kotlinx.coroutines.withTimeoutOrNull
import org.junit.Test
import org.junit.runner.RunWith

/** Uses QA native scheduling and the OS notification service, without opening the app DB. */
@RunWith(AndroidJUnit4::class)
class NotificationDeliveryTest {
    @Test
    fun receiverPostsOnceAndCancellationRemovesAlertAndTap() = runBlocking<Unit> {
        val fixture = QaNotificationDelivery()
        try {
            val reminder = fixture.scheduleCurrentMinute(
                "delivery/current:한글",
                "이벤트 알림",
                "내일 시작해요",
            )
            fixture.sendDueBroadcast(reminder)
            val posted = fixture.awaitPosted(reminder.id)
            assertEquals(
                reminder.title,
                posted.notification.extras.getCharSequence(Notification.EXTRA_TITLE).toString(),
            )
            assertEquals(
                reminder.body,
                posted.notification.extras.getCharSequence(Notification.EXTRA_TEXT).toString(),
            )
            assertTrue(posted.notification.flags and Notification.FLAG_AUTO_CANCEL != 0)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                assertEquals(REMINDER_CHANNEL_ID, posted.notification.channelId)
            }

            fixture.sendDueBroadcast(reminder)
            assertEquals(posted.postTime, fixture.awaitPosted(reminder.id).postTime)
            val tap = assertNotNull(posted.notification.contentIntent)
            assertEquals(fixture.context.packageName, tap.creatorPackage)
            assertTrue(tap.isActivity)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) assertTrue(tap.isImmutable)

            fixture.registry.replace(emptyList())
            fixture.awaitRemoved(reminder.id)
            assertFailsWith<PendingIntent.CanceledException> { tap.send() }
        } finally {
            fixture.close()
        }
    }

    @Test
    fun realPostedPendingIntentCarriesEncodedTargetAndNativeConsumptionBuffersOneColdOpen() =
        runBlocking<Unit> {
            val fixture = QaNotificationDelivery()
            try {
                val reminder = fixture.scheduleCurrentMinute(
                    "delivery/tap:한글",
                    "Reservation reminder",
                    "Release today",
                )
                fixture.sendDueBroadcast(reminder)
                val posted = fixture.awaitPosted(reminder.id)
                val expectedIntent = expectedOpenIntent(fixture.context, reminder)
                val registeredTap = PendingIntent.getActivity(
                    fixture.context,
                    0,
                    expectedIntent,
                    PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE,
                )
                // Routing fields in the URI participate in OS PendingIntent identity.
                assertEquals(assertNotNull(registeredTap), posted.notification.contentIntent)
                val target =
                    assertNotNull(consumeReminderOpenTarget(fixture.context, expectedIntent))
                assertEquals(reminder.target, target)
                assertNull(consumeReminderOpenTarget(fixture.context, expectedIntent))

                NotificationOpenInbox.publish(target)
                assertEquals(target, withTimeout(2_000) { NotificationOpenInbox.targets.first() })
                assertNull(withTimeoutOrNull(100) { NotificationOpenInbox.targets.first() })
            } finally {
                fixture.close()
            }
        }

    @Test
    fun futureMinuteAlarmCannotBeDeliveredEarlyByBroadcast() = runBlocking<Unit> {
        val fixture = QaNotificationDelivery()
        try {
            val future = Calendar.getInstance().apply { add(Calendar.MINUTE, 2) }
            val reminder = fixture.schedule(
                future,
                "delivery/future",
                "Future reminder",
                "Not due yet",
            )
            fixture.sendDueBroadcast(reminder)
            assertNull(fixture.posted(reminder.id))
            assertTrue(fixture.registry.reminders().any { it.id == reminder.id })
        } finally {
            fixture.close()
        }
    }
}

private class QaNotificationDelivery {
    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    val context: Context = instrumentation.targetContext
    val registry: AndroidReminderRegistry
    private val notifications: NotificationManager
    private val previous: List<ScheduledReminder>

    init {
        check(context.packageName == "goods.pocket.app.qa") {
            "Notification delivery tests require the isolated QA app"
        }
        val wasGranted = Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
            context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) ==
            PackageManager.PERMISSION_GRANTED
        // Revocation can kill the instrumented process. The isolated QA app remains granted.
        if (!wasGranted) grantNotificationPermission()
        notifications = context.getSystemService(NotificationManager::class.java)
        check(notifications.areNotificationsEnabled()) { "QA notification posting must be enabled" }
        previous = AndroidReminderRegistry(context).reminders()
        // An earlier injected clock permits a due record without changing the emulator clock.
        registry = AndroidReminderRegistry(context, nowMillis = { 0L })
        registry.replace(emptyList())
    }

    fun scheduleCurrentMinute(id: String, title: String, body: String): ScheduledReminder =
        schedule(Calendar.getInstance(), id, title, body)

    fun schedule(date: Calendar, id: String, title: String, body: String): ScheduledReminder {
        val reminder = ScheduledReminder(
            id = id,
            target = ReminderTarget(ReminderKind.EVENT, "target/한글:$id"),
            title = title,
            body = body,
            scheduledDate = SimpleDateFormat("yyyy-MM-dd", Locale.ROOT).format(date.time),
            hour = date.get(Calendar.HOUR_OF_DAY),
            minute = date.get(Calendar.MINUTE),
            triggerAtMillis = 0,
        )
        registry.replace(listOf(reminder))
        return registry.reminders().single()
    }

    fun sendDueBroadcast(reminder: ScheduledReminder) {
        val finished = CountDownLatch(1)
        val intent = Intent(context, AndroidReminderReceiver::class.java)
            .setAction(ACTION_REMINDER_DUE)
            .setData(
                Uri.Builder().scheme("goods-pocket-reminder").authority(context.packageName)
                    .appendPath("alarm").appendPath(reminder.id).build(),
            )
            .putExtra(EXTRA_REMINDER_TRIGGER, reminder.triggerAtMillis)
        context.sendOrderedBroadcast(
            intent,
            null,
            object : BroadcastReceiver() {
                override fun onReceive(context: Context, intent: Intent) {
                    finished.countDown()
                }
            },
            Handler(Looper.getMainLooper()),
            Activity.RESULT_OK,
            null,
            null,
        )
        assertTrue(finished.await(5, TimeUnit.SECONDS), "Native reminder broadcast did not finish")
    }

    fun posted(id: String): StatusBarNotification? = notifications.activeNotifications
        .firstOrNull { it.tag == "goods-pocket-reminder:$id" }

    suspend fun awaitPosted(id: String): StatusBarNotification = withTimeout(5_000) {
        var result = posted(id)
        while (result == null) {
            delay(25)
            result = posted(id)
        }
        result
    }

    suspend fun awaitRemoved(id: String) {
        withTimeout(5_000) {
            while (posted(id) != null) delay(25)
        }
    }

    fun close() {
        AndroidReminderRegistry(context).replace(previous)
    }

    private fun grantNotificationPermission() {
        val output = ParcelFileDescriptor.AutoCloseInputStream(
            instrumentation.uiAutomation.executeShellCommand(
                "pm grant goods.pocket.app.qa android.permission.POST_NOTIFICATIONS",
            ),
        ).bufferedReader().use { it.readText() }
        assertEquals("", output.trim(), "Unable to grant QA notification permission")
    }
}

private fun expectedOpenIntent(context: Context, reminder: ScheduledReminder): Intent =
    Intent(context, MainActivity::class.java)
        .setAction("goods.pocket.app.REMINDER_OPEN")
        .setData(
            Uri.Builder().scheme("goods-pocket-reminder").authority(context.packageName)
                .appendPath("open").appendPath(reminder.id)
                .appendPath(reminder.target.kind.name).appendPath(reminder.target.id).build(),
        )
        .addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
