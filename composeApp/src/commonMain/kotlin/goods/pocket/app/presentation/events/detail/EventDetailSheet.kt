package goods.pocket.app.presentation.events.detail

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import goods.pocket.app.domain.event.Event
import goods.pocket.app.domain.event.EventType
import goods.pocket.app.presentation.collection.CollectionUiState
import goods.pocket.app.presentation.component.HandleOnlyBottomSheet
import goods.pocket.app.presentation.component.SheetDismissHeader
import goods.pocket.app.presentation.component.SheetFormBody
import goods.pocket.app.presentation.component.sheetContentSize
import goods.pocket.app.presentation.component.sheetWindowInsets
import goods.pocket.app.presentation.i18n.formatDate
import goods.pocket.app.presentation.i18n.localizedLabel
import goods.pocket.app.presentation.i18n.tr
import goodspocket.composeapp.generated.resources.Res
import goodspocket.composeapp.generated.resources.action_delete
import goodspocket.composeapp.generated.resources.action_edit
import goodspocket.composeapp.generated.resources.action_reload
import goodspocket.composeapp.generated.resources.collection_load_failed
import goodspocket.composeapp.generated.resources.collection_loading
import goodspocket.composeapp.generated.resources.detail_location
import goodspocket.composeapp.generated.resources.detail_related_item
import goodspocket.composeapp.generated.resources.detail_related_preorder
import goodspocket.composeapp.generated.resources.detail_target_date
import goodspocket.composeapp.generated.resources.field_note
import goodspocket.composeapp.generated.resources.sheet_event_detail_title

private val EventDetailInk = Color(0xFF202838)
private val EventDetailMuted = Color(0xFF8A8F9B)
private val EventDetailOrange = Color(0xFFFF7445)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EventDetailSheet(
    event: Event,
    onDismiss: () -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
    collection: CollectionUiState = CollectionUiState(),
    onRetryCollection: () -> Unit = {},
    completionFeedback: @Composable () -> Unit = {},
) {
    val fields = eventDetailFields(event, collection)
    HandleOnlyBottomSheet(
        onDismissRequest = onDismiss,
        modifier = Modifier.sheetWindowInsets(),
        containerColor = Color.White,
        contentColor = EventDetailInk,
        scrimColor = Color.Black.copy(alpha = 0.57f),
        contentWindowInsets = { WindowInsets(0, 0, 0, 0) },
    ) {
        Column(Modifier.sheetContentSize(428.dp)) {
            SheetDismissHeader(title = tr(Res.string.sheet_event_detail_title))
            completionFeedback()
            SheetFormBody(
                horizontalPadding = 22.dp,
                containerColor = Color.White,
                footer = {
                    Row(
                        Modifier.fillMaxWidth().padding(
                            start = 22.dp,
                            end = 22.dp,
                            bottom = 10.dp,
                        ),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Button(
                            onClick = onEdit,
                            modifier = Modifier.weight(1f).heightIn(min = 48.dp),
                            shape = RoundedCornerShape(10.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = EventDetailOrange,
                            ),
                        ) {
                            Text(
                                tr(Res.string.action_edit),
                                fontSize = 15.sp,
                                fontWeight = FontWeight.SemiBold,
                            )
                        }
                        OutlinedButton(
                            onClick = onDelete,
                            modifier = Modifier.weight(1f).heightIn(min = 48.dp),
                            shape = RoundedCornerShape(10.dp),
                            border = BorderStroke(1.dp, EventDetailOrange),
                        ) {
                            Text(
                                tr(Res.string.action_delete),
                                color = EventDetailOrange,
                                fontSize = 15.sp,
                                fontWeight = FontWeight.SemiBold,
                            )
                        }
                    }
                },
            ) {
                Text(
                    event.title,
                    modifier = Modifier.padding(top = 1.dp),
                    fontSize = 22.5.sp,
                    lineHeight = 28.sp,
                    fontWeight = FontWeight.ExtraBold,
                )
                Spacer(Modifier.height(9.dp))
                val accent = when (event.eventType) {
                    EventType.PAYMENT_DUE -> EventDetailOrange
                    EventType.DELIVERY -> Color(0xFF36C781)
                    EventType.RELEASE, EventType.OFFLINE_EVENT -> Color(0xFF8F6EF2)
                }
                Text(
                    event.eventType.localizedLabel(),
                    Modifier.clip(RoundedCornerShape(10.dp)).background(accent.copy(alpha = 0.12f))
                        .padding(horizontal = 14.dp, vertical = 6.dp),
                    color = accent,
                    fontSize = 13.sp,
                    lineHeight = 16.sp,
                    fontWeight = FontWeight.SemiBold,
                )
                Spacer(Modifier.height(12.dp))
                fields.forEachIndexed { index, field ->
                    EventDetailMetadata(
                        field = field,
                        isFirst = index == 0,
                        onRetryCollection = onRetryCollection,
                    )
                    if (index < fields.lastIndex) HorizontalDivider(color = Color(0xFFEFEDEC))
                }
            }
        }
    }
}

@Composable
private fun EventDetailMetadata(
    field: EventDetailField,
    isFirst: Boolean,
    onRetryCollection: () -> Unit,
) {
    val label = when (field.kind) {
        EventDetailFieldKind.TARGET_DATE -> Res.string.detail_target_date
        EventDetailFieldKind.RELATED_PREORDER -> Res.string.detail_related_preorder
        EventDetailFieldKind.RELATED_ITEM,
        EventDetailFieldKind.RELATED_LOADING,
        EventDetailFieldKind.RELATED_LOAD_FAILED,
        -> Res.string.detail_related_item
        EventDetailFieldKind.LOCATION -> Res.string.detail_location
        EventDetailFieldKind.MEMO -> Res.string.field_note
    }
    Row(
        Modifier.fillMaxWidth().heightIn(
            min = if (isFirst) 41.dp else 45.dp,
        ).padding(top = 12.dp, bottom = 6.dp),
        verticalAlignment = Alignment.Top,
    ) {
        Text(
            tr(label),
            Modifier.width(115.dp).padding(top = 1.dp),
            color = EventDetailMuted,
            fontSize = 12.sp,
            lineHeight = 20.sp,
            fontWeight = FontWeight.SemiBold,
        )
        val failed = field.kind == EventDetailFieldKind.RELATED_LOAD_FAILED
        Column(Modifier.weight(1f)) {
            Text(
                text = when (field.kind) {
                    EventDetailFieldKind.TARGET_DATE -> formatDate(field.value)
                    EventDetailFieldKind.RELATED_LOADING -> tr(Res.string.collection_loading)
                    EventDetailFieldKind.RELATED_LOAD_FAILED ->
                        tr(Res.string.collection_load_failed)
                    else -> field.value
                },
                modifier = Modifier.semantics { if (failed) liveRegion = LiveRegionMode.Polite },
                color = EventDetailInk,
                fontSize = 13.25.sp,
                lineHeight = 20.sp,
                letterSpacing = 0.sp,
            )
            if (failed) {
                TextButton(onClick = onRetryCollection) {
                    Text(tr(Res.string.action_reload), color = EventDetailInk)
                }
            }
        }
    }
}
