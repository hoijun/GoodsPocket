package goods.pocket.app.presentation.quickadd

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import goods.pocket.app.domain.collection.CollectionEntryStatus
import goods.pocket.app.domain.event.EventType
import goods.pocket.app.presentation.collection.CollectionUiState
import goods.pocket.app.presentation.collection.editor.CollectionDraft
import goods.pocket.app.presentation.collection.editor.CollectionDraftSaver
import goods.pocket.app.presentation.common.async.CommandState
import goods.pocket.app.presentation.component.CalendarDateFeedback
import goods.pocket.app.presentation.component.FeatureFeedback
import goods.pocket.app.presentation.component.quickAddStateSaver
import goods.pocket.app.presentation.events.editor.EventDraft
import goods.pocket.app.presentation.events.editor.EventDraftSaver
import goods.pocket.app.presentation.events.editor.EventLinkedEntryPicker
import goods.pocket.app.presentation.i18n.localizedLabel
import goods.pocket.app.presentation.i18n.tr
import goods.pocket.app.presentation.navigation.QuickAddTarget
import goods.pocket.app.presentation.tutorial.LocalTutorialInteraction
import goods.pocket.app.presentation.tutorial.TutorialStep
import goods.pocket.app.presentation.tutorial.tutorialAllows
import goodspocket.composeapp.generated.resources.Res
import goodspocket.composeapp.generated.resources.collection_link_input
import goodspocket.composeapp.generated.resources.collection_order_date_input
import goodspocket.composeapp.generated.resources.collection_purchase_date_input
import goodspocket.composeapp.generated.resources.collection_storage_input
import goodspocket.composeapp.generated.resources.event_location_or_store
import goodspocket.composeapp.generated.resources.field_category
import goodspocket.composeapp.generated.resources.field_character
import goodspocket.composeapp.generated.resources.field_note
import goodspocket.composeapp.generated.resources.field_price
import goodspocket.composeapp.generated.resources.field_series
import goodspocket.composeapp.generated.resources.field_status
import goodspocket.composeapp.generated.resources.field_target_date
import goodspocket.composeapp.generated.resources.invalid_price
import goodspocket.composeapp.generated.resources.nav_collection
import goodspocket.composeapp.generated.resources.nav_events
import goodspocket.composeapp.generated.resources.quick_add_event_name
import goodspocket.composeapp.generated.resources.quick_add_event_type
import goodspocket.composeapp.generated.resources.quick_add_item_name
import goodspocket.composeapp.generated.resources.quick_add_owned
import goodspocket.composeapp.generated.resources.quick_add_release_date
import goodspocket.composeapp.generated.resources.quick_add_reservation_store
import goodspocket.composeapp.generated.resources.quick_add_reserved
import goodspocket.composeapp.generated.resources.quick_add_store

@Composable
fun QuickAddSheet(
    target: QuickAddTarget,
    commandState: CommandState = CommandState(),
    initialDate: String = "",
    collectionCreationEnabled: Boolean = true,
    preferencesLoading: Boolean = false,
    preferencesLoadFailed: Boolean = false,
    onRetryPreferences: () -> Unit = {},
    collection: CollectionUiState = CollectionUiState(),
    onRetryCollection: () -> Unit = {},
    onTargetChange: (QuickAddTarget) -> Unit,
    onDismiss: () -> Unit,
    onSubmitCollectionEntry: (CollectionDraft) -> Unit,
    onSubmitEvent: (EventDraft) -> Unit,
) {
    var entry by rememberSaveable(saver = CollectionDraftSaver.quickAddStateSaver()) {
        mutableStateOf(CollectionDraft(purchaseDate = initialDate, orderDate = initialDate))
    }
    var event by rememberSaveable(saver = EventDraftSaver.quickAddStateSaver()) {
        mutableStateOf(EventDraft())
    }
    val tutorial = LocalTutorialInteraction.current
    val isCollection = target == QuickAddTarget.COLLECTION_ENTRY
    val isEditable = !commandState.isRunning
    val draftReady = if (isCollection) {
        collectionCreationEnabled && entry.canSubmit
    } else {
        event.canSubmit
    }
    val canSubmit = isEditable && tutorialAllows() && draftReady
    val submit: () -> Unit = {
        if (canSubmit) {
            if (isCollection) {
                onSubmitCollectionEntry(entry)
            } else {
                onSubmitEvent(event)
            }
        }
    }
    QuickAddReferenceSheet(
        fieldSpacing = if (isCollection) 10.dp else 9.dp,
        canSubmit = canSubmit,
        commandState = commandState,
        canDismiss =
        isEditable &&
            tutorial?.state?.isSaving != true &&
            tutorial?.state?.hasSaveFailure != true,
        onDismiss = onDismiss,
        onSubmit = submit,
    ) {
        if (isCollection && !collectionCreationEnabled) {
            FeatureFeedback(preferencesLoading, preferencesLoadFailed, onRetryPreferences)
        }
        QuickAddSegments(
            labels = listOf(tr(Res.string.nav_collection), tr(Res.string.nav_events)),
            selectedIndex = if (isCollection) 0 else 1,
            onSelected = {
                onTargetChange(
                    if (it ==
                        0
                    ) {
                        QuickAddTarget.COLLECTION_ENTRY
                    } else {
                        QuickAddTarget.EVENT
                    },
                )
            },
            modifier = Modifier.padding(bottom = 5.dp),
            enabled = isEditable,
        )
        if (isCollection) {
            QuickAddField(entry.name, tr(Res.string.quick_add_item_name), {
                entry =
                    entry.copy(name = it)
            }, minHeight = 40.dp, enabled = isEditable)
            QuickAddField(entry.category, tr(Res.string.field_category), {
                entry =
                    entry.copy(category = it)
            }, enabled = isEditable)
            val statuses =
                listOf(
                    CollectionEntryStatus.OWNED,
                    CollectionEntryStatus.RESERVED,
                    CollectionEntryStatus.PLANNED_CLEANUP,
                )
            Column(
                Modifier.padding(bottom = 4.dp),
                verticalArrangement = Arrangement.spacedBy(7.dp),
            ) {
                Text(
                    tr(Res.string.field_status),
                    color = Color(0xFF8A8F9B),
                    fontSize = 13.sp,
                    lineHeight = 14.sp,
                )
                QuickAddSegments(
                    listOf(
                        tr(Res.string.quick_add_owned),
                        tr(Res.string.quick_add_reserved),
                        CollectionEntryStatus.PLANNED_CLEANUP.localizedLabel(),
                    ),
                    statuses.indexOf(entry.status),
                    {
                        entry = entry.copy(status = statuses[it])
                        if (entry.status == CollectionEntryStatus.RESERVED) {
                            tutorial?.onActionCompleted?.invoke(TutorialStep.ChooseReserved)
                        }
                    },
                    outlined = true,
                    enabled = isEditable,
                    reservedTutorialIndex = statuses.indexOf(CollectionEntryStatus.RESERVED),
                )
            }
            QuickAddField(entry.seriesName, tr(Res.string.field_series), {
                entry =
                    entry.copy(seriesName = it)
            }, enabled = isEditable)
            QuickAddField(entry.characterName, tr(Res.string.field_character), {
                entry =
                    entry.copy(characterName = it)
            }, enabled = isEditable)
            QuickAddField(
                if (entry.isReserved) entry.reservationStore else entry.purchaseStore,
                tr(
                    if (entry.isReserved) {
                        Res.string.quick_add_reservation_store
                    } else {
                        Res.string.quick_add_store
                    },
                ),
                {
                    entry =
                        if (entry.isReserved) {
                            entry.copy(
                                reservationStore = it,
                            )
                        } else {
                            entry.copy(purchaseStore = it)
                        }
                },
                minHeight = 44.dp,
                enabled = isEditable,
            )
            QuickAddField(
                entry.price,
                tr(Res.string.field_price),
                { entry = entry.copy(price = it) },
                enabled = isEditable,
                keyboardType = KeyboardType.Number,
            )
            if (!entry.isPriceValid) {
                Text(
                    tr(Res.string.invalid_price),
                    color = MaterialTheme.colorScheme.error,
                    style = MaterialTheme.typography.bodySmall,
                )
            }
            if (entry.isReserved) {
                QuickAddField(entry.releaseDate, tr(Res.string.quick_add_release_date), {
                    entry =
                        entry.copy(releaseDate = it)
                }, enabled = isEditable)
                CalendarDateFeedback(entry.releaseDate)
            }
            val date = if (entry.isReserved) entry.orderDate else entry.purchaseDate
            QuickAddField(
                date,
                tr(
                    if (entry.isReserved) {
                        Res.string.collection_order_date_input
                    } else {
                        Res.string.collection_purchase_date_input
                    },
                ),
                { value ->
                    entry =
                        if (entry.isReserved) {
                            entry.copy(
                                orderDate = value,
                            )
                        } else {
                            entry.copy(purchaseDate = value)
                        }
                },
                enabled = isEditable,
            )
            CalendarDateFeedback(date)
            QuickAddField(
                entry.storageLocationId,
                tr(Res.string.collection_storage_input),
                { entry = entry.copy(storageLocationId = it) },
                enabled = isEditable,
            )
            QuickAddField(
                entry.relatedLink,
                tr(Res.string.collection_link_input),
                { entry = entry.copy(relatedLink = it) },
                enabled = isEditable,
                keyboardType = KeyboardType.Uri,
            )
            QuickAddField(entry.note, tr(Res.string.field_note), {
                entry = entry.copy(note = it)
            }, multiline = true, enabled = isEditable)
        } else {
            QuickAddField(event.title, tr(Res.string.quick_add_event_name), {
                event =
                    event.copy(title = it)
            }, minHeight = 40.dp, enabled = isEditable)
            QuickAddField(event.targetDate, tr(Res.string.field_target_date), {
                event =
                    event.copy(targetDate = it)
            }, enabled = isEditable)
            CalendarDateFeedback(event.targetDate)
            QuickAddField(event.locationOrStore, tr(Res.string.event_location_or_store), {
                event = event.copy(locationOrStore = it)
            }, enabled = isEditable)
            QuickAddField(event.memo, tr(Res.string.field_note), {
                event = event.copy(memo = it)
            }, multiline = true, enabled = isEditable)
            EventLinkedEntryPicker(
                collection = collection,
                onRetry = onRetryCollection,
                selectedEntryId = event.relatedEntryId,
                enabled = isEditable,
                onSelected = { event = event.copy(relatedEntryId = it) },
            )
            val types = EventType.entries
            Column(
                modifier = Modifier.padding(top = 3.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Text(
                    tr(Res.string.quick_add_event_type),
                    color = Color(0xFF8A8F9B),
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Medium,
                    lineHeight = 14.sp,
                )
                QuickAddSegments(
                    types.map { it.localizedLabel() },
                    types.indexOf(event.eventType),
                    { event = event.copy(eventType = types[it]) },
                    outlined = true,
                    enabled = isEditable,
                )
            }
        }
    }
}
