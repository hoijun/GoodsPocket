@file:OptIn(kotlinx.cinterop.ExperimentalForeignApi::class)

package goods.pocket.app.data.notification

import goods.pocket.app.domain.notification.ReminderKind
import goods.pocket.app.domain.notification.ReminderTarget
import platform.UserNotifications.UNNotification
import platform.UserNotifications.UNNotificationDefaultActionIdentifier
import platform.UserNotifications.UNNotificationPresentationOptionBanner
import platform.UserNotifications.UNNotificationPresentationOptionList
import platform.UserNotifications.UNNotificationPresentationOptionSound
import platform.UserNotifications.UNNotificationPresentationOptions
import platform.UserNotifications.UNNotificationResponse
import platform.UserNotifications.UNUserNotificationCenter
import platform.UserNotifications.UNUserNotificationCenterDelegateProtocol
import platform.darwin.NSObject

/** Installed by the native host before launch finishes, including notification cold launches. */
object IosNotificationBootstrap {
    // UNUserNotificationCenter retains its delegate weakly, so this process owner retains it.
    private val delegate = ReminderNotificationDelegate()

    fun install() {
        UNUserNotificationCenter.currentNotificationCenter().delegate = delegate
    }
}

internal const val REMINDER_REQUEST_PREFIX = "goods.pocket.reminder."
internal const val REMINDER_KIND_KEY = "goods.pocket.reminder.kind"
internal const val REMINDER_TARGET_ID_KEY = "goods.pocket.reminder.target"

private class ReminderNotificationDelegate :
    NSObject(),
    UNUserNotificationCenterDelegateProtocol {
    override fun userNotificationCenter(
        center: UNUserNotificationCenter,
        willPresentNotification: UNNotification,
        withCompletionHandler: (UNNotificationPresentationOptions) -> Unit,
    ) {
        withCompletionHandler(
            UNNotificationPresentationOptionBanner or
                UNNotificationPresentationOptionList or
                UNNotificationPresentationOptionSound,
        )
    }

    override fun userNotificationCenter(
        center: UNUserNotificationCenter,
        didReceiveNotificationResponse: UNNotificationResponse,
        withCompletionHandler: () -> Unit,
    ) {
        try {
            val response = didReceiveNotificationResponse
            if (response.actionIdentifier != UNNotificationDefaultActionIdentifier) return
            val request = response.notification.request
            if (!request.identifier.startsWith(REMINDER_REQUEST_PREFIX)) return
            val payload = request.content.userInfo
            val kind = when (payload[REMINDER_KIND_KEY] as? String) {
                "reservation" -> ReminderKind.RESERVATION
                "event" -> ReminderKind.EVENT
                else -> return
            }
            val id = payload[REMINDER_TARGET_ID_KEY] as? String ?: return
            if (id.isBlank() || id.length > 512 || id.any { it.isISOControl() }) return
            NotificationOpenInbox.publish(ReminderTarget(kind = kind, id = id))
        } finally {
            withCompletionHandler()
        }
    }
}
