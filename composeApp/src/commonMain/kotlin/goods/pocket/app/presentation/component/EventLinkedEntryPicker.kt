package goods.pocket.app.presentation.component

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import goods.pocket.app.domain.collection.CollectionEntry
import goods.pocket.app.presentation.i18n.localizedLabel
import goods.pocket.app.presentation.i18n.tr
import goodspocket.composeapp.generated.resources.Res
import goodspocket.composeapp.generated.resources.detail_related_item
import goodspocket.composeapp.generated.resources.event_link_none
import goodspocket.composeapp.generated.resources.event_link_unavailable

@Composable
internal fun EventLinkedEntryPicker(
    entries: List<CollectionEntry>,
    selectedEntryId: String?,
    enabled: Boolean,
    onSelected: (String?) -> Unit,
) {
    var expanded by remember { mutableStateOf(false) }
    val availableEntries = remember(entries) { entries.filter { it.canceledAt == null } }
    val selectedEntry = remember(entries, selectedEntryId) {
        entries.firstOrNull { it.id == selectedEntryId }
    }
    val label = tr(Res.string.detail_related_item)
    val selectedLabel = selectedEntry?.let { "${it.name} · ${it.status.localizedLabel()}" }
        ?: tr(
            if (selectedEntryId ==
                null
            ) {
                Res.string.event_link_none
            } else {
                Res.string.event_link_unavailable
            },
        )
    Column {
        Text(label, style = MaterialTheme.typography.labelMedium)
        Box {
            OutlinedButton(
                onClick = { expanded = true },
                enabled = enabled,
                modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).semantics {
                    contentDescription = label
                },
            ) {
                Text(selectedLabel)
            }
            DropdownMenu(expanded = expanded && enabled, onDismissRequest = { expanded = false }) {
                DropdownMenuItem(
                    text = { Text(tr(Res.string.event_link_none)) },
                    modifier = Modifier.semantics { selected = selectedEntryId == null },
                    onClick = {
                        onSelected(null)
                        expanded = false
                    },
                )
                availableEntries.forEach { entry ->
                    DropdownMenuItem(
                        text = { Text("${entry.name} · ${entry.status.localizedLabel()}") },
                        modifier = Modifier.semantics { selected = selectedEntryId == entry.id },
                        onClick = {
                            onSelected(entry.id)
                            expanded = false
                        },
                    )
                }
            }
        }
    }
}
