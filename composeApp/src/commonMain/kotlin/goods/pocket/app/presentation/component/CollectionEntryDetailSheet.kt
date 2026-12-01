package goods.pocket.app.presentation.component

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import goods.pocket.app.domain.collection.CollectionEntry
import goods.pocket.app.domain.collection.CollectionEntryStatus
import goods.pocket.app.presentation.i18n.formatCurrency
import goods.pocket.app.presentation.i18n.formatDate
import goods.pocket.app.presentation.i18n.localizedCategory
import goods.pocket.app.presentation.i18n.localizedLabel
import goods.pocket.app.presentation.i18n.tr
import goods.pocket.app.presentation.state.CommandState
import goodspocket.composeapp.generated.resources.Res
import goodspocket.composeapp.generated.resources.action_cancel_preorder
import goodspocket.composeapp.generated.resources.action_close
import goodspocket.composeapp.generated.resources.action_delete
import goodspocket.composeapp.generated.resources.action_edit
import goodspocket.composeapp.generated.resources.action_mark_received
import goodspocket.composeapp.generated.resources.collection_series_category
import goodspocket.composeapp.generated.resources.common_not_set
import goodspocket.composeapp.generated.resources.common_unknown
import goodspocket.composeapp.generated.resources.detail_collection_order_date
import goodspocket.composeapp.generated.resources.detail_collection_purchase_date
import goodspocket.composeapp.generated.resources.detail_collection_purchase_price
import goodspocket.composeapp.generated.resources.detail_collection_purchase_store
import goodspocket.composeapp.generated.resources.detail_collection_storage_location
import goodspocket.composeapp.generated.resources.detail_expected_release_date
import goodspocket.composeapp.generated.resources.detail_related_link
import goodspocket.composeapp.generated.resources.detail_reservation_amount
import goodspocket.composeapp.generated.resources.detail_reservation_store
import goodspocket.composeapp.generated.resources.field_note
import goodspocket.composeapp.generated.resources.ic_close
import org.jetbrains.compose.resources.painterResource

private val MediaPlaceholder = Color(0xFFD7D2CC)
private val DetailInk = Color(0xFF202838)
private val DetailMutedInk = Color(0xFF8A8F9B)
private val DetailDivider = Color(0xFFEAE6E2)
private val DetailDanger = Color(0xFFFF5A52)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CollectionEntryDetailSheet(
    entry: CollectionEntry,
    commandState: CommandState = CommandState(),
    actionsEnabled: Boolean = true,
    receiptEnabled: Boolean = true,
    canDismiss: Boolean = !commandState.isRunning,
    onRetry: () -> Unit = {},
    onDismiss: () -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
    onMarkReceived: (() -> Unit)? = null,
    completionFeedback: @Composable () -> Unit = {},
) {
    val sheetState = rememberDismissGuardedSheetState(canDismiss)
    val sheetHeight = boundedDetailSheetHeight(CollectionDetailReferenceMetrics.SheetHeight)

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        dragHandle = null,
        shape = RoundedCornerShape(
            topStart = CollectionDetailReferenceMetrics.SheetCornerRadius,
            topEnd = CollectionDetailReferenceMetrics.SheetCornerRadius,
        ),
        containerColor = Color.White,
        contentColor = DetailInk,
        scrimColor = if (entry.status == CollectionEntryStatus.OWNED) {
            Color(0x88000000)
        } else {
            Color.Black.copy(alpha = 0.32f)
        },
        tonalElevation = 0.dp,
        contentWindowInsets = { WindowInsets(0, 0, 0, 0) },
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .height(sheetHeight)
                .windowInsetsPadding(
                    WindowInsets.safeDrawing.only(
                        WindowInsetsSides.Horizontal + WindowInsetsSides.Bottom,
                    ),
                ),
        ) {
            CollectionDetailHeader(onDismiss = onDismiss)
            completionFeedback()
            FeatureFeedback(commandState.isRunning, commandState.hasFailure, onRetry)
            Box(modifier = Modifier.weight(1f)) {
                CollectionDetailContent(
                    entry = entry,
                )
            }
            CollectionDetailFooter(
                entry = entry,
                isEnabled = actionsEnabled && !commandState.isRunning,
                receiptEnabled = receiptEnabled,
                onEdit = { if (!commandState.isRunning) onEdit() },
                onDelete = { if (!commandState.isRunning) onDelete() },
                onMarkReceived = onMarkReceived?.let { action ->
                    { if (!commandState.isRunning) action() }
                },
            )
        }
    }
}

@Composable
private fun CollectionDetailHeader(onDismiss: () -> Unit) {
    val closeDescription = tr(Res.string.action_close)
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(CollectionDetailReferenceMetrics.HeaderHeight),
    ) {
        Box(
            modifier = Modifier
                .align(Alignment.TopCenter)
                .padding(top = 11.dp)
                .width(36.dp)
                .height(4.dp)
                .clip(CircleShape)
                .background(Color(0xFFC8C9CC)),
        )
        IconButton(
            onClick = onDismiss,
            modifier = Modifier
                .align(Alignment.CenterEnd)
                .padding(end = 8.dp)
                .size(40.dp)
                .semantics { contentDescription = closeDescription },
        ) {
            Icon(
                painterResource(Res.drawable.ic_close),
                null,
                Modifier.size(CollectionDetailReferenceMetrics.CloseIconSize),
                tint = DetailMutedInk,
            )
        }
    }
}

@Composable
private fun CollectionDetailContent(entry: CollectionEntry) {
    val scrollState = key(entry.id, entry.status) { rememberScrollState() }
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(scrollState)
            .padding(horizontal = CollectionDetailReferenceMetrics.HorizontalPadding),
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(CollectionDetailReferenceMetrics.MediaHeight)
                .clip(RoundedCornerShape(CollectionDetailReferenceMetrics.MediaCornerRadius))
                .background(MediaPlaceholder),
        )
        Spacer(modifier = Modifier.height(CollectionDetailReferenceMetrics.MediaContentGap))
        CollectionStatusBadge(status = entry.status)
        Spacer(modifier = Modifier.height(CollectionDetailReferenceMetrics.BadgeTitleGap))
        Text(
            text = entry.name,
            style = MaterialTheme.typography.titleMedium.copy(
                fontSize = CollectionDetailReferenceMetrics.TitleFontSize,
                lineHeight = 22.sp,
                fontWeight = FontWeight.Bold,
            ),
            color = DetailInk,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
        Spacer(modifier = Modifier.height(CollectionDetailReferenceMetrics.TitleSubtitleGap))
        Text(
            text = collectionDetailSubtitle(entry),
            style = MaterialTheme.typography.bodySmall.copy(
                fontSize = 10.5.sp,
                lineHeight = 16.sp,
            ),
            color = DetailMutedInk,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        val metadataGap = if (entry.status == CollectionEntryStatus.RESERVED) {
            CollectionDetailReferenceMetrics.TitleMetadataGap
        } else {
            CollectionDetailReferenceMetrics.OwnedTitleMetadataGap
        }
        Spacer(modifier = Modifier.height(metadataGap))
        HorizontalDivider(color = DetailDivider)
        CollectionMetadata(entry = entry)
    }
}

@Composable
private fun CollectionDetailFooter(
    entry: CollectionEntry,
    isEnabled: Boolean,
    receiptEnabled: Boolean,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
    onMarkReceived: (() -> Unit)?,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = CollectionDetailReferenceMetrics.HorizontalPadding)
            .padding(top = CollectionDetailReferenceMetrics.ActionTopGap),
    ) {
        if (entry.status == CollectionEntryStatus.RESERVED && onMarkReceived != null) {
            Button(
                onClick = onMarkReceived,
                enabled = isEnabled && receiptEnabled,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = CollectionDetailReferenceMetrics.ActionHeight),
                shape = RoundedCornerShape(8.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.primary,
                    contentColor = Color.White,
                ),
                elevation = ButtonDefaults.buttonElevation(0.dp, 0.dp, 0.dp, 0.dp, 0.dp),
            ) {
                Text(tr(Res.string.action_mark_received))
            }
            Spacer(modifier = Modifier.height(6.dp))
        }
        if (entry.status == CollectionEntryStatus.OWNED) {
            OwnedDetailActions(isEnabled, onEdit, onDelete)
            return@Column
        }
        CollectionDetailActions(
            isEnabled = isEnabled,
            deleteLabel = tr(
                if (entry.status == CollectionEntryStatus.RESERVED) {
                    Res.string.action_cancel_preorder
                } else {
                    Res.string.action_delete
                },
            ),
            onEdit = onEdit,
            onDelete = onDelete,
        )
    }
}

@Composable
private fun collectionDetailSubtitle(entry: CollectionEntry): String {
    val series = entry.seriesName ?: tr(Res.string.common_unknown)
    val character = entry.characterName
        ?.takeUnless { characterName -> entry.name.contains(characterName, ignoreCase = true) }
    val category = entry.localizedCategory()
    return if (character == null) {
        tr(Res.string.collection_series_category, series, category)
    } else {
        "$series · $character · $category"
    }
}

@Composable
private fun CollectionStatusBadge(status: CollectionEntryStatus) {
    val containerColor = when (status) {
        CollectionEntryStatus.OWNED -> MaterialTheme.colorScheme.secondaryContainer
        CollectionEntryStatus.RESERVED -> MaterialTheme.colorScheme.primaryContainer
        CollectionEntryStatus.PLANNED_CLEANUP -> MaterialTheme.colorScheme.tertiaryContainer
    }
    val contentColor = when (status) {
        CollectionEntryStatus.OWNED -> MaterialTheme.colorScheme.secondary
        CollectionEntryStatus.RESERVED -> MaterialTheme.colorScheme.primary
        CollectionEntryStatus.PLANNED_CLEANUP -> MaterialTheme.colorScheme.tertiary
    }
    Surface(
        shape = CircleShape,
        color = containerColor,
        contentColor = contentColor,
    ) {
        Text(
            text = status.localizedLabel(),
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 3.dp),
            style = MaterialTheme.typography.labelSmall.copy(
                fontSize = 9.sp,
                lineHeight = 14.sp,
                fontWeight = FontWeight.Bold,
            ),
        )
    }
}

@Composable
private fun CollectionMetadata(entry: CollectionEntry) {
    when (entry.status) {
        CollectionEntryStatus.RESERVED -> {
            CollectionMetadataRow(
                label = tr(Res.string.detail_collection_order_date),
                value =
                entry.reservation?.orderDate?.let { formatDate(it) }
                    ?: tr(Res.string.common_not_set),
            )
            CollectionMetadataRow(
                label = tr(Res.string.detail_expected_release_date),
                value = entry.releaseDate?.let { formatDate(it) } ?: tr(Res.string.common_not_set),
            )
            CollectionMetadataRow(
                label = tr(Res.string.detail_reservation_store),
                value = entry.reservationStore ?: tr(Res.string.common_unknown),
            )
            CollectionMetadataRow(
                label = tr(Res.string.detail_reservation_amount),
                value =
                entry.recordedPrice?.let { formatCurrency(it, entry.currencyCode) }
                    ?: tr(Res.string.common_not_set),
            )
            CollectionMetadataRow(
                label = tr(Res.string.detail_related_link),
                value = entry.relatedLink ?: tr(Res.string.common_not_set),
                relatedLink = entry.relatedLink,
            )
            CollectionNote(note = entry.note ?: tr(Res.string.common_not_set))
        }

        CollectionEntryStatus.OWNED,
        CollectionEntryStatus.PLANNED_CLEANUP,
        -> {
            CollectionMetadataRow(
                label = tr(Res.string.detail_collection_purchase_date),
                value = entry.purchaseDate?.let { formatDate(it) } ?: tr(Res.string.common_not_set),
            )
            CollectionMetadataRow(
                label = tr(Res.string.detail_collection_purchase_store),
                value = entry.purchaseStore ?: tr(Res.string.common_unknown),
            )
            CollectionMetadataRow(
                label = tr(Res.string.detail_collection_purchase_price),
                value =
                entry.recordedPrice?.let {
                    formatCurrency(it, entry.currencyCode)
                } ?: tr(Res.string.common_not_set),
            )
            CollectionMetadataRow(
                label = tr(Res.string.detail_collection_storage_location),
                value = entry.storageLocationId ?: tr(Res.string.common_not_set),
            )
            CollectionNote(
                note = entry.note ?: tr(Res.string.common_not_set),
                topPadding = CollectionDetailReferenceMetrics.OwnedNoteTopPadding,
            )
            CollectionMetadataRow(
                label = tr(Res.string.detail_related_link),
                value = entry.relatedLink ?: tr(Res.string.common_not_set),
                relatedLink = entry.relatedLink,
            )
        }
    }
}

@Composable
private fun CollectionMetadataRow(label: String, value: String, relatedLink: String? = null) {
    Box(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = CollectionDetailReferenceMetrics.MetadataRowHeight),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = label,
                modifier = Modifier.weight(0.48f),
                style = MaterialTheme.typography.bodySmall.copy(
                    fontSize = CollectionDetailReferenceMetrics.MetadataFontSize,
                    lineHeight = 15.sp,
                ),
                color = DetailInk,
            )
            val valueStyle = MaterialTheme.typography.bodySmall.copy(
                fontSize = CollectionDetailReferenceMetrics.MetadataFontSize,
                lineHeight = 15.sp,
            )
            if (relatedLink != null) {
                RelatedLinkAction(relatedLink, Modifier.weight(0.52f), style = valueStyle)
            } else {
                Text(
                    text = value,
                    modifier = Modifier.weight(0.52f),
                    style = valueStyle,
                    color = DetailInk,
                )
            }
        }
        HorizontalDivider(modifier = Modifier.align(Alignment.BottomCenter), color = DetailDivider)
    }
}

@Composable
private fun CollectionNote(
    note: String,
    topPadding: Dp = CollectionDetailReferenceMetrics.NoteTopPadding,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = CollectionDetailReferenceMetrics.NoteHeight)
            .padding(top = topPadding),
        verticalArrangement = Arrangement.spacedBy(CollectionDetailReferenceMetrics.NoteTextGap),
    ) {
        Text(
            text = tr(Res.string.field_note),
            style = MaterialTheme.typography.labelSmall.copy(
                fontSize = CollectionDetailReferenceMetrics.MetadataFontSize,
                lineHeight = 14.sp,
                fontWeight = FontWeight.Bold,
            ),
            color = DetailInk,
        )
        Text(
            text = note,
            style = MaterialTheme.typography.bodySmall.copy(
                fontSize = CollectionDetailReferenceMetrics.MetadataFontSize,
                lineHeight = 15.sp,
            ),
            color = DetailInk,
        )
    }
}

@Composable
private fun CollectionDetailActions(
    isEnabled: Boolean,
    deleteLabel: String,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Button(
            onClick = onEdit,
            enabled = isEnabled,
            modifier = Modifier
                .weight(1f)
                .heightIn(min = CollectionDetailReferenceMetrics.ActionHeight),
            shape = RoundedCornerShape(4.dp),
            colors = ButtonDefaults.buttonColors(
                containerColor = MaterialTheme.colorScheme.primary,
                contentColor = Color.White,
            ),
            elevation = ButtonDefaults.buttonElevation(0.dp, 0.dp, 0.dp, 0.dp, 0.dp),
        ) {
            Text(
                text = tr(Res.string.action_edit),
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.Bold,
            )
        }
        OutlinedButton(
            onClick = onDelete,
            enabled = isEnabled,
            modifier = Modifier
                .weight(1f)
                .heightIn(min = CollectionDetailReferenceMetrics.ActionHeight),
            shape = RoundedCornerShape(4.dp),
            border = BorderStroke(1.dp, DetailDanger),
            colors = ButtonDefaults.outlinedButtonColors(
                containerColor = Color.White,
                contentColor = DetailDanger,
            ),
        ) {
            Text(
                text = deleteLabel,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.Bold,
            )
        }
    }
}
