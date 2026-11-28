package goods.pocket.app.presentation.designsystem

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import goods.pocket.app.presentation.i18n.localizedLabel
import goods.pocket.app.presentation.i18n.tr
import goods.pocket.app.presentation.navigation.AppDestination
import goodspocket.composeapp.generated.resources.Res
import goodspocket.composeapp.generated.resources.ic_calendar
import goodspocket.composeapp.generated.resources.ic_calendar_selected
import goodspocket.composeapp.generated.resources.ic_cube
import goodspocket.composeapp.generated.resources.ic_cube_selected
import goodspocket.composeapp.generated.resources.ic_home
import goodspocket.composeapp.generated.resources.ic_home_selected
import goodspocket.composeapp.generated.resources.ic_plus
import goodspocket.composeapp.generated.resources.ic_user
import goodspocket.composeapp.generated.resources.ic_user_selected
import goodspocket.composeapp.generated.resources.quick_add_title
import org.jetbrains.compose.resources.painterResource

@Composable
fun GoodsPocketImageLockedCard(
    modifier: Modifier = Modifier,
    containerColor: Color = MaterialTheme.colorScheme.surface,
    onClick: (() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    val cardContent: @Composable () -> Unit = {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            content = content,
        )
    }
    if (onClick != null) {
        Surface(
            onClick = onClick,
            modifier = modifier.fillMaxWidth(),
            shape = MaterialTheme.shapes.large,
            color = containerColor,
            contentColor = MaterialTheme.colorScheme.onSurface,
            shadowElevation = 4.dp,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            content = cardContent,
        )
        return
    }

    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.large,
        color = containerColor,
        contentColor = MaterialTheme.colorScheme.onSurface,
        shadowElevation = 4.dp,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        content = cardContent,
    )
}

@Composable
fun GoodsPocketImageLockedBadge(
    text: String,
    modifier: Modifier = Modifier,
    tone: GoodsPocketBadgeTone = GoodsPocketBadgeTone.Neutral,
) {
    val colors = tone.colors()
    Surface(
        modifier = modifier,
        shape = CircleShape,
        color = colors.container,
        contentColor = colors.content,
    ) {
        Text(
            text = text,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

enum class GoodsPocketBadgeTone {
    Neutral,
    Owned,
    Reserved,
    Event,
    Danger,
}

@Composable
fun GoodsPocketImageLockedSegmentedControl(
    options: List<String>,
    selectedIndex: Int,
    onSelectedIndexChange: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = CircleShape,
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    ) {
        Row(
            modifier = Modifier.padding(4.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            options.forEachIndexed { index, option ->
                val selected = index == selectedIndex
                Surface(
                    onClick = { onSelectedIndexChange(index) },
                    modifier = Modifier.weight(1f),
                    shape = CircleShape,
                    color = if (selected) MaterialTheme.colorScheme.primary else Color.Transparent,
                    contentColor = if (selected) {
                        MaterialTheme.colorScheme.onPrimary
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    },
                ) {
                    Text(
                        text = option,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 9.dp),
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold,
                        textAlign = TextAlign.Center,
                    )
                }
            }
        }
    }
}

@Composable
fun GoodsPocketImageLockedSearchField(
    value: String,
    onValueChange: (String) -> Unit,
    placeholder: String,
    modifier: Modifier = Modifier,
) {
    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        modifier = modifier.fillMaxWidth(),
        placeholder = {
            Text(
                text = placeholder,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        },
        singleLine = true,
        shape = MaterialTheme.shapes.large,
        colors = goodsPocketOutlinedFieldColors(),
    )
}

@Composable
fun GoodsPocketImageLockedBottomBar(
    selectedPrimaryDestination: AppDestination,
    onSelectDestination: (AppDestination) -> Unit,
    onQuickAdd: () -> Unit,
) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(0.dp),
        color = Color(GoodsPocketVisualTokens.BACKGROUND),
        tonalElevation = 0.dp,
        shadowElevation = 0.dp,
        border = BorderStroke(1.dp, Color(0xFFF3F0EE)),
    ) {
        // Paint behind the system bars, but keep every control inside the safe area.
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .windowInsetsPadding(
                    WindowInsets.systemBars.union(WindowInsets.displayCutout)
                        .only(WindowInsetsSides.Horizontal + WindowInsetsSides.Bottom),
                ),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth()
                    .heightIn(min = ImageLockedNavigationMetrics.ContentMinHeight),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                AppDestination.primaryDestinations.forEachIndexed { index, destination ->
                    if (index == 2) {
                        Spacer(modifier = Modifier.width(68.dp))
                    }
                    val label = destination.localizedLabel()
                    val selected = destination.route == selectedPrimaryDestination.route
                    GoodsPocketImageLockedBottomBarItem(
                        destination = destination,
                        label = label,
                        selected = selected,
                        onClick = { onSelectDestination(destination) },
                    )
                }
            }
            GoodsPocketCenteredQuickAddButton(
                onClick = onQuickAdd,
                modifier = Modifier.align(Alignment.Center),
            )
        }
    }
}

@Composable
fun GoodsPocketCenteredQuickAddButton(onClick: () -> Unit, modifier: Modifier = Modifier) {
    val description = tr(Res.string.quick_add_title)
    Surface(
        onClick = onClick,
        modifier = modifier
            .semantics { contentDescription = description }
            .offset(x = (-1).dp)
            .size(ImageLockedNavigationMetrics.QuickAddDiameter),
        shape = CircleShape,
        color = MaterialTheme.colorScheme.primary,
        contentColor = MaterialTheme.colorScheme.onPrimary,
        shadowElevation = ImageLockedNavigationMetrics.QuickAddShadowElevation,
    ) {
        Box(contentAlignment = Alignment.Center) {
            Icon(painterResource(Res.drawable.ic_plus), null, Modifier.size(18.dp), tint = Color.White)
        }
    }
}

@Composable
private fun RowScope.GoodsPocketImageLockedBottomBarItem(
    destination: AppDestination,
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
) {
    val interactionSource = remember { MutableInteractionSource() }

    Column(
        modifier = Modifier
            .weight(1f)
            .offset(x = destination.referenceBottomNavOffset())
            .selectable(
                selected = selected,
                onClick = onClick,
                role = Role.Tab,
                interactionSource = interactionSource,
                indication = null,
            )
            .padding(top = 8.dp, bottom = 5.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(5.dp),
    ) {
        GoodsPocketBottomNavIcon(
            destination = destination,
            selected = selected,
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium.copy(
                fontSize = ImageLockedNavigationMetrics.LabelFontSize,
                lineHeight = 11.sp,
            ),
            color = if (selected) {
                MaterialTheme.colorScheme.primary
            } else {
                MaterialTheme.colorScheme.onSurfaceVariant
            },
        )
    }
}

private fun AppDestination.referenceBottomNavOffset() = when (this) {
    AppDestination.Home -> 2.dp
    AppDestination.Collection -> (-4).dp
    AppDestination.Events -> 2.dp
    AppDestination.My -> (-4).dp
    AppDestination.Settings -> 0.dp
}

private fun AppDestination.referenceBottomNavIconOffset() = when (this) {
    AppDestination.Home -> 0.dp
    AppDestination.Collection -> 2.dp
    AppDestination.Events -> 2.dp
    AppDestination.My -> 3.dp
    AppDestination.Settings -> 0.dp
}

@Composable
private fun GoodsPocketBottomNavIcon(destination: AppDestination, selected: Boolean) {
    val color = if (selected) {
        MaterialTheme.colorScheme.primary
    } else {
        MaterialTheme.colorScheme.onSurfaceVariant
    }
    val resource = when (destination) {
        AppDestination.Home -> if (selected) Res.drawable.ic_home_selected else Res.drawable.ic_home
        AppDestination.Collection -> if (selected) Res.drawable.ic_cube_selected else Res.drawable.ic_cube
        AppDestination.Events -> if (selected) Res.drawable.ic_calendar_selected else Res.drawable.ic_calendar
        AppDestination.My -> if (selected) Res.drawable.ic_user_selected else Res.drawable.ic_user
        AppDestination.Settings -> return
    }
    Icon(
        painterResource(resource),
        contentDescription = null,
        modifier = Modifier.offset(y = destination.referenceBottomNavIconOffset())
            .size(ImageLockedNavigationMetrics.IconSize),
        tint = color,
    )
}

@Composable
private fun GoodsPocketBadgeTone.colors(): BadgeColors = when (this) {
    GoodsPocketBadgeTone.Neutral -> BadgeColors(
        container = MaterialTheme.colorScheme.surfaceContainerLow,
        content = MaterialTheme.colorScheme.onSurfaceVariant,
    )
    GoodsPocketBadgeTone.Owned -> BadgeColors(
        container = MaterialTheme.colorScheme.secondaryContainer,
        content = MaterialTheme.colorScheme.onSecondaryContainer,
    )
    GoodsPocketBadgeTone.Reserved -> BadgeColors(
        container = MaterialTheme.colorScheme.primaryContainer,
        content = MaterialTheme.colorScheme.primary,
    )
    GoodsPocketBadgeTone.Event -> BadgeColors(
        container = MaterialTheme.colorScheme.tertiaryContainer,
        content = MaterialTheme.colorScheme.onTertiaryContainer,
    )
    GoodsPocketBadgeTone.Danger -> BadgeColors(
        container = MaterialTheme.colorScheme.errorContainer,
        content = MaterialTheme.colorScheme.error,
    )
}

private data class BadgeColors(val container: Color, val content: Color)
