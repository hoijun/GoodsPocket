@file:OptIn(kotlinx.cinterop.ExperimentalForeignApi::class)

package goods.pocket.app.data.notification

import goods.pocket.app.domain.notification.ReminderKind
import kotlin.test.Test
import kotlin.test.assertEquals
import platform.UserNotifications.UNMutableNotificationContent
import platform.UserNotifications.UNNotificationRequest

class IosNotificationCancellationTest {
    @Test
    fun selectsOnlyOwnedRequestsOfTheDisabledKindForBothDirections() {
        val event = request("${REMINDER_REQUEST_PREFIX}EVENT:shared:1", "event")
        val reservation = request("${REMINDER_REQUEST_PREFIX}RESERVATION:shared:1", "reservation")
        val today = request("${REMINDER_REQUEST_PREFIX}EVENT:shared:0", "event")
        val requests = listOf(
            event,
            reservation,
            today,
            request("unrelated", "event"),
            request("${REMINDER_REQUEST_PREFIX}other", "unknown"),
        )

        assertEquals(
            listOf(event.identifier, today.identifier),
            requests.identifiersFor(ReminderKind.EVENT),
        )
        assertEquals(
            listOf(reservation.identifier),
            requests.identifiersFor(ReminderKind.RESERVATION),
        )
    }

    private fun request(id: String, kind: String): UNNotificationRequest {
        val content = UNMutableNotificationContent().apply {
            setTitle("Test")
            setUserInfo(mapOf(REMINDER_KIND_KEY to kind))
        }
        return UNNotificationRequest.requestWithIdentifier(id, content, null)
    }
}
