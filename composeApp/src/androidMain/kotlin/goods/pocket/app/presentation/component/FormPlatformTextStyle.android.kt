package goods.pocket.app.presentation.component

import androidx.compose.ui.text.PlatformTextStyle

internal actual fun formPlatformTextStyle(): PlatformTextStyle? =
    PlatformTextStyle(includeFontPadding = false)
