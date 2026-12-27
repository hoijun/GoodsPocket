package goods.pocket.app.presentation.events.editor

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.InputMode
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalInputModeManager
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import goods.pocket.app.presentation.collection.CollectionUiState
import goods.pocket.app.presentation.component.formPlatformTextStyle
import goods.pocket.app.presentation.i18n.localizedLabel
import goods.pocket.app.presentation.i18n.tr
import goodspocket.composeapp.generated.resources.Res
import goodspocket.composeapp.generated.resources.action_reload
import goodspocket.composeapp.generated.resources.collection_load_failed
import goodspocket.composeapp.generated.resources.collection_loading
import goodspocket.composeapp.generated.resources.detail_related_item
import goodspocket.composeapp.generated.resources.event_link_empty
import goodspocket.composeapp.generated.resources.event_link_empty_hint
import goodspocket.composeapp.generated.resources.event_link_none
import goodspocket.composeapp.generated.resources.event_link_unavailable
import goodspocket.composeapp.generated.resources.ic_check
import goodspocket.composeapp.generated.resources.ic_chevron
import org.jetbrains.compose.resources.painterResource

private data class LinkedGoodsOption(val id: String?, val label: String)

@Composable
internal fun EventLinkedEntryPicker(
    collection: CollectionUiState,
    selectedEntryId: String?,
    enabled: Boolean,
    onRetry: () -> Unit,
    onSelected: (String?) -> Unit,
) {
    var expanded by remember { mutableStateOf(false) }
    var anchorWidth by remember { mutableIntStateOf(0) }
    val density = LocalDensity.current
    val touchMode = LocalInputModeManager.current.inputMode == InputMode.Touch
    val focusManager = LocalFocusManager.current
    val pickerFocus = remember { FocusRequester() }
    val available = collection.entries.mapNotNull { entry ->
        if (entry.canceledAt != null) return@mapNotNull null

        LinkedGoodsOption(entry.id, "${entry.name} · ${entry.status.localizedLabel()}")
    }

    val awaitingEntries = available.isEmpty() && (collection.isLoading || collection.hasLoadFailure)
    val hasOptions = available.isNotEmpty() || selectedEntryId != null
    val empty = !awaitingEntries && !hasOptions
    val canOpen = enabled && hasOptions
    val label = tr(Res.string.detail_related_item)
    val options = listOf(LinkedGoodsOption(null, tr(Res.string.event_link_none))) + available

    val selectedLabel = when {
        awaitingEntries && collection.hasLoadFailure -> tr(Res.string.collection_load_failed)
        awaitingEntries -> tr(Res.string.collection_loading)
        empty -> tr(Res.string.event_link_empty)
        else -> options.firstOrNull { it.id == selectedEntryId }?.label
            ?: tr(Res.string.event_link_unavailable)
    }

    val shape = RoundedCornerShape(8.dp)
    val ink = Color(0xFF202838)
    val muted = Color(0xFF8A8F9B)
    val outline = Color(0xFFD7D6D8)
    val primary = Color(0xFFFF7445)
    val textStyle = TextStyle(
        fontSize = 14.sp,
        lineHeight = 18.sp,
        fontWeight = FontWeight.Medium,
        letterSpacing = 0.sp,
        platformStyle = formPlatformTextStyle(),
    )
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(
            label,
            color = muted,
            fontSize = 12.sp,
            lineHeight = 16.sp,
            fontWeight = FontWeight.Medium,
        )
        // 터치 시 선택란이 비활성화되어도 포커스가 첫 입력란으로 돌아가지 않게 한다.
        Box(
            Modifier.fillMaxWidth().focusRequester(pickerFocus).focusable(enabled = touchMode),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth().heightIn(min = 42.dp)
                    .onSizeChanged { anchorWidth = it.width }
                    .clip(shape).border(1.dp, outline, shape)
                    .clickable(enabled = canOpen, role = Role.Button) {
                        pickerFocus.requestFocus()
                        expanded = true
                    }
                    .semantics { contentDescription = label }
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(
                    selectedLabel,
                    Modifier.weight(1f),
                    color = if (canOpen) ink else muted,
                    style = textStyle,
                )
                if (hasOptions) {
                    Icon(
                        painterResource(Res.drawable.ic_chevron),
                        contentDescription = null,
                        modifier = Modifier.size(14.dp).rotate(
                            if (expanded &&
                                canOpen
                            ) {
                                270f
                            } else {
                                90f
                            },
                        ),
                        tint = muted,
                    )
                }
            }
            DropdownMenu(
                expanded = expanded && canOpen,
                onDismissRequest = { expanded = false },
                modifier = Modifier.width(
                    with(density) {
                        anchorWidth.toDp()
                    },
                ).heightIn(max = 280.dp),
                shape = shape,
                containerColor = Color(0xFFFFFCF8),
                border = BorderStroke(1.dp, outline),
                tonalElevation = 0.dp,
                shadowElevation = 0.dp,
            ) {
                options.forEach { option ->
                    key(option.id) {
                        val isSelected = selectedEntryId == option.id
                        DropdownMenuItem(
                            text = {
                                Text(
                                    option.label,
                                    color = ink,
                                    style = textStyle,
                                )
                            },
                            onClick = {
                                // 키보드 탐색 중 마지막 연결을 해제하면 선택란이 비활성화된다.
                                if (!touchMode && available.isEmpty()) {
                                    focusManager.moveFocus(FocusDirection.Next)
                                }
                                onSelected(option.id)
                                expanded = false
                            },
                            modifier = Modifier
                                .padding(horizontal = 4.dp)
                                .semantics { selected = isSelected },
                            contentPadding = PaddingValues(horizontal = 12.dp),
                            trailingIcon = {
                                if (isSelected) {
                                    Icon(
                                        painterResource(Res.drawable.ic_check),
                                        contentDescription = null,
                                        modifier = Modifier.size(18.dp),
                                        tint = primary,
                                    )
                                }
                            },
                        )
                    }
                }
            }
        }
        if (collection.hasLoadFailure) {
            if (!awaitingEntries) {
                Text(
                    tr(Res.string.collection_load_failed),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error,
                )
            }
            TextButton(onClick = onRetry, enabled = enabled) {
                Text(tr(Res.string.action_reload))
            }
        } else if (empty) {
            Text(
                tr(Res.string.event_link_empty_hint),
                color = muted,
                fontSize = 12.sp,
                lineHeight = 16.sp,
            )
        }
    }
}
