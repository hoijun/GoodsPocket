package goods.pocket.app.presentation.settings

import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import goodspocket.composeapp.generated.resources.Res
import goodspocket.composeapp.generated.resources.ic_back
import goodspocket.composeapp.generated.resources.ic_calendar
import goodspocket.composeapp.generated.resources.ic_won
import org.jetbrains.compose.resources.painterResource

internal enum class SettingsLineIconKind {
    Back,
    Currency,
    Calendar,
}

@Composable
internal fun SettingsLineIcon(
    kind: SettingsLineIconKind,
    color: Color,
    modifier: Modifier = Modifier,
) {
    val resource = when (kind) {
        SettingsLineIconKind.Back -> Res.drawable.ic_back
        SettingsLineIconKind.Currency -> Res.drawable.ic_won
        SettingsLineIconKind.Calendar -> Res.drawable.ic_calendar
    }
    Icon(painterResource(resource), null, modifier, tint = color)
}
