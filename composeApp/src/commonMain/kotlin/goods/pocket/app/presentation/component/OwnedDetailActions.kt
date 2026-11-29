package goods.pocket.app.presentation.component

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import goods.pocket.app.presentation.i18n.tr
import goodspocket.composeapp.generated.resources.Res
import goodspocket.composeapp.generated.resources.action_delete
import goodspocket.composeapp.generated.resources.action_edit

@Composable
internal fun OwnedDetailActions(enabled: Boolean, onEdit: () -> Unit, onDelete: () -> Unit) {
    val danger = Color(0xFFFF5A52)
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        OwnedDetailAction(
            modifier = Modifier.weight(1f),
            label = tr(Res.string.action_edit),
            enabled = enabled,
            container = MaterialTheme.colorScheme.primary,
            ink = Color.White,
            onClick = onEdit,
        )
        OwnedDetailAction(
            modifier = Modifier.weight(1f),
            label = tr(Res.string.action_delete),
            enabled = enabled,
            container = Color.White,
            ink = danger,
            border = BorderStroke(1.dp, danger),
            onClick = onDelete,
        )
    }
}

@Composable
private fun OwnedDetailAction(
    modifier: Modifier,
    label: String,
    enabled: Boolean,
    container: Color,
    ink: Color,
    border: BorderStroke? = null,
    onClick: () -> Unit,
) {
    val shape = RoundedCornerShape(4.dp)
    Button(
        onClick = onClick,
        enabled = enabled,
        modifier = modifier,
        shape = shape,
        contentPadding = PaddingValues(0.dp),
        colors = ButtonDefaults.buttonColors(
            containerColor = Color.Transparent,
            disabledContainerColor = Color.Transparent,
        ),
        elevation = null,
    ) {
        // The painted face meets the safe area while the full button remains tappable.
        Box(
            Modifier.fillMaxWidth().heightIn(min = 48.dp),
            contentAlignment = Alignment.BottomCenter,
        ) {
            Surface(
                shape = shape,
                color = if (enabled || border != null) {
                    container
                } else {
                    MaterialTheme.colorScheme.onSurface.copy(alpha = 0.12f)
                },
                contentColor = if (enabled) {
                    ink
                } else {
                    MaterialTheme.colorScheme.onSurface.copy(alpha = 0.38f)
                },
                border = border,
            ) {
                Box(
                    Modifier.fillMaxWidth()
                        .heightIn(min = CollectionDetailReferenceMetrics.ActionHeight)
                        .padding(horizontal = 12.dp, vertical = 4.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        label,
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold,
                    )
                }
            }
        }
    }
}
