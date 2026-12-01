package goods.pocket.app.presentation.component

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp
import goods.pocket.app.presentation.i18n.tr
import goodspocket.composeapp.generated.resources.Res
import goodspocket.composeapp.generated.resources.common_not_set
import goodspocket.composeapp.generated.resources.link_open_failed
import goodspocket.composeapp.generated.resources.open_related_link
import kotlinx.coroutines.CancellationException

@Composable
internal fun RelatedLinkAction(
    link: String?,
    modifier: Modifier = Modifier,
    style: TextStyle = MaterialTheme.typography.bodySmall,
) {
    val uriHandler = LocalUriHandler.current
    val webLink = remember(link) { safeWebLink(link) }
    var hasFailure by remember(link) { mutableStateOf(false) }
    val actionLabel = tr(Res.string.open_related_link)
    Column(modifier) {
        Text(
            text = link?.takeIf { it.isNotBlank() } ?: tr(Res.string.common_not_set),
            modifier = if (webLink != null) {
                Modifier.heightIn(min = 48.dp).clickable(
                    role = Role.Button,
                    onClickLabel = actionLabel,
                ) {
                    try {
                        uriHandler.openUri(webLink)
                        hasFailure = false
                    } catch (failure: Exception) {
                        if (failure is CancellationException) throw failure
                        // A platform may have no browser installed or reject a malformed web URL.
                        hasFailure = true
                    }
                }.padding(vertical = 8.dp)
            } else {
                Modifier
            },
            style = style,
            color = if (webLink !=
                null
            ) {
                MaterialTheme.colorScheme.primary
            } else {
                MaterialTheme.colorScheme.onSurface
            },
        )
        if (hasFailure) {
            Text(
                text = tr(Res.string.link_open_failed),
                color = MaterialTheme.colorScheme.error,
                style = MaterialTheme.typography.bodySmall,
            )
        }
    }
}
