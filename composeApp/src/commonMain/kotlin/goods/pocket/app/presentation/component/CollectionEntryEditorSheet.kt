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
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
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
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import goods.pocket.app.domain.collection.CollectionEntry
import goods.pocket.app.domain.collection.CollectionEntryStatus
import goods.pocket.app.presentation.i18n.localizedCategory
import goods.pocket.app.presentation.i18n.localizedLabel
import goods.pocket.app.presentation.i18n.tr
import goods.pocket.app.presentation.state.CommandState
import goodspocket.composeapp.generated.resources.Res
import goodspocket.composeapp.generated.resources.action_close
import goodspocket.composeapp.generated.resources.collection_link_input
import goodspocket.composeapp.generated.resources.collection_order_date_input
import goodspocket.composeapp.generated.resources.collection_purchase_date_input
import goodspocket.composeapp.generated.resources.collection_storage_input
import goodspocket.composeapp.generated.resources.editor_owned_save
import goodspocket.composeapp.generated.resources.editor_owned_title
import goodspocket.composeapp.generated.resources.field_category
import goodspocket.composeapp.generated.resources.field_character
import goodspocket.composeapp.generated.resources.field_note
import goodspocket.composeapp.generated.resources.field_price
import goodspocket.composeapp.generated.resources.field_series
import goodspocket.composeapp.generated.resources.field_status
import goodspocket.composeapp.generated.resources.ic_close
import goodspocket.composeapp.generated.resources.invalid_price
import goodspocket.composeapp.generated.resources.quick_add_item_name
import goodspocket.composeapp.generated.resources.quick_add_owned
import goodspocket.composeapp.generated.resources.quick_add_release_date
import goodspocket.composeapp.generated.resources.quick_add_reservation_store
import goodspocket.composeapp.generated.resources.quick_add_reserved
import goodspocket.composeapp.generated.resources.quick_add_store
import org.jetbrains.compose.resources.painterResource

private val EditorInk = Color(0xFF202838)
private val EditorMuted = Color(0xFF8A8F9B)
private val EditorOrange = Color(0xFFFF7445)
private val EditorOutline = Color(0xFFD7D6D8)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CollectionEntryEditorSheet(
    entry: CollectionEntry,
    commandState: CommandState = CommandState(),
    onDismiss: () -> Unit,
    onSave: (CollectionDraft) -> Unit,
) {
    var draft by rememberSaveable(entry.id, stateSaver = CollectionDraftSaver) {
        mutableStateOf(collectionEditorDraft(entry))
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
        contentColor = EditorInk,
        scrimColor = Color.Black.copy(alpha = 0.48f),
        tonalElevation = 0.dp,
        contentWindowInsets = { WindowInsets(0, 0, 0, 0) },
    ) {
        Column(
            Modifier.fillMaxWidth().height(
                availableHeight.coerceAtMost(648.dp),
            ).then(if (keyboardHeight == 0) Modifier.navigationBarsPadding() else Modifier),
        ) {
            Box(Modifier.fillMaxWidth().heightIn(min = 72.dp)) {
                Box(
                    Modifier.align(Alignment.TopCenter).padding(top = 11.dp)
                        .width(
                            43.dp,
                        ).height(5.dp).clip(RoundedCornerShape(3.dp)).background(Color(0xFFC8C9CC)),
                )
                Text(
                    tr(Res.string.editor_owned_title),
                    Modifier.align(
                        Alignment.CenterStart,
                    ).padding(start = 20.dp, end = 58.dp, top = 24.dp),
                    fontSize = 22.sp,
                    lineHeight = 27.sp,
                    fontWeight = FontWeight.Bold,
                )
                val closeLabel = tr(Res.string.action_close)
                IconButton(
                    onClick = onDismiss,
                    modifier = Modifier.align(Alignment.CenterEnd)
                        .padding(end = 5.dp, top = 10.dp).semantics {
                            contentDescription = closeLabel
                        },
                ) {
                    Icon(
                        painterResource(Res.drawable.ic_close),
                        null,
                        Modifier.size(20.dp),
                        tint = EditorMuted,
                    )
                }
            }
            Column(
                modifier = Modifier.weight(
                    1f,
                ).verticalScroll(
                    rememberScrollState(),
                ).padding(start = 20.dp, end = 20.dp, top = 1.dp),
                verticalArrangement = Arrangement.spacedBy(13.dp),
            ) {
                EditorField(draft.name, tr(Res.string.quick_add_item_name), {
                    draft =
                        draft.copy(name = it)
                }, enabled = isEditable)
                val originalLabel = entry.localizedCategory()
                EditorField(
                    value = if (draft.category == entry.category) originalLabel else draft.category,
                    label = tr(Res.string.field_category),
                    onValueChange = { label ->
                        val category = if (label == originalLabel) entry.category else label
                        draft = draft.copy(category = category)
                    },
                    enabled = isEditable,
                )
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    EditorLabel(tr(Res.string.field_status))
                    Row(
                        Modifier.fillMaxWidth().border(
                            1.dp,
                            EditorOutline,
                            RoundedCornerShape(8.dp),
                        )
                            .padding(2.dp).selectableGroup(),
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        editableCollectionStatuses(entry.status).forEach { status ->
                            val selected = draft.status == status
                            Box(
                                Modifier.weight(1f).clip(RoundedCornerShape(6.dp))
                                    .background(if (selected) EditorOrange else Color.Transparent)
                                    .selectable(
                                        selected,
                                        enabled = isEditable,
                                        role = Role.Tab,
                                        onClick = { draft = draft.copy(status = status) },
                                    )
                                    .padding(horizontal = 4.dp, vertical = 6.dp),
                                contentAlignment = Alignment.Center,
                            ) {
                                Text(
                                    when (status) {
                                        CollectionEntryStatus.OWNED -> tr(
                                            Res.string.quick_add_owned,
                                        )
                                        CollectionEntryStatus.RESERVED -> tr(
                                            Res.string.quick_add_reserved,
                                        )
                                        CollectionEntryStatus.PLANNED_CLEANUP ->
                                            status.localizedLabel()
                                    },
                                    fontSize = 14.sp,
                                    lineHeight = 18.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = if (selected) Color.White else EditorMuted,
                                )
                            }
                        }
                    }
                }
                EditorField(draft.seriesName, tr(Res.string.field_series), {
                    draft =
                        draft.copy(seriesName = it)
                }, enabled = isEditable)
                EditorField(draft.characterName, tr(Res.string.field_character), {
                    draft =
                        draft.copy(characterName = it)
                }, enabled = isEditable)
                if (draft.isReserved) {
                    EditorField(
                        draft.reservationStore,
                        tr(Res.string.quick_add_reservation_store),
                        { draft = draft.copy(reservationStore = it) },
                        enabled = isEditable,
                    )
                    EditorField(
                        draft.releaseDate,
                        tr(Res.string.quick_add_release_date),
                        { draft = draft.copy(releaseDate = it) },
                        enabled = isEditable,
                    )
                    CalendarDateFeedback(draft.releaseDate)
                } else {
                    EditorField(draft.purchaseStore, tr(Res.string.quick_add_store), {
                        draft =
                            draft.copy(purchaseStore = it)
                    }, enabled = isEditable)
                }
                EditorField(
                    draft.price,
                    tr(Res.string.field_price),
                    { draft = draft.copy(price = it) },
                    enabled = isEditable,
                    keyboardType = KeyboardType.Number,
                )
                if (!draft.isPriceValid) {
                    Text(
                        tr(Res.string.invalid_price),
                        color = androidx.compose.material3.MaterialTheme.colorScheme.error,
                    )
                }
                val date = if (draft.isReserved) draft.orderDate else draft.purchaseDate
                EditorField(
                    date,
                    tr(
                        if (draft.isReserved) {
                            Res.string.collection_order_date_input
                        } else {
                            Res.string.collection_purchase_date_input
                        },
                    ),
                    { value ->
                        draft =
                            if (draft.isReserved) {
                                draft.copy(
                                    orderDate = value,
                                )
                            } else {
                                draft.copy(purchaseDate = value)
                            }
                    },
                    enabled = isEditable,
                )
                CalendarDateFeedback(date)
                EditorField(
                    draft.storageLocationId,
                    tr(Res.string.collection_storage_input),
                    { draft = draft.copy(storageLocationId = it) },
                    enabled = isEditable,
                )
                EditorField(
                    draft.relatedLink,
                    tr(Res.string.collection_link_input),
                    { draft = draft.copy(relatedLink = it) },
                    enabled = isEditable,
                    keyboardType = KeyboardType.Uri,
                )
                EditorField(draft.note, tr(Res.string.field_note), {
                    draft = draft.copy(note = it)
                }, multiline = true, enabled = isEditable)
            }
            FeatureFeedback(commandState.isRunning, commandState.hasFailure, submit)
            Button(
                onClick = submit,
                enabled = canSubmit,
                modifier = Modifier.fillMaxWidth().padding(
                    start = 20.dp,
                    end = 20.dp,
                    top = 5.dp,
                    bottom = 11.dp,
                ).heightIn(min = 42.dp),
                shape = RoundedCornerShape(8.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = EditorOrange,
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

@Composable
private fun EditorLabel(label: String) {
    Text(
        label,
        modifier = Modifier.heightIn(min = 16.dp).clearAndSetSemantics {
        },
        color = EditorMuted,
        fontSize = 12.sp,
        lineHeight = 15.sp,
        fontWeight = FontWeight.Medium,
    )
}

@Composable
internal fun EditorField(
    value: String,
    label: String,
    onValueChange: (String) -> Unit,
    multiline: Boolean = false,
    outlineColor: Color = EditorOutline,
    inputFontSize: TextUnit = 14.sp,
    enabled: Boolean = true,
    keyboardType: KeyboardType = KeyboardType.Text,
) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        EditorLabel(label)
        BasicTextField(
            value = value,
            onValueChange = onValueChange,
            enabled = enabled,
            keyboardOptions = KeyboardOptions(keyboardType = keyboardType),
            modifier = Modifier.fillMaxWidth().heightIn(min = if (multiline) 54.dp else 34.dp)
                .border(1.dp, outlineColor, RoundedCornerShape(8.dp))
                .semantics {
                    contentDescription = label
                }.padding(horizontal = 12.dp, vertical = 8.dp),
            singleLine = !multiline,
            textStyle = TextStyle(
                color = EditorInk,
                fontSize = inputFontSize,
                lineHeight = 18.sp,
                letterSpacing = 0.sp,
                fontWeight = FontWeight.Medium,
            ),
            cursorBrush = SolidColor(EditorOrange),
            decorationBox = { inner ->
                Box {
                    if (value.isEmpty()) {
                        Text(
                            label,
                            Modifier.clearAndSetSemantics {
                            },
                            color = EditorMuted.copy(alpha = 0.7f),
                            fontSize = 14.sp,
                            lineHeight = 18.sp,
                        )
                    }
                    inner()
                }
            },
        )
    }
}
