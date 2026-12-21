@file:OptIn(kotlinx.cinterop.ExperimentalForeignApi::class)

package goods.pocket.app.data.notification

import goods.pocket.app.domain.notification.NotificationFailure
import goods.pocket.app.domain.notification.NotificationGateway
import goods.pocket.app.domain.notification.NotificationPermission
import goods.pocket.app.domain.notification.ReminderKind
import goods.pocket.app.domain.notification.ReminderTarget
import goods.pocket.app.domain.notification.ScheduledReminder
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.datetime.LocalDate
import kotlinx.datetime.number
import platform.Foundation.NSCalendar
import platform.Foundation.NSCalendarIdentifierGregorian
import platform.Foundation.NSDate
import platform.Foundation.NSDateComponents
import platform.Foundation.NSError
import platform.Foundation.NSTimeZone
import platform.Foundation.NSURL
import platform.Foundation.localTimeZone
import platform.Foundation.timeIntervalSince1970
import platform.UIKit.UIApplication
import platform.UIKit.UIApplicationOpenNotificationSettingsURLString
import platform.UserNotifications.UNAuthorizationOptionAlert
import platform.UserNotifications.UNAuthorizationOptionSound
import platform.UserNotifications.UNAuthorizationStatusAuthorized
import platform.UserNotifications.UNAuthorizationStatusEphemeral
import platform.UserNotifications.UNAuthorizationStatusNotDetermined
import platform.UserNotifications.UNAuthorizationStatusProvisional
import platform.UserNotifications.UNCalendarNotificationTrigger
import platform.UserNotifications.UNMutableNotificationContent
import platform.UserNotifications.UNNotification
import platform.UserNotifications.UNNotificationRequest
import platform.UserNotifications.UNNotificationSound
import platform.UserNotifications.UNUserNotificationCenter

class IosNotificationGateway : NotificationGateway {
    private val center = UNUserNotificationCenter.currentNotificationCenter()

    override val openedTargets: Flow<ReminderTarget> = NotificationOpenInbox.targets

    // Conservative app policy; this does not assume an undocumented modern iOS hard limit.
    override val schedulingLimit: Int = 64

    override fun timeZoneId(): String = NSTimeZone.localTimeZone().name

    override suspend fun permission(): NotificationPermission =
        suspendCancellableCoroutine { continuation ->
            center.getNotificationSettingsWithCompletionHandler { settings ->
                if (settings == null) {
                    continuation.resumeWithException(
                        NotificationFailure(
                            IllegalStateException("Notification settings are unavailable"),
                        ),
                    )
                } else {
                    continuation.resume(
                        when (settings.authorizationStatus) {
                            UNAuthorizationStatusNotDetermined ->
                                NotificationPermission.NOT_REQUESTED
                            UNAuthorizationStatusAuthorized,
                            UNAuthorizationStatusProvisional,
                            UNAuthorizationStatusEphemeral,
                            -> NotificationPermission.GRANTED
                            else -> NotificationPermission.DENIED
                        },
                    )
                }
            }
        }

    override suspend fun requestPermission(): NotificationPermission =
        withContext(Dispatchers.Main) {
            suspendCancellableCoroutine<Unit> { continuation ->
                center.requestAuthorizationWithOptions(
                    options = UNAuthorizationOptionAlert or UNAuthorizationOptionSound,
                ) { _, error ->
                    if (error == null) {
                        continuation.resume(Unit)
                    } else {
                        continuation.resumeWithException(error.asNotificationFailure())
                    }
                }
            }
            permission()
        }

    override suspend fun replaceScheduled(reminders: List<ScheduledReminder>) {
        IosNotificationTransaction.run { reconcile(reminders) }
    }

    override suspend fun cancelScheduled(kind: ReminderKind): Int = IosNotificationTransaction.run {
        val pending = pendingRequests()
            .filter { it.identifier.startsWith(REMINDER_REQUEST_PREFIX) }
        val canceled = pending.identifiersFor(kind)
        center.removePendingNotificationRequestsWithIdentifiers(canceled)
        val delivered = deliveredNotifications().map { it.request }.identifiersFor(kind)
        center.removeDeliveredNotificationsWithIdentifiers(delivered)
        pending.size - canceled.size
    }

    private suspend fun reconcile(reminders: List<ScheduledReminder>) {
        val desired = reminders
            .distinctBy { it.id }
            .sortedWith(compareBy<ScheduledReminder> { it.triggerAtMillis }.thenBy { it.id })
            .mapNotNull { it.asRequest() }
            .take(schedulingLimit)
        val desiredIds = desired.map { it.identifier }.toSet()
        val obsoletePending = pendingRequests()
            .map { it.identifier }
            .filter { it.startsWith(REMINDER_REQUEST_PREFIX) && it !in desiredIds }
        val obsoleteDelivered = deliveredNotifications()
            .map { it.request.identifier }
            // Desired requests represent future occurrences. A delivered request with the same
            // stable ID is an older occurrence after an edit and must not retain stale content.
            .filter { it.startsWith(REMINDER_REQUEST_PREFIX) }
        center.removePendingNotificationRequestsWithIdentifiers(obsoletePending)
        center.removeDeliveredNotificationsWithIdentifiers(obsoleteDelivered)
        for (request in desired) {
            // Matching identifiers replace existing requests without duplicate notifications.
            add(request)
        }
    }

    override suspend fun openSystemSettings() = withContext(Dispatchers.Main) {
        val url = NSURL.URLWithString(UIApplicationOpenNotificationSettingsURLString)
            ?: throw NotificationFailure(IllegalStateException("Invalid settings URL"))

        suspendCancellableCoroutine<Unit> { continuation ->
            UIApplication.sharedApplication.openURL(
                url = url,
                options = emptyMap<Any?, Any>(),
                completionHandler = { opened ->
                    if (opened) {
                        continuation.resume(Unit)
                    } else {
                        continuation.resumeWithException(
                            NotificationFailure(IllegalStateException("Settings unavailable")),
                        )
                    }
                },
            )
        }
    }

    private suspend fun pendingRequests(): List<UNNotificationRequest> =
        suspendCancellableCoroutine { continuation ->
            center.getPendingNotificationRequestsWithCompletionHandler { requests ->
                continuation.resume(requests.orEmpty().filterIsInstance<UNNotificationRequest>())
            }
        }

    private suspend fun deliveredNotifications(): List<UNNotification> =
        suspendCancellableCoroutine { continuation ->
            center.getDeliveredNotificationsWithCompletionHandler { notifications ->
                continuation.resume(notifications.orEmpty().filterIsInstance<UNNotification>())
            }
        }

    private suspend fun add(request: UNNotificationRequest): Unit =
        suspendCancellableCoroutine { continuation ->
            center.addNotificationRequest(request) { error ->
                if (error == null) {
                    continuation.resume(Unit)
                } else {
                    continuation.resumeWithException(error.asNotificationFailure())
                }
            }
        }
}

internal fun List<UNNotificationRequest>.identifiersFor(kind: ReminderKind): List<String> = filter {
    it.identifier.startsWith(REMINDER_REQUEST_PREFIX) &&
        it.content.userInfo[REMINDER_KIND_KEY] == kind.payloadValue
}.map { it.identifier }

private val ReminderKind.payloadValue: String
    get() = when (this) {
        ReminderKind.RESERVATION -> "reservation"
        ReminderKind.EVENT -> "event"
    }

private fun ScheduledReminder.asRequest(): UNNotificationRequest? {
    val date = try {
        LocalDate.parse(scheduledDate)
    } catch (exception: IllegalArgumentException) {
        throw NotificationFailure(exception)
    }
    if (hour !in 0..23 || minute !in 0..59) {
        throw NotificationFailure(IllegalArgumentException("Invalid notification time"))
    }
    val components = NSDateComponents().apply {
        // Gregorian matches the domain ISO date, even with a different device calendar.
        // No fixed timeZone: the specified wall-clock time follows the current local zone.
        calendar = NSCalendar(calendarIdentifier = NSCalendarIdentifierGregorian)
        year = date.year.toLong()
        month = date.month.number.toLong()
        day = date.day.toLong()
        hour = this@asRequest.hour.toLong()
        minute = this@asRequest.minute.toLong()
        second = 0
    }
    val trigger = UNCalendarNotificationTrigger.triggerWithDateMatchingComponents(
        components,
        repeats = false,
    )
    val next = trigger.nextTriggerDate() ?: return null
    if (next.timeIntervalSince1970() <= NSDate().timeIntervalSince1970()) return null
    val content = UNMutableNotificationContent().apply {
        setTitle(this@asRequest.title)
        setBody(this@asRequest.body)
        setSound(UNNotificationSound.defaultSound)
        setUserInfo(
            mapOf(
                REMINDER_KIND_KEY to target.kind.payloadValue,
                REMINDER_TARGET_ID_KEY to target.id,
            ),
        )
    }
    return UNNotificationRequest.requestWithIdentifier(
        identifier = REMINDER_REQUEST_PREFIX + id,
        content = content,
        trigger = trigger,
    )
}

private fun NSError.asNotificationFailure(): NotificationFailure =
    NotificationFailure(IosNotificationException(this))

// Keep the original NSError available as the infrastructure cause without exposing it to UI.
private class IosNotificationException(val nativeError: NSError) :
    Exception(nativeError.localizedDescription)
