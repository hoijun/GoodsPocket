package goods.pocket.app.presentation.my

import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import goodspocket.composeapp.generated.resources.Res
import goodspocket.composeapp.generated.resources.ic_bars
import goodspocket.composeapp.generated.resources.ic_bell
import goodspocket.composeapp.generated.resources.ic_calendar
import goodspocket.composeapp.generated.resources.ic_chevron
import goodspocket.composeapp.generated.resources.ic_clock
import goodspocket.composeapp.generated.resources.ic_cloud
import goodspocket.composeapp.generated.resources.ic_cube
import goodspocket.composeapp.generated.resources.ic_gear
import org.jetbrains.compose.resources.painterResource

internal enum class MyReferenceIconKind {
    Collection,
    Calendar,
    Spending,
    Clock,
    Sync,
    Bell,
    Settings,
    Chevron,
}

@Composable
internal fun MyReferenceIcon(
    kind: MyReferenceIconKind,
    color: Color,
    modifier: Modifier = Modifier,
) {
    val resource = when (kind) {
        MyReferenceIconKind.Collection -> Res.drawable.ic_cube
        MyReferenceIconKind.Calendar -> Res.drawable.ic_calendar
        MyReferenceIconKind.Spending -> Res.drawable.ic_bars
        MyReferenceIconKind.Clock -> Res.drawable.ic_clock
        MyReferenceIconKind.Sync -> Res.drawable.ic_cloud
        MyReferenceIconKind.Bell -> Res.drawable.ic_bell
        MyReferenceIconKind.Settings -> Res.drawable.ic_gear
        MyReferenceIconKind.Chevron -> Res.drawable.ic_chevron
    }
    Icon(painterResource(resource), null, modifier, tint = color)
}
