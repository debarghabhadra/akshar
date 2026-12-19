package com.aksharlens.ui.onboarding

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.aksharlens.core.debug.DevLog
import com.aksharlens.data.settings.AppFont
import com.aksharlens.data.settings.LocalSettings
import com.aksharlens.ui.components.AksharScreen
import com.aksharlens.ui.components.Ollie
import com.aksharlens.ui.components.OllieMood
import com.aksharlens.ui.theme.AksharColors
import com.aksharlens.ui.theme.AksharType
import com.aksharlens.ui.theme.Shapes
import com.aksharlens.ui.theme.Spacing
import com.aksharlens.ui.theme.applyAppFont
import com.aksharlens.ui.theme.displayName
import com.aksharlens.ui.theme.family
import com.aksharlens.ui.theme.sizeScale

/** The sample on each card: letters children often mix up, and a short sentence. */
const val FONT_SAMPLE_LETTERS = "b d p q"
const val FONT_SAMPLE_LINE = "The cat sat on the mat."

/**
 * First launch, after the language: which letters are easiest to read? Each card is drawn in its
 * own font, so the child (with a grown-up) just taps the one that looks clearest. English text
 * only; Hindi stays in Noto Sans Devanagari. Changeable in Settings.
 */
@Composable
fun FontChoiceScreen(onDone: () -> Unit) {
    val context = LocalContext.current
    val settings = remember { LocalSettings.get(context) }
    fun pick(f: AppFont) {
        settings.setAppFont(f)
        applyAppFont(f)
        DevLog.i("ui", "app font $f")
        onDone()
    }
    AksharScreen {
        Column(
            Modifier.fillMaxSize(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(Spacing.StackGap, Alignment.CenterVertically),
        ) {
            Ollie(100.dp, mood = OllieMood.Curious)
            Text("Which letters are easiest to read?", style = AksharType.HeadlineLg, color = AksharColors.TextPrimary, textAlign = TextAlign.Center)
            Text("कौन-से अक्षर पढ़ने में आसान हैं?", style = AksharType.BodyHindi, color = AksharColors.TextSecondary, textAlign = TextAlign.Center)
            AppFont.entries.forEach { f -> FontCard(f, selected = false, onClick = { pick(f) }) }
            Text("A grown-up can change this later in Settings.", style = AksharType.LabelMd, color = AksharColors.TextSecondary, textAlign = TextAlign.Center)
        }
    }
}

/** One font, shown in itself: "b d p q", a short sentence, and its name. Also used in Settings. */
@Composable
fun FontCard(f: AppFont, selected: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val k = f.sizeScale()
    Column(
        modifier.fillMaxWidth().heightIn(min = 72.dp).clip(Shapes.Lg)
            .background(if (selected) AksharColors.PrimarySoft else AksharColors.Surface)
            .border(if (selected) 2.dp else 2.dp, if (selected) AksharColors.Primary else AksharColors.SurfaceBorder, Shapes.Lg)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 20.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        Text(FONT_SAMPLE_LETTERS, style = TextStyle(fontFamily = f.family(), fontWeight = FontWeight.Bold, fontSize = (26 * k).sp, lineHeight = (34 * k).sp, letterSpacing = 2.sp), color = AksharColors.TextPrimary)
        Text(FONT_SAMPLE_LINE, style = TextStyle(fontFamily = f.family(), fontWeight = FontWeight.Normal, fontSize = (16 * k).sp, lineHeight = (24 * k).sp), color = AksharColors.TextPrimary)
        Text(f.displayName(), style = AksharType.LabelMd, color = AksharColors.TextSecondary)
    }
}
