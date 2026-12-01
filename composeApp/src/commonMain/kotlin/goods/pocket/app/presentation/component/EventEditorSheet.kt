package goods.pocket.app.presentation.component

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import goods.pocket.app.domain.collection.CollectionEntry
import goods.pocket.app.domain.event.Event
import goods.pocket.app.domain.event.EventType
import goods.pocket.app.presentation.i18n.localizedLabel
import goods.pocket.app.presentation.i18n.tr
import goods.pocket.app.presentation.state.CommandState
import goodspocket.composeapp.generated.resources.Res
import goodspocket.composeapp.generated.resources.action_close
import goodspocket.composeapp.generated.resources.editor_event_date
import goodspocket.composeapp.generated.resources.editor_event_heading
import goodspocket.composeapp.generated.resources.editor_event_offline
import goodspocket.composeapp.generated.resources.editor_owned_save
import goodspocket.composeapp.generated.resources.event_location_or_store
import goodspocket.composeapp.generated.resources.field_note
import goodspocket.composeapp.generated.resources.field_title
import goodspocket.composeapp.generated.resources.ic_close
import goodspocket.composeapp.generated.resources.quick_add_event_type
import org.jetbrains.compose.resources.painterResource

private val EventEditorOrange = Color(0xFFFF7445)
private val EventEditorMuted = Color(0xFF8A8F9B)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EventEditorSheet(
    event: Event,
    commandState: CommandState = CommandState(),
    entries: List<CollectionEntry> = emptyList(),
    onDismiss: () -> Unit,
    onSave: (EventDraft) -> Unit,
) {
    var draft by rememberSaveable(event.id, stateSaver = EventDraftSaver) {
        mutableStateOf(EventDraft.fromEvent(event))
    }
    val isEditable = !commandState.isRunning
    val canSubmit = isEditable && draft.canSubmit
    val submit: () -> Unit = { if (canSubmit) onSave(draft) }
    val density = LocalDensity.current
    val windowHeight = LocalWindowInfo.current.containerSize.height
    val keyboardHeight = WindowInsets.ime.getBottom(density)
    val statusHeight = WindowInsets.statusBars.getTop(density)
    val availableHeight = with(density) { (windowHeight - keyboardHeight - statusHeight).toDp() }
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberDismissGuardedSheetState(canDismiss = isEditable),
        dragHandle = null,
        shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp),
        containerColor = Color(0xFFFFFCF8),
        contentColor = Color(0xFF202838),
        scrimColor = Color.Black.copy(alpha = 0.55f),
        tonalElevation = 0.dp,
        contentWindowInsets = { WindowInsets(0, 0, 0, 0) },
    ) {
        Column(
            Modifier.fillMaxWidth().height(
                availableHeight.coerceAtMost(438.dp),
            ).then(if (keyboardHeight == 0) Modifier.navigationBarsPadding() else Modifier),
        ) {
            Box(Modifier.fillMaxWidth().heightIn(min = 79.dp)) {
                Box(
                    Modifier.align(
                        Alignment.TopCenter,
                    ).padding(top = 11.dp).width(43.dp).height(5.dp)
                        .clip(RoundedCornerShape(3.dp)).background(Color(0xFFC8C9CC)),
                )
                Text(
                    tr(Res.string.editor_event_heading),
                    Modifier.align(
                        Alignment.TopStart,
                    ).padding(start = 20.dp, end = 58.dp, top = 35.dp),
                    fontSize = 22.sp,
                    lineHeight = 27.sp,
                    fontWeight = FontWeight.ExtraBold,
                )
                val closeLabel = tr(Res.string.action_close)
                IconButton(
                    onClick = onDismiss,
                    modifier = Modifier.align(Alignment.TopEnd)
                        .padding(end = 5.dp, top = 20.dp).semantics {
                            contentDescription = closeLabel
                        },
                ) {
                    Icon(
                        painterResource(Res.drawable.ic_close),
                        null,
                        Modifier.size(20.dp),
                        tint = EventEditorMuted,
                    )
                }
            }
            Column(
                Modifier.weight(
                    1f,
                ).verticalScroll(rememberScrollState()).padding(horizontal = 20.dp),
                verticalArrangement = Arrangement.spacedBy(15.dp),
            ) {
                EditorField(
                    draft.title,
                    tr(Res.string.field_title),
                    {
                        draft =
                            draft.copy(title = it)
                    },
                    outlineColor = Color(0xFFDFDFE5),
                    inputFontSize = 13.sp,
                    enabled = isEditable,
                )
                EditorField(
                    draft.targetDate,
                    tr(Res.string.editor_event_date),
                    {
                        draft =
                            draft.copy(targetDate = it)
                    },
                    outlineColor = Color(0xFFDFDFE5),
                    inputFontSize = 13.sp,
                    enabled = isEditable,
                )
                CalendarDateFeedback(draft.targetDate)
                EditorField(
                    draft.locationOrStore,
                    tr(Res.string.event_location_or_store),
                    { draft = draft.copy(locationOrStore = it) },
                    enabled = isEditable,
                )
                EditorField(
                    draft.memo,
                    tr(Res.string.field_note),
                    { draft = draft.copy(memo = it) },
                    multiline = true,
                    enabled = isEditable,
                )
                EventLinkedEntryPicker(
                    entries = entries,
                    selectedEntryId = draft.relatedEntryId,
                    enabled = isEditable,
                    onSelected = { draft = draft.copy(relatedEntryId = it) },
                )
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        tr(Res.string.quick_add_event_type),
                        color = EventEditorMuted,
                        fontSize = 12.sp,
                        lineHeight = 16.sp,
                        fontWeight = FontWeight.Medium,
                    )
                    Row(
                        Modifier.fillMaxWidth().border(
                            1.dp,
                            Color(0xFFE4E2E4),
                            RoundedCornerShape(8.dp),
                        )
                            .padding(2.dp).selectableGroup(),
                    ) {
                        EventType.entries.forEachIndexed { index, type ->
                            val selected = draft.eventType == type
                            Box(
                                Modifier.weight(1f).clip(RoundedCornerShape(6.dp))
                                    .background(
                                        if (selected) EventEditorOrange else Color.Transparent,
                                    )
                                    .selectable(
                                        selected,
                                        enabled = isEditable,
                                        role = Role.Tab,
                                        onClick = { draft = draft.copy(eventType = type) },
                                    )
                                    .padding(horizontal = 2.dp, vertical = 7.dp),
                                contentAlignment = Alignment.Center,
                            ) {
                                Text(
                                    if (type ==
                                        EventType.OFFLINE_EVENT
                                    ) {
                                        tr(Res.string.editor_event_offline)
                                    } else {
                                        type.localizedLabel()
                                    },
                                    fontSize = 12.sp,
                                    lineHeight = 16.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = if (selected) Color.White else EventEditorMuted,
                                )
                            }
                            val next = EventType.entries.getOrNull(index + 1)
                            if (next != null) {
                                Box(
                                    Modifier.align(
                                        Alignment.CenterVertically,
                                    ).width(1.dp).height(16.dp)
                                        .background(
                                            if (!selected &&
                                                draft.eventType != next
                                            ) {
                                                Color(0xFFE4E2E4)
                                            } else {
                                                Color.Transparent
                                            },
                                        ),
                                )
                            }
                        }
                    }
                }
            }
            FeatureFeedback(commandState.isRunning, commandState.hasFailure, submit)
            Button(
                onClick = submit,
                enabled = canSubmit,
                modifier = Modifier.fillMaxWidth().padding(
                    start = 20.dp,
                    end = 20.dp,
                    top = 8.dp,
                    bottom = 21.dp,
                ).heightIn(min = 42.dp),
                shape = RoundedCornerShape(8.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = EventEditorOrange,
                    disabledContainerColor = Color(0xFFFFCDB8),
                ),
            ) {
                Text(
                    tr(Res.string.editor_owned_save),
                    fontSize = 15.sp,
                    fontWeight = FontWeight.SemiBold,
                )
            }
        }
    }
}
