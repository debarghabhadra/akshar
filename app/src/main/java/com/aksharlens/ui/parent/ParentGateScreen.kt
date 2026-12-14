package com.aksharlens.ui.parent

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
import com.aksharlens.ui.components.ButtonStyle
import com.aksharlens.ui.components.SkeletonNote
import com.aksharlens.ui.components.TopBar
import com.aksharlens.ui.theme.AksharColors
import com.aksharlens.ui.theme.AksharType

/** TODO(Track C): simple grown-up check (e.g. "What is 7 + 5?" with 3 big number buttons). */
@Composable
fun ParentGateScreen(onBack: () -> Unit, onUnlocked: () -> Unit) {
    AksharScreen {
        Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(24.dp)) {
            TopBar("For grown-ups", onBack)
            Text(
                "This area is for parents and teachers.",
                style = AksharType.BodyMd,
                color = AksharColors.TextSecondary,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth(),
            )
            SkeletonNote("Track C", "Parent gate puzzle goes here")
            AksharButton("Continue", onClick = onUnlocked, style = ButtonStyle.Teal, modifier = Modifier.fillMaxWidth())
        }
    }
}
