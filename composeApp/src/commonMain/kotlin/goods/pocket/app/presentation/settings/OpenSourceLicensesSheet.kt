package goods.pocket.app.presentation.settings

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import goods.pocket.app.presentation.i18n.tr
import goodspocket.composeapp.generated.resources.Res
import goodspocket.composeapp.generated.resources.action_close
import goodspocket.composeapp.generated.resources.action_retry
import goodspocket.composeapp.generated.resources.settings_license_list
import goodspocket.composeapp.generated.resources.settings_licenses
import goodspocket.composeapp.generated.resources.settings_licenses_failed
import goodspocket.composeapp.generated.resources.settings_licenses_loading
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun OpenSourceLicensesSheet(onDismiss: () -> Unit) {
    var content by remember { mutableStateOf<LicenseContent>(LicenseContent.Loading) }
    var attempt by remember { mutableIntStateOf(0) }
    var selectedId by rememberSaveable { mutableStateOf<String?>(null) }
    val libraryListState = rememberLazyListState()
    LaunchedEffect(attempt) {
        content = LicenseContent.Loading
        content = try {
            LicenseContent.Loaded(loadBundledLicenses())
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (failure: Exception) {
            // Resource loading is an I/O boundary; keep the cause alongside retryable UI state.
            LicenseContent.Failed(failure)
        }
    }
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = Color.White,
        contentWindowInsets = { WindowInsets.safeDrawing },
    ) {
        Column(Modifier.fillMaxWidth().fillMaxHeight(0.85f)) {
            Text(
                text = tr(Res.string.settings_licenses),
                style = MaterialTheme.typography.titleLarge,
                modifier = Modifier.padding(horizontal = 20.dp, vertical = 12.dp),
            )
            when (val current = content) {
                LicenseContent.Loading -> Text(
                    text = tr(Res.string.settings_licenses_loading),
                    modifier = Modifier.weight(1f).padding(20.dp),
                )
                is LicenseContent.Failed -> Column(Modifier.weight(1f).padding(20.dp)) {
                    Text(tr(Res.string.settings_licenses_failed))
                    TextButton(onClick = { attempt++ }) {
                        Text(tr(Res.string.action_retry))
                    }
                }
                is LicenseContent.Loaded -> {
                    val selected = current.entries.firstOrNull { it.id == selectedId }
                    if (selected != null) {
                        TextButton(
                            onClick = { selectedId = null },
                            modifier = Modifier.padding(horizontal = 12.dp),
                        ) {
                            Text(tr(Res.string.settings_license_list))
                        }
                    }
                    key(selectedId) {
                        LazyColumn(
                            state = if (selected ==
                                null
                            ) {
                                libraryListState
                            } else {
                                rememberLazyListState()
                            },
                            modifier = Modifier.weight(1f).testTag("licenses_content"),
                            contentPadding = PaddingValues(horizontal = 20.dp, vertical = 8.dp),
                        ) {
                            if (selected == null) {
                                items(current.entries, key = { it.id }) { entry ->
                                    Column(
                                        modifier = Modifier.fillMaxWidth()
                                            .clickable(role = Role.Button) { selectedId = entry.id }
                                            .padding(vertical = 14.dp),
                                    ) {
                                        Text(
                                            entry.title,
                                            style = MaterialTheme.typography.titleMedium,
                                        )
                                        Text(
                                            text = listOf(entry.version, entry.license)
                                                .filter { it.isNotBlank() }.joinToString(" · "),
                                            style = MaterialTheme.typography.bodySmall,
                                            color = SettingsReferenceColors.Muted,
                                        )
                                    }
                                    HorizontalDivider(color = SettingsReferenceColors.Outline)
                                }
                            } else {
                                item {
                                    Text(
                                        text = selected.title,
                                        style = MaterialTheme.typography.titleMedium,
                                        modifier = Modifier.padding(bottom = 16.dp),
                                    )
                                }
                                items(selected.paragraphs) { paragraph ->
                                    Text(
                                        text = paragraph,
                                        style = MaterialTheme.typography.bodySmall,
                                        modifier = Modifier.padding(bottom = 12.dp),
                                    )
                                }
                            }
                        }
                    }
                }
            }
            TextButton(
                onClick = onDismiss,
                modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 8.dp),
            ) {
                Text(tr(Res.string.action_close))
            }
        }
    }
}

private sealed interface LicenseContent {
    data object Loading : LicenseContent
    data class Loaded(val entries: List<BundledLicense>) : LicenseContent
    data class Failed(val cause: Exception) : LicenseContent
}

private data class BundledLicense(
    val id: String,
    val title: String,
    val version: String,
    val license: String,
    val paragraphs: List<String>,
)

private suspend fun loadBundledLicenses(): List<BundledLicense> = withContext(Dispatchers.Default) {
    val index = Res.readBytes("files/licenses/index.tsv").decodeToString()
    val entries = index.lines().filter { it.isNotBlank() }.map { line ->
        val fields = line.split('\t')
        check(fields.size == 5) { "Invalid bundled license index" }
        val notice = Res.readBytes("files/licenses/${fields[4]}").decodeToString()
        check(notice.isNotBlank()) { "Empty bundled license notice: ${fields[0]}" }
        BundledLicense(
            id = fields[0],
            title = fields[1],
            version = fields[2],
            license = fields[3],
            paragraphs = notice.split("\n\n").filter { it.isNotBlank() },
        )
    }
    check(entries.isNotEmpty()) { "Empty bundled license index" }
    entries
}
