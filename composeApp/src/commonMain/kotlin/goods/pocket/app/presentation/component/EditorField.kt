package goods.pocket.app.presentation.component

import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

private val EditorInk = Color(0xFF202838)
private val EditorMuted = Color(0xFF8A8F9B)
private val EditorOrange = Color(0xFFFF7445)
private val EditorOutline = Color(0xFFD7D6D8)

@Composable
internal fun EditorLabel(label: String) {
    Text(
        label,
        modifier = Modifier.heightIn(min = 16.dp).clearAndSetSemantics {
        },
        color = EditorMuted,
        fontSize = 12.sp,
        lineHeight = 15.sp,
        fontWeight = FontWeight.Medium,
    )
}

@Composable
internal fun EditorField(
    value: String,
    label: String,
    onValueChange: (String) -> Unit,
    multiline: Boolean = false,
    outlineColor: Color = EditorOutline,
    inputFontSize: TextUnit = 14.sp,
    enabled: Boolean = true,
    keyboardType: KeyboardType = KeyboardType.Text,
) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        EditorLabel(label)
        BasicTextField(
            value = value,
            onValueChange = onValueChange,
            enabled = enabled,
            keyboardOptions = KeyboardOptions(keyboardType = keyboardType),
            modifier = Modifier.fillMaxWidth().semantics { contentDescription = label },
            singleLine = !multiline,
            textStyle = TextStyle(
                color = EditorInk,
                fontSize = inputFontSize,
                lineHeight = 18.sp,
                letterSpacing = 0.sp,
                fontWeight = FontWeight.Medium,
                platformStyle = formPlatformTextStyle(),
            ),
            cursorBrush = SolidColor(EditorOrange),
            decorationBox = { inner ->
                Box(
                    modifier = Modifier.fillMaxWidth().heightIn(
                        min = if (multiline) 64.dp else 42.dp,
                    ).border(1.dp, outlineColor, RoundedCornerShape(8.dp))
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    contentAlignment = if (multiline) Alignment.TopStart else Alignment.CenterStart,
                ) {
                    if (value.isEmpty()) {
                        Text(
                            label,
                            Modifier.clearAndSetSemantics {
                            },
                            color = EditorMuted.copy(alpha = 0.7f),
                            fontSize = inputFontSize,
                            lineHeight = 18.sp,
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
}
