package goods.pocket.app.presentation.notifications

import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.SaverScope
import goods.pocket.app.domain.notification.NotificationPreferences
import goods.pocket.app.restoration.UiCheckpointCodec
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class NotificationDraftTest {
    @Test
    fun incompleteTimeAndSelectionsSurviveThePortableCheckpoint() {
        val draft = NotificationDraft(NotificationPreferences(eventsEnabled = true))
            .copy(hourText = "", minuteText = "03")
        val saved = with(NotificationDraftSaver) {
            SaverScope { true }.save(mutableStateOf<NotificationDraft?>(draft))
        }
        val encoded = UiCheckpointCodec.encodePortable(mapOf("draft" to listOf(saved)))
        val value = checkNotNull(UiCheckpointCodec.decode(encoded)?.get("draft")?.single())
        assertEquals(draft, NotificationDraftSaver.restore(value)?.value)
    }

    @Test
    fun validTimesWithLeadingZerosRetainSelectionsAndSaveValues() {
        val fields = listOf(true, false, true, false, "018", "030")
        val draft = checkNotNull(NotificationDraftSaver.restore(fields)?.value)
        assertEquals(18, draft.hour)
        assertEquals(30, draft.minute)
        assertEquals(true, draft.reservationsEnabled)
        assertNull(draft.copy(hourText = "+9").hour)
        assertNull(NotificationDraftSaver.restore(fields.take(4) + listOf("+9", "00")))
    }

    @Test
    fun rejectsDamagedSelectionsAndTimeWithoutThrowing() {
        val fields = listOf(true, false, true, false, "18", "30")
        assertNull(NotificationDraftSaver.restore("bad"))
        assertNull(NotificationDraftSaver.restore(fields.dropLast(1)))
        assertNull(NotificationDraftSaver.restore(fields + "extra"))
        assertNull(NotificationDraftSaver.restore(listOf(1) + fields.drop(1)))
        assertNull(NotificationDraftSaver.restore(fields.dropLast(1) + 30))
        assertNull(NotificationDraftSaver.restore(fields.dropLast(1) + "60"))
        assertNull(NotificationDraftSaver.restore(fields.take(4) + listOf("24", "00")))
        assertNull(NotificationDraftSaver.restore(fields.dropLast(1) + "x"))
    }
}
