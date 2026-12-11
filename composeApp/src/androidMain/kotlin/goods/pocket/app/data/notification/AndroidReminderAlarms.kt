package goods.pocket.app.data.notification

import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import androidx.core.app.NotificationCompat
import goods.pocket.app.MainActivity
import goods.pocket.app.R
import goods.pocket.app.domain.notification.ReminderKind
import goods.pocket.app.domain.notification.ReminderTarget
import goods.pocket.app.domain.notification.ScheduledReminder

internal const val REMINDER_CHANNEL_ID = "goods_pocket_reminders"
internal const val ACTION_REMINDER_DUE = "goods.pocket.app.REMINDER_DUE"
internal const val EXTRA_REMINDER_TRIGGER = "reminder_trigger"
private const val ACTION_REMINDER_OPEN = "goods.pocket.app.REMINDER_OPEN"
private const val REMINDER_URI_SCHEME = "goods-pocket-reminder"

internal class AndroidReminderAlarms(private val context: Context) {
    private val alarms = context.getSystemService(AlarmManager::class.java)
    private val notifications = context.getSystemService(NotificationManager::class.java)

    fun schedule(reminder: ScheduledReminder) {
        val pending = PendingIntent.getBroadcast(
            context,
            0,
            alarmIntent(reminder),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        // These are ordinary reminders; Android can defer delivery for idle/battery restrictions.
        alarms.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, reminder.triggerAtMillis, pending)
    }

    fun cancel(reminder: ScheduledReminder) {
        val alarm = PendingIntent.getBroadcast(
            context,
            0,
            alarmIntent(reminder),
            PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE,
        )
        if (alarm != null) {
            alarms.cancel(alarm)
            alarm.cancel()
        }
        notifications.cancel(notificationTag(reminder.id), 0)
        PendingIntent.getActivity(
            context,
            0,
            openIntent(reminder),
            PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE,
        )?.cancel()
    }

    fun post(reminder: ScheduledReminder) {
        createChannel()
        val open = PendingIntent.getActivity(
            context,
            0,
            openIntent(reminder),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val notification = NotificationCompat.Builder(context, REMINDER_CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(reminder.title)
            .setContentText(reminder.body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(reminder.body))
            .setContentIntent(open)
            .setAutoCancel(true)
            .setOnlyAlertOnce(true)
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
            .build()
        notifications.notify(notificationTag(reminder.id), 0, notification)
    }

    private fun createChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            notifications.createNotificationChannel(
                NotificationChannel(
                    REMINDER_CHANNEL_ID,
                    context.getString(R.string.notification_channel_name),
                    NotificationManager.IMPORTANCE_DEFAULT,
                ).apply {
                    description = context.getString(R.string.notification_channel_description)
                },
            )
        }
    }

    private fun alarmIntent(reminder: ScheduledReminder): Intent =
        Intent(context, AndroidReminderReceiver::class.java)
            .setAction(ACTION_REMINDER_DUE)
            .setData(reminderUri(context, "alarm", reminder.id))
            .putExtra(EXTRA_REMINDER_TRIGGER, reminder.triggerAtMillis)

    private fun openIntent(reminder: ScheduledReminder): Intent =
        Intent(context, MainActivity::class.java)
            .setAction(ACTION_REMINDER_OPEN)
            .setData(
                reminderUri(context, "open", reminder.id).buildUpon()
                    .appendPath(reminder.target.kind.name)
                    .appendPath(reminder.target.id)
                    .build(),
            )
            .addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
}

internal fun reminderIdFromAlarm(context: Context, intent: Intent): String? {
    if (intent.action != ACTION_REMINDER_DUE) return null
    val uri = intent.data ?: return null
    if (uri.scheme != REMINDER_URI_SCHEME || uri.authority != context.packageName) return null
    val segments = uri.pathSegments
    return segments.getOrNull(1)?.takeIf { segments.size == 2 && segments[0] == "alarm" }
}

internal fun consumeReminderOpenTarget(context: Context, intent: Intent): ReminderTarget? {
    if (intent.action != ACTION_REMINDER_OPEN) return null
    val uri = intent.data ?: return null
    if (uri.scheme != REMINDER_URI_SCHEME || uri.authority != context.packageName) return null
    val segments = uri.pathSegments
    if (segments.size != 4 || segments[0] != "open") return null
    val kind = ReminderKind.entries.firstOrNull { it.name == segments[2] } ?: return null
    val targetId = segments[3].takeIf(String::isNotBlank) ?: return null
    // Consume the launch payload so configuration recreation does not navigate a second time.
    intent.action = null
    intent.data = null
    return ReminderTarget(kind, targetId)
}

private fun reminderUri(context: Context, operation: String, id: String): Uri = Uri.Builder()
    .scheme(REMINDER_URI_SCHEME)
    .authority(context.packageName)
    .appendPath(operation)
    .appendPath(id)
    .build()

private fun notificationTag(id: String): String = "goods-pocket-reminder:$id"
