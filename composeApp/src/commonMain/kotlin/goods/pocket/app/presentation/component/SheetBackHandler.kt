package goods.pocket.app.presentation.component

import androidx.compose.runtime.Composable

/** Installed inside the sheet window, so Back never falls through to its host or dialog. */
@Composable
internal expect fun SheetBackHandler()
