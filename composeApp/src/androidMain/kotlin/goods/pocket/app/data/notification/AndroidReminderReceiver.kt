package goods.pocket.app.data.notification

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.util.Log
import java.util.concurrent.Executors
import kotlinx.coroutines.CancellationException

class AndroidReminderReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action !in supportedActions) return
        val result = goAsync()
        receiverExecutor.execute {
            try {
                val registry = AndroidReminderRegistry(context.applicationContext)
                if (intent.action == ACTION_REMINDER_DUE) {
                    val id = reminderIdFromAlarm(context, intent) ?: return@execute
                    if (AndroidNotificationPermissionState(context).permission().canDeliver()) {
                        registry.deliver(
                            id,
                            intent.getLongExtra(EXTRA_REMINDER_TRIGGER, Long.MIN_VALUE),
                            AndroidReminderAlarms(context)::post,
                        )
                    }
                } else {
                    registry.restore()
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (failure: Exception) {
                // Exception messages can contain reminder content; log only the failure category.
                Log.e(
                    "GoodsPocketReminders",
                    "Native reminder operation failed: ${failure.javaClass.simpleName}",
                )
            } finally {
                result.finish()
            }
        }
    }

    private companion object {
        val supportedActions = setOf(
            ACTION_REMINDER_DUE,
            Intent.ACTION_BOOT_COMPLETED,
            Intent.ACTION_MY_PACKAGE_REPLACED,
            Intent.ACTION_TIME_CHANGED,
            Intent.ACTION_TIMEZONE_CHANGED,
        )
        val receiverExecutor = Executors.newSingleThreadExecutor { runnable ->
            Thread(runnable, "goods-pocket-reminders").apply { isDaemon = true }
        }
    }
}
