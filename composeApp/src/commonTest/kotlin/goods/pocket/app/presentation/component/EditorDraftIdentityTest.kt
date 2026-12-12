package goods.pocket.app.presentation.component

import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.SaverScope
import goods.pocket.app.presentation.collection.editor.CollectionDraft
import goods.pocket.app.presentation.collection.editor.CollectionDraftSaver
import goods.pocket.app.presentation.events.editor.EventDraft
import goods.pocket.app.presentation.events.editor.EventDraftSaver
import goods.pocket.app.presentation.navigation.ActiveEditor
import goods.pocket.app.presentation.navigation.ShellViewModel
import goods.pocket.app.presentation.navigation.VisitIds
import goods.pocket.app.restoration.UiCheckpointCodec
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals
import kotlin.test.assertNull

class EditorDraftIdentityTest {
    @Test
    fun collectionDraftIsExclusiveToTheRestoredVisit() {
        verifyVisit(
            CollectionDraftSaver,
            CollectionDraft(name = "A"),
            ActiveEditor::CollectionEntryEditor,
        )
    }

    @Test
    fun eventDraftIsExclusiveToTheRestoredVisit() {
        verifyVisit(EventDraftSaver, EventDraft(title = "A"), ActiveEditor::EventEditor)
    }

    private fun <T : Any> verifyVisit(
        saver: Saver<T, Any>,
        draft: T,
        editor: (String) -> ActiveEditor,
    ) {
        val ids = VisitIds()
        val shell = ShellViewModel(ids)
        shell.closeTutorial(checkNotNull(shell.tutorialEntry).id)
        shell.showEditor(editor("A"))
        val visit = checkNotNull(shell.state.value.editorSaveKey)
        val saved = with(saver.draftStateSaver("A", visit)) {
            SaverScope { true }.save(mutableStateOf(draft))
        }
        val encoded = UiCheckpointCodec.encodePortable(mapOf("draft" to listOf(saved)))
        val raw = checkNotNull(UiCheckpointCodec.decode(encoded)?.get("draft")?.single())
        val restored = ShellViewModel(ids, shell.snapshot())
        fun currentKey() = checkNotNull(restored.state.value.editorSaveKey)
        assertEquals(visit, currentKey())
        assertEquals(draft, saver.draftStateSaver("A", currentKey()).restore(raw)?.value)
        assertNull(saver.draftStateSaver("B", currentKey()).restore(raw))

        // Dismiss before the restored sheet consumes its positional state.
        restored.closeEditor()
        restored.showEditor(editor("B"))
        assertNull(saver.draftStateSaver("B", currentKey()).restore(raw))
        restored.closeEditor()
        restored.showEditor(editor("A"))
        assertNotEquals(visit, currentKey())
        assertNull(saver.draftStateSaver("A", currentKey()).restore(raw))
    }

    @Test
    fun invalidStateWrappersAndDamagedFieldsAreDiscarded() {
        val editor = EventDraftSaver.draftStateSaver("A", "visit")
        assertNull(editor.restore(listOf("A", "visit", listOf("title"))))
        assertNull(editor.restore(mutableStateOf("bad")))
        assertNull(CollectionDraftSaver.quickAddStateSaver().restore("bad"))
        assertNull(EventDraftSaver.quickAddStateSaver().restore(mutableStateOf(listOf(1))))
    }
}
