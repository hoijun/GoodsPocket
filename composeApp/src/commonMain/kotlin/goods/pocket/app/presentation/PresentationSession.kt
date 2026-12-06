package goods.pocket.app.presentation

import goods.pocket.app.domain.collection.CollectionRepository
import goods.pocket.app.domain.collection.MarkPreorderReceivedUseCase
import goods.pocket.app.domain.dashboard.GetDashboardSummaryUseCase
import goods.pocket.app.domain.dashboard.GetRecentActivitiesUseCase
import goods.pocket.app.domain.event.EventRepository
import goods.pocket.app.domain.service.AppClock
import goods.pocket.app.domain.service.IdGenerator
import goods.pocket.app.domain.settings.SettingsRepository
import goods.pocket.app.domain.tutorial.TutorialRepository
import goods.pocket.app.presentation.collection.CollectionStateHolder
import goods.pocket.app.presentation.events.EventsStateHolder
import goods.pocket.app.presentation.home.HomeStateHolder
import goods.pocket.app.presentation.my.MyStateHolder
import goods.pocket.app.presentation.navigation.ShellStateHolder
import goods.pocket.app.presentation.settings.SettingsStateHolder
import goods.pocket.app.presentation.state.SessionDate
import goods.pocket.app.presentation.tutorial.TutorialStateHolder
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn

class PresentationSessionFactory(
    private val collection: CollectionRepository,
    private val events: EventRepository,
    private val settings: SettingsRepository,
    private val clock: AppClock,
    private val ids: IdGenerator,
    private val receive: MarkPreorderReceivedUseCase,
    private val dashboard: GetDashboardSummaryUseCase,
    private val activities: GetRecentActivitiesUseCase,
    private val tutorial: TutorialRepository,
) {
    fun create(parentScope: CoroutineScope): PresentationSession {
        val scope = CoroutineScope(
            parentScope.coroutineContext + SupervisorJob(parentScope.coroutineContext[Job]),
        )
        val date = SessionDate(clock, scope)
        val settingsHolder = SettingsStateHolder(settings, scope)
        val currencyCode = settingsHolder.state.map { settingsState ->
            settingsState.preferences.currencyCode.takeIf { settingsState.hasLoaded }
        }.stateIn(scope, SharingStarted.Eagerly, null)
        return PresentationSession(
            scope = scope,
            date = date,
            collection = CollectionStateHolder(
                collection,
                receive,
                clock,
                ids,
                scope,
                currencyCode,
            ),
            events = EventsStateHolder(events, clock, ids, scope, date.date),
            settings = settingsHolder,
            tutorial = TutorialStateHolder(tutorial, scope),
            home = HomeStateHolder(
                collection,
                events,
                clock,
                scope,
                date.date,
                dashboard,
                activities,
                currencyCode,
            ),
            my = MyStateHolder(
                collection,
                events,
                clock,
                scope,
                date.date,
                dashboard,
                currencyCode,
            ),
        )
    }
}

class PresentationSession internal constructor(
    private val scope: CoroutineScope,
    val date: SessionDate,
    val collection: CollectionStateHolder,
    val events: EventsStateHolder,
    val settings: SettingsStateHolder,
    val tutorial: TutorialStateHolder,
    val home: HomeStateHolder,
    val my: MyStateHolder,
) {
    val shell = ShellStateHolder()

    fun close() {
        scope.cancel()
    }
}
