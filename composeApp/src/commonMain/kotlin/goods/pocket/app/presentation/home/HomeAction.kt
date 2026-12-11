package goods.pocket.app.presentation.home

import goods.pocket.app.presentation.collection.CollectionSegment

sealed interface HomeAction {
    data object OpenScheduleOverview : HomeAction
    data object OpenAllCollection : HomeAction
    data object OpenOwnedCollection : HomeAction
    data object OpenReservedCollection : HomeAction
    data object OpenRecentCollection : HomeAction
    data object OpenQuickAdd : HomeAction
    data class OpenRecentEntry(val entryId: String, val segment: CollectionSegment) : HomeAction
    data class OpenEvent(val eventId: String) : HomeAction
}
