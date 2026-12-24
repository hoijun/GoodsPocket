package goods.pocket.app.presentation.component

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import goods.pocket.app.presentation.common.async.CommandState
import goods.pocket.app.presentation.designsystem.GoodsPocketVisualTokens
import goods.pocket.app.presentation.i18n.tr
import goodspocket.composeapp.generated.resources.Res
import goodspocket.composeapp.generated.resources.action_retry
import goodspocket.composeapp.generated.resources.error_operation_failed

@Composable
internal fun SheetSubmitButton(
    label: String,
    commandState: CommandState,
    enabled: Boolean,
    bottomPadding: Dp,
    modifier: Modifier = Modifier,
    horizontalPadding: Dp = 20.dp,
    cornerRadius: Dp = 8.dp,
    onSubmit: () -> Unit,
) {
    if (commandState.isRunning) LinearProgressIndicator(Modifier.fillMaxWidth())
    if (commandState.hasFailure) {
        Text(
            tr(Res.string.error_operation_failed),
            modifier = Modifier.fillMaxWidth().padding(horizontal = horizontalPadding)
                .padding(bottom = 8.dp).semantics { liveRegion = LiveRegionMode.Polite },
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.error,
        )
    }

    Button(
        onClick = onSubmit,
        enabled = enabled,
        modifier = modifier.fillMaxWidth().padding(horizontal = horizontalPadding)
            .padding(bottom = bottomPadding).heightIn(min = 48.dp),
        shape = RoundedCornerShape(cornerRadius),
        colors = ButtonDefaults.buttonColors(
            containerColor = Color(GoodsPocketVisualTokens.PRIMARY),
            disabledContainerColor = Color(0xFFFFCDB8),
            disabledContentColor = Color.White,
        ),
    ) {
        Text(
            if (commandState.hasFailure) tr(Res.string.action_retry) else label,
            fontSize = 15.sp,
            lineHeight = 20.sp,
            fontWeight = FontWeight.SemiBold,
        )
    }
}
