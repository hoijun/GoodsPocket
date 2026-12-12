package goods.pocket.app.data.notification

import android.content.Context
import goods.pocket.app.domain.notification.ReminderKind
import goods.pocket.app.domain.notification.ReminderTarget
import goods.pocket.app.domain.notification.ScheduledReminder
import java.util.Calendar
import java.util.TimeZone
import kotlinx.coroutines.CancellationException
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone as ReminderTimeZone
import kotlinx.datetime.atTime
import kotlinx.datetime.toInstant
import org.json.JSONArray
import org.json.JSONObject

internal const val ANDROID_REMINDER_LIMIT = 500

/** Native desired schedule only: receivers never open the application's database or DI graph. */
internal class AndroidReminderRegistry(
    context: Context,
    preferencesName: String = "goods_pocket_notification_schedule",
    private val nowMillis: () -> Long = System::currentTimeMillis,
    private val timeZone: () -> TimeZone = TimeZone::getDefault,
) {
    private val preferences = context.getSharedPreferences(preferencesName, Context.MODE_PRIVATE)
    private val alarms = AndroidReminderAlarms(context)

    fun replace(reminders: List<ScheduledReminder>) {
        synchronized(registryLock) {
            require(reminders.size <= ANDROID_REMINDER_LIMIT)
            require(reminders.map { it.id }.distinct().size == reminders.size)
            val previous = readRecords()
            val now = nowMillis()
            val desired = reminders.map { reminder ->
                val normalized = atCurrentZone(reminder)
                val delivered = previous.any {
                    it.delivered &&
                        it.reminder.isSameOccurrence(normalized)
                }
                StoredReminder(normalized, delivered)
            }.filter { it.reminder.triggerAtMillis > now }
            reconcile(previous, desired)
        }
    }

    fun cancelScheduled(kind: ReminderKind): Int = synchronized(registryLock) {
        val (removed, retained) = readRecords().partition { it.reminder.target.kind == kind }
        if (removed.isNotEmpty()) {
            // Delivery uses this lock too. Keep the records retryable until cancellation succeeds.
            removed.forEach { alarms.cancel(it.reminder) }
            writeRecords(retained)
        }
        retained.count { !it.delivered }
    }

    fun restore() {
        synchronized(registryLock) {
            val previous = readRecords()
            val now = nowMillis()
            val desired = previous.map { it.copy(reminder = atCurrentZone(it.reminder)) }
                .filter { it.reminder.triggerAtMillis > now }
            reconcile(previous, desired)
        }
    }

    fun reminders(): List<ScheduledReminder> = synchronized(registryLock) {
        readRecords().map { it.reminder }
    }

    fun deliver(
        id: String,
        expectedTriggerAtMillis: Long,
        post: (ScheduledReminder) -> Unit,
    ): Boolean = synchronized(registryLock) {
        val records = readRecords()
        val record = records.firstOrNull { it.reminder.id == id } ?: return@synchronized false
        val reminder = record.reminder
        if (record.delivered ||
            reminder.triggerAtMillis != expectedTriggerAtMillis
        ) {
            return@synchronized false
        }
        val now = nowMillis()
        if (now < reminder.triggerAtMillis || !isSameLocalDate(now, reminder.triggerAtMillis)) {
            return@synchronized false
        }
        // Persist consumption first so repeated broadcasts cannot produce duplicate alerts.
        writeRecords(records.map { if (it === record) it.copy(delivered = true) else it })
        try {
            post(reminder)
        } catch (cancelled: CancellationException) {
            rollbackDelivery(records, cancelled)
            throw cancelled
        } catch (failure: Exception) {
            rollbackDelivery(records, failure)
            throw failure
        }
        true
    }

    private fun rollbackDelivery(records: List<StoredReminder>, failure: Exception) {
        try {
            writeRecords(records)
        } catch (rollbackFailure: Exception) {
            failure.addSuppressed(rollbackFailure)
        }
    }

    private fun reconcile(previous: List<StoredReminder>, desired: List<StoredReminder>) {
        // Invalidate obsolete intents before calling Android alarm/notification services.
        writeRecords(desired)
        previous.filter { old -> desired.none { it.reminder == old.reminder } }
            .forEach { alarms.cancel(it.reminder) }
        desired.filterNot { it.delivered }.forEach { alarms.schedule(it.reminder) }
    }

    private fun atCurrentZone(reminder: ScheduledReminder): ScheduledReminder {
        require(reminder.id.isNotBlank() && reminder.target.id.isNotBlank())
        require(reminder.hour in 0..23 && reminder.minute in 0..59)
        val date = LocalDate.parse(reminder.scheduledDate)
        val trigger = date.atTime(reminder.hour, reminder.minute)
            .toInstant(ReminderTimeZone.of(timeZone().id))
            .toEpochMilliseconds()
        return reminder.copy(triggerAtMillis = trigger)
    }

    private fun isSameLocalDate(first: Long, second: Long): Boolean {
        val firstDate = Calendar.getInstance(timeZone()).apply { timeInMillis = first }
        val secondDate = Calendar.getInstance(timeZone()).apply { timeInMillis = second }
        return firstDate.get(Calendar.YEAR) == secondDate.get(Calendar.YEAR) &&
            firstDate.get(Calendar.DAY_OF_YEAR) == secondDate.get(Calendar.DAY_OF_YEAR)
    }

    private fun readRecords(): List<StoredReminder> {
        val array = JSONArray(preferences.getString(REGISTRY_KEY, "[]"))
        return List(array.length()) { index ->
            val item = array.getJSONObject(index)
            StoredReminder(
                reminder = ScheduledReminder(
                    id = item.getString("id"),
                    target = ReminderTarget(
                        kind = ReminderKind.valueOf(item.getString("kind")),
                        id = item.getString("target"),
                    ),
                    title = item.getString("title"),
                    body = item.getString("body"),
                    scheduledDate = item.getString("date"),
                    hour = item.getInt("hour"),
                    minute = item.getInt("minute"),
                    triggerAtMillis = item.getLong("trigger"),
                ),
                delivered = item.optBoolean("delivered", false),
            )
        }
    }

    private fun writeRecords(records: List<StoredReminder>) {
        val array = JSONArray()
        records.forEach { record ->
            val reminder = record.reminder
            array.put(
                JSONObject()
                    .put("id", reminder.id)
                    .put("kind", reminder.target.kind.name)
                    .put("target", reminder.target.id)
                    .put("title", reminder.title)
                    .put("body", reminder.body)
                    .put("date", reminder.scheduledDate)
                    .put("hour", reminder.hour)
                    .put("minute", reminder.minute)
                    .put("trigger", reminder.triggerAtMillis)
                    .put("delivered", record.delivered),
            )
        }
        check(preferences.edit().putString(REGISTRY_KEY, array.toString()).commit()) {
            "Unable to persist the native reminder schedule"
        }
    }

    private companion object {
        const val REGISTRY_KEY = "desired_v1"
        val registryLock = Any()
    }
}

private data class StoredReminder(val reminder: ScheduledReminder, val delivered: Boolean)

private fun ScheduledReminder.isSameOccurrence(other: ScheduledReminder): Boolean =
    id == other.id &&
        target == other.target &&
        scheduledDate == other.scheduledDate &&
        hour == other.hour &&
        minute == other.minute
