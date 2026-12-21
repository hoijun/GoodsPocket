package goods.pocket.app.presentation.quickadd

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import goods.pocket.app.presentation.common.async.CommandState
import goods.pocket.app.presentation.component.FeatureFeedback
import goods.pocket.app.presentation.component.HandleOnlyBottomSheet
import goods.pocket.app.presentation.component.SheetDismissHeader
import goods.pocket.app.presentation.component.SheetFormBody
import goods.pocket.app.presentation.component.formPlatformTextStyle
import goods.pocket.app.presentation.i18n.tr
import goods.pocket.app.presentation.tutorial.LocalTutorialInteraction
import goods.pocket.app.presentation.tutorial.LocalTutorialTargets
import goods.pocket.app.presentation.tutorial.TutorialScrim
import goods.pocket.app.presentation.tutorial.TutorialTarget
import goods.pocket.app.presentation.tutorial.TutorialWindowOverlay
import goods.pocket.app.presentation.tutorial.rememberTutorialTargets
import goods.pocket.app.presentation.tutorial.tutorialAllows
import goods.pocket.app.presentation.tutorial.tutorialBringIntoView
import goods.pocket.app.presentation.tutorial.tutorialSemantics
import goods.pocket.app.presentation.tutorial.tutorialTarget
import goodspocket.composeapp.generated.resources.Res
import goodspocket.composeapp.generated.resources.action_save
import goodspocket.composeapp.generated.resources.quick_add_title

private val QuickAddInk = Color(0xFF202838)
private val QuickAddMuted = Color(0xFF8A8F9B)
private val QuickAddOrange = Color(0xFFFF7445)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun QuickAddReferenceSheet(
    canSubmit: Boolean,
    commandState: CommandState,
    canDismiss: Boolean,
    fieldSpacing: Dp,
    onDismiss: () -> Unit,
    onSubmit: () -> Unit,
    content: @Composable ColumnScope.() -> Unit,
) {
    val tutorialActive = LocalTutorialInteraction.current?.state?.isActive == true
    val density = LocalDensity.current
    val windowHeight = LocalWindowInfo.current.containerSize.height
    val keyboardHeight = WindowInsets.ime.getBottom(density)
    val retryInFooter = commandState.hasFailure && keyboardHeight > 0
    val statusBarHeight = WindowInsets.statusBars.getTop(density)
    val availableHeight = with(density) { (windowHeight - keyboardHeight - statusBarHeight).toDp() }
    HandleOnlyBottomSheet(
        onDismissRequest = onDismiss,
        canDismiss = canDismiss,
        dragHandle = null,
        shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp),
        containerColor = Color(0xFFFFFCF8),
        contentColor = QuickAddInk,
        scrimColor = if (tutorialActive) TutorialScrim else Color.Black.copy(alpha = 0.48f),
        tonalElevation = 0.dp,
        contentWindowInsets = { WindowInsets(0, 0, 0, 0) },
    ) {
        val targets = rememberTutorialTargets()
        CompositionLocalProvider(LocalTutorialTargets provides targets) {
            Box(Modifier.fillMaxWidth()) {
                Column(
                    Modifier.fillMaxWidth().height(
                        availableHeight.coerceAtMost(648.dp),
                    ).then(if (keyboardHeight == 0) Modifier.navigationBarsPadding() else Modifier),
                ) {
                    SheetDismissHeader(
                        modifier = Modifier.tutorialTarget(TutorialTarget.QuickAddHeader),
                        title = tr(Res.string.quick_add_title),
                        tutorialTarget = TutorialTarget.QuickAddClose,
                    )
                    SheetFormBody(
                        horizontalPadding = 19.dp,
                        topPadding = 0.dp,
                        verticalArrangement = Arrangement.spacedBy(fieldSpacing),
                        footer = {
                            if (retryInFooter) {
                                Box(Modifier.fillMaxWidth().padding(bottom = 17.dp)) {
                                    FeatureFeedback(
                                        isLoading = false,
                                        hasFailure = true,
                                        onRetry = onSubmit,
                                        retryEnabled = canSubmit,
                                    )
                                }
                                return@SheetFormBody
                            }
                            Button(
                                onClick = onSubmit,
                                enabled = canSubmit,
                                modifier = Modifier.fillMaxWidth().tutorialSemantics().padding(
                                    start = 19.dp,
                                    end = 19.dp,
                                    bottom = 17.dp,
                                ).heightIn(min = 48.dp),
                                shape = RoundedCornerShape(9.dp),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = QuickAddOrange,
                                    disabledContainerColor = Color(0xFFFFCDB8),
                                    disabledContentColor = Color.White,
                                ),
                            ) {
                                Text(
                                    tr(Res.string.action_save),
                                    fontSize = 15.sp,
                                    lineHeight = 20.sp,
                                    fontWeight = FontWeight.SemiBold,
                                )
                            }
                        },
                    ) {
                        if (!retryInFooter) {
                            FeatureFeedback(
                                commandState.isRunning,
                                commandState.hasFailure,
                                onSubmit,
                                retryEnabled = canSubmit,
                            )
                        }
                        content()
                    }
                }
                TutorialWindowOverlay(targets, Modifier.matchParentSize())
            }
        }
    }
}

@Composable
internal fun QuickAddSegments(
    labels: List<String>,
    selectedIndex: Int,
    onSelected: (Int) -> Unit,
    modifier: Modifier = Modifier,
    outlined: Boolean = false,
    enabled: Boolean = true,
    reservedTutorialIndex: Int? = null,
) {
    Row(
        modifier.fillMaxWidth().heightIn(
            min = if (outlined) 42.dp else 41.dp,
        ).height(IntrinsicSize.Min).clip(RoundedCornerShape(if (outlined) 8.dp else 10.dp))
            .background(if (outlined) Color.Transparent else Color(0xFFF3F0EE))
            .then(
                if (outlined) {
                    Modifier.border(
                        1.dp,
                        Color(0xFFD7D6D8),
                        RoundedCornerShape(8.dp),
                    )
                } else {
                    Modifier
                },
            )
            .padding(3.dp).drawBehind {
                if (outlined) {
                    for (boundary in 1 until labels.size) {
                        if (selectedIndex != boundary - 1 && selectedIndex != boundary) {
                            val x = size.width * boundary / labels.size
                            val halfHeight = 11.dp.toPx()
                            drawLine(
                                color = Color(0xFFE2E1E3),
                                start = Offset(x, size.height / 2 - halfHeight),
                                end = Offset(x, size.height / 2 + halfHeight),
                                strokeWidth = 1.dp.toPx(),
                            )
                        }
                    }
                }
            }.selectableGroup(),
    ) {
        labels.forEachIndexed { index, label ->
            val selected = selectedIndex == index
            val target = if (index ==
                reservedTutorialIndex
            ) {
                TutorialTarget.QuickAddReserved
            } else {
                null
            }
            Box(
                Modifier.weight(1f).fillMaxHeight()
                    .then(
                        target?.let { Modifier.tutorialTarget(it).tutorialBringIntoView(it) }
                            ?: Modifier,
                    )
                    .tutorialSemantics(target)
                    .clip(RoundedCornerShape(if (outlined) 6.dp else 8.dp))
                    .background(if (selected) QuickAddOrange else Color.Transparent)
                    .selectable(
                        selected = selected,
                        enabled = enabled &&
                            tutorialAllows(
                                target,
                            ),
                        role = Role.Tab,
                        onClick = {
                            onSelected(index)
                        },
                    )
                    .padding(horizontal = 4.dp, vertical = 8.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    label,
                    fontSize = 14.sp,
                    lineHeight = 17.sp,
                    fontWeight = FontWeight.SemiBold,
                    style = TextStyle(
                        platformStyle = formPlatformTextStyle(),
                    ),
                    color = when {
                        selected -> Color.White
                        outlined -> QuickAddMuted
                        else -> QuickAddInk
                    },
                )
            }
        }
    }
}

@Composable
internal fun QuickAddField(
    value: String,
    label: String,
    onValueChange: (String) -> Unit,
    multiline: Boolean = false,
    minHeight: Dp = if (multiline) 64.dp else 42.dp,
    enabled: Boolean = true,
    keyboardType: KeyboardType = KeyboardType.Text,
) {
    BasicTextField(
        value = value,
        onValueChange = onValueChange,
        enabled = enabled && tutorialAllows(),
        keyboardOptions = KeyboardOptions(keyboardType = keyboardType),
        modifier = Modifier.fillMaxWidth().tutorialSemantics().semantics {
            contentDescription =
                label
        },
        singleLine = !multiline,
        textStyle = TextStyle(
            color = QuickAddInk,
            fontSize = 15.sp,
            lineHeight = 20.sp,
            letterSpacing = 0.sp,
            platformStyle = formPlatformTextStyle(),
        ),
        cursorBrush = SolidColor(QuickAddOrange),
        decorationBox = { inner ->
            Box(
                modifier = Modifier.tutorialSemantics().fillMaxWidth().heightIn(min = minHeight)
                    .border(1.dp, Color(0xFFD7D6D8), RoundedCornerShape(8.dp))
                    .padding(horizontal = 13.dp, vertical = 10.dp),
                contentAlignment = if (multiline) Alignment.TopStart else Alignment.CenterStart,
            ) {
                if (value.isEmpty()) {
                    Text(
                        label,
                        Modifier.clearAndSetSemantics {},
                        color = QuickAddMuted,
                        fontSize = 15.sp,
                        lineHeight = 20.sp,
                        fontWeight = FontWeight.Medium,
                        style = TextStyle(
                            platformStyle = formPlatformTextStyle(),
                        ),
                    )
                }
                inner()
            }
        },
    )
}
