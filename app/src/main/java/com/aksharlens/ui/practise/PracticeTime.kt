package com.aksharlens.ui.practise

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.ui.platform.LocalContext
import com.aksharlens.data.progress.SkillMemory

/** Adds the time spent on this screen to today's practice (for the parent's weekly view). */
@Composable
fun CountPracticeTime() {
    val context = LocalContext.current
    DisposableEffect(Unit) {
        val start = System.currentTimeMillis()
        onDispose { SkillMemory.get(context).addPractice(System.currentTimeMillis() - start) }
    }
}
