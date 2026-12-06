package goods.pocket.app.presentation.tutorial

import androidx.compose.runtime.Composable
import goods.pocket.app.presentation.i18n.tr
import goodspocket.composeapp.generated.resources.Res
import goodspocket.composeapp.generated.resources.tutorial_close_add_body
import goodspocket.composeapp.generated.resources.tutorial_close_add_title
import goodspocket.composeapp.generated.resources.tutorial_collection_body
import goodspocket.composeapp.generated.resources.tutorial_collection_title
import goodspocket.composeapp.generated.resources.tutorial_events_body
import goodspocket.composeapp.generated.resources.tutorial_events_title
import goodspocket.composeapp.generated.resources.tutorial_filter_body
import goodspocket.composeapp.generated.resources.tutorial_filter_title
import goodspocket.composeapp.generated.resources.tutorial_finish_body
import goodspocket.composeapp.generated.resources.tutorial_finish_title
import goodspocket.composeapp.generated.resources.tutorial_open_add_body
import goodspocket.composeapp.generated.resources.tutorial_open_add_title
import goodspocket.composeapp.generated.resources.tutorial_reserved_body
import goodspocket.composeapp.generated.resources.tutorial_reserved_title

internal data class TutorialCopy(val title: String, val body: String)

@Composable
internal fun tutorialCopy(step: TutorialStep): TutorialCopy = when (step) {
    TutorialStep.OpenQuickAdd -> TutorialCopy(
        tr(Res.string.tutorial_open_add_title),
        tr(Res.string.tutorial_open_add_body),
    )
    TutorialStep.ChooseReserved -> TutorialCopy(
        tr(Res.string.tutorial_reserved_title),
        tr(Res.string.tutorial_reserved_body),
    )
    TutorialStep.CloseQuickAdd -> TutorialCopy(
        tr(Res.string.tutorial_close_add_title),
        tr(Res.string.tutorial_close_add_body),
    )
    TutorialStep.OpenCollection -> TutorialCopy(
        tr(Res.string.tutorial_collection_title),
        tr(Res.string.tutorial_collection_body),
    )
    TutorialStep.ChooseReservedFilter -> TutorialCopy(
        tr(Res.string.tutorial_filter_title),
        tr(Res.string.tutorial_filter_body),
    )
    TutorialStep.OpenEvents -> TutorialCopy(
        tr(Res.string.tutorial_events_title),
        tr(Res.string.tutorial_events_body),
    )
    TutorialStep.Finish -> TutorialCopy(
        tr(Res.string.tutorial_finish_title),
        tr(Res.string.tutorial_finish_body),
    )
}

val TutorialStep.target: TutorialTarget?
    get() = when (this) {
        TutorialStep.OpenQuickAdd -> TutorialTarget.QuickAdd
        TutorialStep.ChooseReserved -> TutorialTarget.QuickAddReserved
        TutorialStep.CloseQuickAdd -> TutorialTarget.QuickAddClose
        TutorialStep.OpenCollection -> TutorialTarget.CollectionTab
        TutorialStep.ChooseReservedFilter -> TutorialTarget.CollectionReserved
        TutorialStep.OpenEvents -> TutorialTarget.EventsTab
        TutorialStep.Finish -> null
    }
