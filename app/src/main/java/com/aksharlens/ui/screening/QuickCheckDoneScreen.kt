package com.aksharlens.ui.screening

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.aksharlens.ui.components.AksharButton
import com.aksharlens.ui.components.AksharScreen
import com.aksharlens.ui.components.Ollie
import com.aksharlens.ui.theme.AksharColors
import com.aksharlens.ui.theme.AksharType

/** Child sees only a celebration. The flag is shown to parents in the profile, never here. */
@Composable
fun QuickCheckDoneScreen(onHome: () -> Unit) {
    AksharScreen {
        Column(
            Modifier.fillMaxSize(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(20.dp, Alignment.CenterVertically),
        ) {
            Ollie(size = 120.dp)
            Text("You did it!", style = AksharType.HeadlineLg, color = AksharColors.TextPrimary)
            Text(
                "Thank you for playing the sound game with me.",
                style = AksharType.BodyMd,
                color = AksharColors.TextSecondary,
                textAlign = TextAlign.Center,
            )
            AksharButton("Back home", onClick = onHome, modifier = Modifier.fillMaxWidth())
        }
    }
}
