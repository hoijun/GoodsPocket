package goods.pocket.app.presentation.navigation

sealed interface ActiveEditor {
    data class CollectionEntryEditor(val entryId: String) : ActiveEditor
    data class EventEditor(val eventId: String) : ActiveEditor
}
