package goods.pocket.app.presentation.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import goods.pocket.app.presentation.i18n.tr
import goodspocket.composeapp.generated.resources.Res
import goodspocket.composeapp.generated.resources.action_retry

@Composable
internal fun SettingsFeedbackCard(title: String, showProgress: Boolean, onRetry: () -> Unit) {
    SettingsReferenceSurface(modifier = Modifier.padding(top = 3.dp, bottom = 12.dp)) {
        Column(
            modifier = Modifier.padding(start = 13.dp, end = 13.dp, top = 18.dp, bottom = 12.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(
                text = title,
                modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                fontSize = 17.sp,
                lineHeight = 22.sp,
                fontWeight = FontWeight.Bold,
            )
            Spacer(Modifier.height(16.dp))
            if (showProgress) {
                CircularProgressIndicator(
                    Modifier.size(24.dp),
                    color = SettingsReferenceColors.Primary,
                )
            } else {
                Box(
                    modifier = Modifier.fillMaxWidth()
                        .clickable(role = Role.Button, onClick = onRetry)
                        .padding(top = 5.dp, bottom = 6.dp)
                        .background(SettingsReferenceColors.Primary, RoundedCornerShape(8.dp))
                        .heightIn(min = 37.dp)
                        .padding(horizontal = 12.dp, vertical = 6.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = tr(Res.string.action_retry),
                        color = SettingsReferenceColors.SelectedContent,
                        fontSize = 14.sp,
                        lineHeight = 18.sp,
                        fontWeight = FontWeight.SemiBold,
                    )
                }
            }
        }
    }
}
