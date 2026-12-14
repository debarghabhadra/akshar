package com.aksharlens.ui.onboarding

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
import com.aksharlens.core.di.AppGraph
import com.aksharlens.ui.components.AksharButton
import com.aksharlens.ui.components.AksharScreen
import com.aksharlens.ui.components.OfflineBadge
import com.aksharlens.ui.components.Ollie
import com.aksharlens.ui.components.SkeletonNote
import com.aksharlens.ui.theme.AksharColors
import com.aksharlens.ui.theme.AksharType

/**
 * TODO(Track C): 3 short steps — meet Ollie, child's first name + age (parent fills),
 * how to set up the phone stand. Save with graph.profileRepository.saveChild().
 */
@Composable
fun OnboardingScreen(graph: AppGraph, onDone: () -> Unit) {
    AksharScreen {
        Column(
            Modifier.fillMaxSize(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(20.dp, Alignment.CenterVertically),
        ) {
            Ollie(size = 120.dp)
            Text("Hi! I'm Ollie.", style = AksharType.HeadlineLg, color = AksharColors.TextPrimary)
            Text(
                "Let's read your own books together, one word at a time.",
                style = AksharType.BodyMd,
                color = AksharColors.TextSecondary,
                textAlign = TextAlign.Center,
            )
            OfflineBadge("Works offline • Nothing leaves this phone")
            SkeletonNote("Track C", "Name, age and stand setup steps go here")
            AksharButton("Let's start", onClick = onDone, modifier = Modifier.fillMaxWidth())
        }
    }
}
