package goods.pocket.app.data.notification

import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import goods.pocket.app.data.androidDatabaseContext
import goods.pocket.app.domain.notification.NotificationFailure
import goods.pocket.app.domain.notification.NotificationGateway
import goods.pocket.app.domain.notification.NotificationPermission
import goods.pocket.app.domain.notification.ReminderKind
import goods.pocket.app.domain.notification.ReminderTarget
import goods.pocket.app.domain.notification.ScheduledReminder
import java.util.TimeZone
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.withContext

class AndroidNotificationGateway(private val dispatcher: CoroutineDispatcher = Dispatchers.IO) :
    NotificationGateway {
    private val context = androidDatabaseContext.applicationContext
    private val registry = AndroidReminderRegistry(context)
    private val permissionState = AndroidNotificationPermissionState(context)

    override val openedTargets: Flow<ReminderTarget> = NotificationOpenInbox.targets
    override val schedulingLimit: Int = ANDROID_REMINDER_LIMIT

    override fun timeZoneId(): String = TimeZone.getDefault().id

    override suspend fun permission(): NotificationPermission = notificationOperation {
        withContext(dispatcher) { permissionState.permission() }
    }

    override suspend fun requestPermission(): NotificationPermission = notificationOperation {
        val current = permission()
        if (current == NotificationPermission.GRANTED ||
            Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU
        ) {
            current
        } else {
            AndroidNotificationPermissionBridge.request()
        }
    }

    override suspend fun replaceScheduled(reminders: List<ScheduledReminder>) {
        notificationOperation { withContext(dispatcher) { registry.replace(reminders) } }
    }

    override suspend fun cancelScheduled(kind: ReminderKind): Int = notificationOperation {
        withContext(dispatcher) { registry.cancelScheduled(kind) }
    }

    override fun openSystemSettings() {
        try {
            val intent = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
                    .putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
            } else {
                Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS)
                    .setData(Uri.fromParts("package", context.packageName, null))
            }
            context.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (failure: Exception) {
            throw NotificationFailure(failure)
        }
    }
}

private suspend fun <T> notificationOperation(operation: suspend () -> T): T = try {
    operation()
} catch (cancelled: CancellationException) {
    throw cancelled
} catch (failure: NotificationFailure) {
    throw failure
} catch (failure: Exception) {
    throw NotificationFailure(failure)
}
