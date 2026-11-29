package goods.pocket.app.presentation.component

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import goods.pocket.app.presentation.i18n.tr
import goodspocket.composeapp.generated.resources.Res
import goodspocket.composeapp.generated.resources.action_close
import goodspocket.composeapp.generated.resources.detail_loading
import goodspocket.composeapp.generated.resources.detail_not_found

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun DetailLoadFeedbackSheet(
    isLoading: Boolean,
    hasFailure: Boolean,
    onRetry: () -> Unit,
    onDismiss: () -> Unit,
) {
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            if (isLoading || !hasFailure) {
                Text(tr(if (isLoading) Res.string.detail_loading else Res.string.detail_not_found))
            }
            FeatureFeedback(isLoading, hasFailure, onRetry)
            TextButton(onClick = onDismiss, modifier = Modifier.fillMaxWidth()) {
                Text(tr(Res.string.action_close))
            }
        }
    }
}
