package com.aksharlens.ui.teacher

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import com.aksharlens.core.di.AppGraph
import com.aksharlens.ui.components.AksharCard
import com.aksharlens.ui.components.AksharScreen
import com.aksharlens.ui.components.PillBadge
import com.aksharlens.ui.components.TopBar
import com.aksharlens.ui.theme.AksharColors
import com.aksharlens.ui.theme.AksharType
import com.aksharlens.ui.theme.Spacing

/** Stitch "teacher_view_support_card". TODO(Track C): full layout + big QR + "Save to Phone". */
@Composable
fun TeacherCardScreen(graph: AppGraph, onBack: () -> Unit) {
    val profile by remember { graph.profileRepository.observeProfile() }.collectAsState(initial = null)
    val text = profile?.let { graph.teacherCardEncoder.encode(graph.teacherCardEncoder.toCard(it)) } ?: ""
    AksharScreen {
        Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(Spacing.StackGap)) {
            TopBar("Classroom Support Card", onBack)
            PillBadge(com.aksharlens.ui.copy.ParentCopy.NON_DIAGNOSTIC_BADGE)
            AksharCard(Modifier.fillMaxWidth()) {
                Text(text, style = AksharType.BodyMd, color = AksharColors.TextPrimary)
            }
        }
    }
}
