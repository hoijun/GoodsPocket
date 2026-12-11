package goods.pocket.app.data.notification

import goods.pocket.app.domain.notification.ReminderTarget
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.receiveAsFlow

/** Bounded process entry point: retains a cold-launch tap until the feature owner subscribes. */
object NotificationOpenInbox {
    private val pending = Channel<ReminderTarget>(Channel.CONFLATED)
    val targets: Flow<ReminderTarget> = pending.receiveAsFlow()

    fun publish(target: ReminderTarget) {
        pending.trySend(target)
    }
}
