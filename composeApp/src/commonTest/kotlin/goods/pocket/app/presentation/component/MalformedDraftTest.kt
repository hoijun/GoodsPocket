package goods.pocket.app.presentation.component

import goods.pocket.app.presentation.collection.editor.CollectionDraftSaver
import goods.pocket.app.presentation.events.editor.EventDraftSaver
import kotlin.test.Test
import kotlin.test.assertNull

class MalformedDraftTest {
    @Test
    fun collectionRejectsDamagedFieldsInsteadOfCrashingDuringRestoration() {
        val legacy = listOf("Figure", "Category", "OWNED", "", "", "", "", "", "Memo")
        assertNull(CollectionDraftSaver.restore("not a list"))
        assertNull(CollectionDraftSaver.restore(legacy.dropLast(1)))
        assertNull(CollectionDraftSaver.restore(legacy + 12))
        val unknown = legacy.toMutableList().apply { this[2] = "UNKNOWN" }
        assertNull(CollectionDraftSaver.restore(unknown))
        assertNull(CollectionDraftSaver.restore(legacy + List(6) { "" }))
    }

    @Test
    fun eventRejectsDamagedFieldsInsteadOfCrashingDuringRestoration() {
        val legacy = listOf("Visit", "2030-", "RELEASE")
        assertNull(EventDraftSaver.restore(42))
        assertNull(EventDraftSaver.restore(legacy.dropLast(1)))
        assertNull(EventDraftSaver.restore(legacy + listOf("", null)))
        assertNull(EventDraftSaver.restore(listOf("Visit", "2030-", "UNKNOWN")))
        assertNull(EventDraftSaver.restore(legacy + List(4) { "" }))
    }
}
