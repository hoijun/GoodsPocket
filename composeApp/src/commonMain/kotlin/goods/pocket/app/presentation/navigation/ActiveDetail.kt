package goods.pocket.app.presentation.navigation

sealed interface ActiveDetail {
    data class CollectionEntryDetail(val entryId: String) : ActiveDetail
    data class EventDetail(val eventId: String) : ActiveDetail
}
