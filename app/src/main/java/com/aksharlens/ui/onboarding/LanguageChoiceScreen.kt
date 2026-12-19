package com.aksharlens.ui.onboarding

import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import com.aksharlens.ui.components.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.aksharlens.core.debug.DevLog
import com.aksharlens.core.di.AppGraph
import com.aksharlens.data.settings.AppLanguage
import com.aksharlens.data.settings.LocalSettings
import com.aksharlens.ui.components.AksharScreen
import com.aksharlens.ui.components.Ollie
import com.aksharlens.ui.theme.AksharColors
import com.aksharlens.ui.theme.AksharType
import com.aksharlens.ui.theme.Shapes
import com.aksharlens.ui.theme.Spacing
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

/**
 * First launch: pick English, Hindi or both. Ollie's lines, the games and the lessons follow the
 * choice, so a one-language family isn't shown two languages everywhere. Changeable in Settings.
 */
@Composable
fun LanguageChoiceScreen(graph: AppGraph, onDone: () -> Unit) {
    val context = LocalContext.current
    val settings = remember { LocalSettings.get(context) }
    val scope = rememberCoroutineScope()
    fun pick(l: AppLanguage) {
        settings.setAppLanguage(l)
        DevLog.i("ui", "app language $l")
        scope.launch {
            graph.profileRepository.observeChild().first()?.let { graph.profileRepository.saveChild(it.copy(languages = l.langs)) }
            onDone()
        }
    }
    AksharScreen {
        Column(
            Modifier.fillMaxSize(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(Spacing.StackGap, Alignment.CenterVertically),
        ) {
            Ollie(110.dp)
            Text("Which language?", style = AksharType.HeadlineLg, color = AksharColors.TextPrimary)
            Text("किस भाषा में पढ़ें?", style = AksharType.BodyHindi, color = AksharColors.TextSecondary)
            LanguageCard("English", null, { pick(AppLanguage.ENGLISH) })
            LanguageCard("हिंदी", "Hindi", { pick(AppLanguage.HINDI) }, hindi = true)
            LanguageCard("Both", "दोनों • Hindi and English", { pick(AppLanguage.BOTH) })
            Text("A grown-up can change this later in Settings.", style = AksharType.LabelMd, color = AksharColors.TextSecondary, textAlign = TextAlign.Center)
        }
    }
}

@Composable
private fun LanguageCard(title: String, subtitle: String?, onClick: () -> Unit, hindi: Boolean = false) {
    Column(
        Modifier.fillMaxWidth().heightIn(min = 72.dp).clip(Shapes.Lg)
            .border(2.dp, AksharColors.SurfaceBorder, Shapes.Lg)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 20.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        Text(title, style = if (hindi) AksharType.DisplayReading.copy(fontSize = AksharType.HeadlineLg.fontSize) else AksharType.HeadlineLg, color = AksharColors.TextPrimary)
        if (subtitle != null) Text(subtitle, style = AksharType.BodyHindi, color = AksharColors.TextSecondary)
    }
}
