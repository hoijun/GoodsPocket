package goods.pocket.app.presentation.component

import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.SheetState
import androidx.compose.material3.SheetValue
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun rememberDismissGuardedSheetState(canDismiss: Boolean): SheetState {
    val currentCanDismiss by rememberUpdatedState(canDismiss)
    return rememberModalBottomSheetState(
        skipPartiallyExpanded = true,
        // Material hides the sheet before invoking onDismissRequest.
        confirmValueChange = { it != SheetValue.Hidden || currentCanDismiss },
    )
}
