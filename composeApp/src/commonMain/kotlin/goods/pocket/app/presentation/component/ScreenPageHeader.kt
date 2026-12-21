package goods.pocket.app.presentation.component

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import goods.pocket.app.presentation.designsystem.GoodsPocketVisualTokens
import goodspocket.composeapp.generated.resources.Res
import goodspocket.composeapp.generated.resources.ic_back
import org.jetbrains.compose.resources.painterResource

@Composable
internal fun ScreenPageHeader(
    title: String,
    modifier: Modifier = Modifier,
    backLabel: String? = null,
    onBack: (() -> Unit)? = null,
) {
    Box(modifier.fillMaxWidth().heightIn(min = 56.dp).padding(horizontal = 4.dp)) {
        Text(
            text = title,
            modifier = Modifier.align(Alignment.Center).fillMaxWidth()
                .padding(horizontal = 48.dp).semantics { heading() },
            color = Color(GoodsPocketVisualTokens.INK),
            fontSize = 18.sp,
            lineHeight = 22.sp,
            letterSpacing = 0.sp,
            fontWeight = FontWeight.Bold,
            textAlign = TextAlign.Center,
        )
        if (onBack != null) {
            IconButton(
                onClick = onBack,
                modifier = Modifier.align(Alignment.CenterStart).size(48.dp).testTag("page_back"),
            ) {
                Icon(
                    painterResource(Res.drawable.ic_back),
                    contentDescription = backLabel,
                    modifier = Modifier.size(20.dp),
                    tint = Color(GoodsPocketVisualTokens.INK),
                )
            }
        }
    }
}
