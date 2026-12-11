package goods.pocket.app.presentation.component

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import goods.pocket.app.presentation.i18n.tr
import goods.pocket.app.presentation.navigation.ActiveDetail
import goods.pocket.app.presentation.navigation.ShellUiState
import org.jetbrains.compose.resources.StringResource

/** UI-only feedback shared between an editor's successful save and its destination detail sheet. */
internal class OverlayCompletionState {
    var notice: OverlayCompletionNotice? by mutableStateOf(null)
        private set

    fun show(detail: ActiveDetail, message: StringResource) {
        notice = OverlayCompletionNotice(detail, message)
    }

    fun clearUnless(navigation: ShellUiState) {
        if (notice?.detail != navigation.detail ||
            navigation.editor != null ||
            navigation.pendingDelete != null ||
            navigation.isQuickAddOpen
        ) {
            notice = null
        }
    }

    fun dismiss(expected: OverlayCompletionNotice) {
        if (notice === expected) notice = null
    }
}

internal class OverlayCompletionNotice(val detail: ActiveDetail, val message: StringResource)

@Composable
internal fun rememberOverlayCompletionState(
    navigation: ShellUiState,
    ownerKey: Any,
): OverlayCompletionState {
    val completion = remember(ownerKey) { OverlayCompletionState() }
    LaunchedEffect(
        navigation.detail,
        navigation.editor,
        navigation.pendingDelete,
        navigation.isQuickAddOpen,
    ) {
        completion.clearUnless(navigation)
    }
    return completion
}

@Composable
internal fun OverlayCompletionFeedback(completion: OverlayCompletionState, detail: ActiveDetail?) {
    completion.notice?.takeIf { it.detail == detail }?.let { notice ->
        key(notice) {
            CompletionFeedback(
                message = tr(notice.message),
                onDismiss = { completion.dismiss(notice) },
            )
        }
    }
}
