package goods.pocket.app.presentation.settings

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import goods.pocket.app.presentation.i18n.tr
import goodspocket.composeapp.generated.resources.Res
import goodspocket.composeapp.generated.resources.ic_chevron
import goodspocket.composeapp.generated.resources.settings_app_version
import goodspocket.composeapp.generated.resources.settings_licenses
import goodspocket.composeapp.generated.resources.settings_version_unknown
import goodspocket.composeapp.generated.resources.tutorial_replay
import org.jetbrains.compose.resources.painterResource

@Composable
internal fun SettingsAppCard(
    appVersion: String?,
    onOpenLicenses: () -> Unit,
    isReplayEnabled: Boolean,
    onReplayTutorial: () -> Unit,
) {
    SettingsReferenceSurface(modifier = Modifier) {
        Column {
            Row(
                modifier = Modifier.fillMaxWidth()
                    .heightIn(min = SettingsReferenceMetrics.FormatRowHeight)
                    .padding(horizontal = 19.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = tr(Res.string.settings_app_version),
                    modifier = Modifier.weight(1f),
                    fontSize = SettingsReferenceMetrics.LanguageLabelFontSize,
                    fontWeight = FontWeight.SemiBold,
                )
                Text(
                    text = appVersion?.takeIf { it.isNotBlank() }
                        ?: tr(Res.string.settings_version_unknown),
                    color = SettingsReferenceColors.Muted,
                    fontSize = SettingsReferenceMetrics.LanguageLabelFontSize,
                    modifier = Modifier.padding(start = 16.dp),
                )
            }
            HorizontalDivider(
                modifier = Modifier.padding(horizontal = SettingsReferenceMetrics.DividerInset),
                color = SettingsReferenceColors.Outline,
            )
            SettingsAppActionRow(
                label = tr(Res.string.tutorial_replay),
                isEnabled = isReplayEnabled,
                onClick = onReplayTutorial,
            )
            HorizontalDivider(
                modifier = Modifier.padding(horizontal = SettingsReferenceMetrics.DividerInset),
                color = SettingsReferenceColors.Outline,
            )
            SettingsAppActionRow(
                label = tr(Res.string.settings_licenses),
                onClick = onOpenLicenses,
            )
        }
    }
}

@Composable
private fun SettingsAppActionRow(label: String, isEnabled: Boolean = true, onClick: () -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth()
            .clickable(enabled = isEnabled, role = Role.Button, onClick = onClick)
            .heightIn(min = SettingsReferenceMetrics.FormatRowHeight)
            .padding(horizontal = 19.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = label,
            modifier = Modifier.weight(1f),
            fontSize = SettingsReferenceMetrics.LanguageLabelFontSize,
            fontWeight = FontWeight.SemiBold,
        )
        Icon(
            painter = painterResource(Res.drawable.ic_chevron),
            contentDescription = null,
            tint = SettingsReferenceColors.Muted,
            modifier = Modifier.padding(start = 16.dp).size(16.dp),
        )
    }
}
