package goods.pocket.app.presentation.home

import goods.pocket.app.presentation.collection.CollectionSegment
import goods.pocket.app.presentation.collection.CollectionViewModel
import goods.pocket.app.presentation.events.EventsViewModel
import goods.pocket.app.presentation.navigation.ActiveDetail
import goods.pocket.app.presentation.navigation.AppDestination
import goods.pocket.app.presentation.navigation.ShellViewModel

internal fun handleHomeAction(
    action: HomeAction,
    shellViewModel: ShellViewModel,
    collectionViewModel: CollectionViewModel,
    eventsViewModel: EventsViewModel,
) {
    when (action) {
        HomeAction.OpenQuickAdd -> {
            collectionViewModel.beginCreate()
            eventsViewModel.beginCreate()
            shellViewModel.openQuickAdd()
        }
        HomeAction.OpenScheduleOverview -> {
            eventsViewModel.updateType(null)
            shellViewModel.navigate(AppDestination.Events)
        }
        is HomeAction.OpenEvent -> {
            eventsViewModel.updateType(null)
            shellViewModel.navigate(AppDestination.Events)
            shellViewModel.showDetail(ActiveDetail.EventDetail(action.eventId))
        }
        is HomeAction.OpenRecentEntry -> {
            collectionViewModel.resetFilters(action.segment)
            shellViewModel.navigate(AppDestination.Collection)
            shellViewModel.showDetail(ActiveDetail.CollectionEntryDetail(action.entryId))
        }
        else -> {
            collectionViewModel.resetFilters(
                when (action) {
                    HomeAction.OpenOwnedCollection -> CollectionSegment.OWNED
                    HomeAction.OpenReservedCollection -> CollectionSegment.RESERVED
                    HomeAction.OpenRecentCollection,
                    HomeAction.OpenAllCollection,
                    -> CollectionSegment.ALL
                },
            )
            shellViewModel.navigate(AppDestination.Collection)
        }
    }
}
