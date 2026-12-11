package goods.pocket.app.presentation.component

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import goods.pocket.app.presentation.common.async.CommandState
import goods.pocket.app.presentation.i18n.tr
import goodspocket.composeapp.generated.resources.Res
import goodspocket.composeapp.generated.resources.action_cancel

@Composable
internal fun DeleteConfirmationDialog(
    title: String,
    body: String,
    confirmLabel: String,
    commandState: CommandState = CommandState(),
    onRetry: () -> Unit = {},
    onDismiss: () -> Unit,
    onConfirm: () -> Unit,
) {
    val orange = Color(0xFFFF7445)
    Spacer(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.08f)))
    Dialog(onDismissRequest = onDismiss) {
        Surface(
            modifier = Modifier.width(288.dp),
            shape = RoundedCornerShape(16.dp),
            color = Color.White,
            tonalElevation = 0.dp,
            shadowElevation = 0.5.dp,
        ) {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()).padding(
                    start = 16.dp,
                    top = 23.dp,
                    end = 16.dp,
                    bottom = 12.dp,
                ),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(5.dp),
            ) {
                FeatureFeedback(commandState.isRunning, commandState.hasFailure, onRetry)
                Text(
                    title,
                    color = Color(0xFF202838),
                    fontSize = 17.5.sp,
                    lineHeight = 24.sp,
                    letterSpacing = 0.sp,
                    fontWeight = FontWeight.ExtraBold,
                    textAlign = TextAlign.Center,
                )
                Text(
                    body,
                    modifier = Modifier.width(168.dp).padding(top = 1.dp),
                    color = Color(0xFF8A8F9B),
                    fontSize = 12.75.sp,
                    lineHeight = 17.sp,
                    letterSpacing = 0.sp,
                    minLines = 2,
                    textAlign = TextAlign.Center,
                )
                Row(
                    Modifier.fillMaxWidth().padding(top = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(9.dp),
                ) {
                    OutlinedButton(
                        onClick = onDismiss,
                        enabled = !commandState.isRunning,
                        modifier = Modifier.weight(1f).heightIn(min = 40.dp),
                        shape = RoundedCornerShape(8.dp),
                        border = BorderStroke(1.dp, Color(0xFFC8CDD6)),
                        colors = ButtonDefaults.outlinedButtonColors(
                            contentColor = Color(0xFF8A8F9B),
                        ),
                    ) {
                        Text(
                            tr(Res.string.action_cancel),
                            fontSize = 14.sp,
                            fontWeight = FontWeight.SemiBold,
                        )
                    }
                    Button(
                        onClick = onConfirm,
                        enabled = !commandState.isRunning,
                        modifier = Modifier.weight(1f).heightIn(min = 40.dp),
                        shape = RoundedCornerShape(8.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = orange),
                    ) {
                        Text(confirmLabel, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                    }
                }
            }
        }
    }
}
