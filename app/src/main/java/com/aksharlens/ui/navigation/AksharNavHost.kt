package com.aksharlens.ui.navigation

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import com.aksharlens.core.debug.DevLog
import com.aksharlens.ui.theme.AksharColors
import kotlinx.coroutines.flow.first
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import com.aksharlens.core.di.AppGraph
import com.aksharlens.lens.ui.LiveLensScreen
import com.aksharlens.ui.dev.DeveloperScreen
import com.aksharlens.ui.home.HomeScreen
import com.aksharlens.ui.settings.ParentSettingsScreen
import com.aksharlens.ui.onboarding.OnboardingScreen
import com.aksharlens.ui.parent.ParentGateScreen
import com.aksharlens.ui.practise.trace.LetterTraceScreen
import com.aksharlens.ui.pitch.MyStoryScreen
import com.aksharlens.ui.pitch.PractiseHubScreen
import com.aksharlens.ui.practise.silent.SilentReadingScreen
import com.aksharlens.ui.profile.ParentProfileScreen
import com.aksharlens.ui.screening.QuickCheckDoneScreen
import com.aksharlens.ui.screening.QuickCheckScreen
import com.aksharlens.ui.teach.TeachOllieScreen
import com.aksharlens.ui.teacher.TeacherCardScreen

@Composable
fun AksharNavHost(graph: AppGraph) {
    // Decide the first screen once: onboarding only when no child is saved on this phone.
    var start by remember { mutableStateOf<String?>(null) }
    var hasChild by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        val child = graph.profileRepository.observeChild().first()
        hasChild = child != null
        val chosen = com.aksharlens.data.settings.LocalSettings.get(graph.app).appLanguage.value != null
        start = when {
            !chosen -> Routes.LANGUAGE
            child == null -> Routes.ONBOARDING
            else -> Routes.HOME
        }
        DevLog.i("ui", "start at $start")
    }
    val startDestination = start
    if (startDestination == null) {
        Box(Modifier.fillMaxSize().background(AksharColors.Background)) // cream, never a white flash
        return
    }

    val nav = rememberNavController()
    val back: () -> Unit = { nav.popBackStack() }

    NavHost(navController = nav, startDestination = startDestination) {
        composable(Routes.LANGUAGE) {
            com.aksharlens.ui.onboarding.LanguageChoiceScreen(graph, onDone = {
                val next = if (hasChild) Routes.HOME else Routes.ONBOARDING
                nav.navigate(next) { popUpTo(Routes.LANGUAGE) { inclusive = true } }
            })
        }
        composable(Routes.ONBOARDING) {
            OnboardingScreen(graph, onDone = {
                nav.navigate(Routes.HOME) { popUpTo(Routes.ONBOARDING) { inclusive = true } }
            })
        }
        composable(Routes.HOME) {
            HomeScreen(
                graph = graph,
                onOpenLens = { nav.navigate(Routes.LIVE_LENS) },
                onQuickCheck = { nav.navigate(Routes.QUICK_CHECK) },
                onPractise = { nav.navigate(Routes.PRACTISE) },
                onParent = { nav.navigate(Routes.PARENT_GATE) },
                onToday = { nav.navigate(Routes.TODAY) },
            )
        }
        composable(Routes.LIVE_LENS) {
            // The first-time guide runs on the demo page, so the child can practise pointing,
            // then switches back to whatever was on before (plan task 36).
            var demoBefore by remember { mutableStateOf<Boolean?>(null) }
            com.aksharlens.ui.guide.GuidedScreen(graph, com.aksharlens.ui.guide.GuideFeature.LIVE_LENS, floatingHelp = true, onGuideShown = { shown ->
                if (shown) {
                    if (demoBefore == null) demoBefore = graph.demoSafeMode.value
                    graph.demoSafeMode.value = true
                } else {
                    demoBefore?.let { graph.demoSafeMode.value = it }
                    demoBefore = null
                }
            }) { LiveLensScreen(graph = graph, onExit = back) }
            androidx.compose.runtime.DisposableEffect(Unit) {
                onDispose { demoBefore?.let { graph.demoSafeMode.value = it } }
            }
        }
        composable(Routes.QUICK_CHECK) {
            com.aksharlens.ui.guide.GuidedScreen(graph, com.aksharlens.ui.guide.GuideFeature.QUICK_CHECK) {
                QuickCheckScreen(graph, onBack = back, onFinished = {
                    nav.navigate(Routes.QUICK_CHECK_DONE) { popUpTo(Routes.HOME) }
                })
            }
        }
        composable(Routes.QUICK_CHECK_DONE) {
            QuickCheckDoneScreen(onHome = back, onGrownUps = { nav.navigate(Routes.PARENT_GATE) })
        }
        composable(Routes.PRACTISE) {
            PractiseHubScreen(
                onBack = back,
                onLetterTrace = { nav.navigate(Routes.LETTER_TRACE) },
                onMyStory = { nav.navigate(Routes.MY_STORY) },
                onTeachOllie = { nav.navigate(Routes.TEACH_OLLIE) },
                onSilentReading = { nav.navigate(Routes.SILENT_READING) },
                onToday = { nav.navigate(Routes.TODAY) },
                onWriteHear = { nav.navigate(Routes.WRITE_HEAR) },
                onWritingPhoto = { nav.navigate(Routes.WRITING_PHOTO) },
            )
        }
        composable(Routes.PARENT_GATE) {
            ParentGateScreen(onBack = back, onUnlocked = {
                nav.navigate(Routes.PARENT_PROFILE) { popUpTo(Routes.HOME) }
            })
        }
        composable(Routes.PARENT_PROFILE) {
            com.aksharlens.ui.guide.GuidedScreen(graph, com.aksharlens.ui.guide.GuideFeature.PARENT) { ParentProfileScreen(
                graph,
                onBack = back,
                onTeacherView = { nav.navigate(Routes.TEACHER_CARD) },
                onSettings = { nav.navigate(Routes.PARENT_SETTINGS) },
                onProgress = { nav.navigate(Routes.PARENT_PROGRESS) },
                onWritingCheck = { nav.navigate(Routes.WRITING_PHOTO) },
                onDeleted = { nav.navigate(Routes.ONBOARDING) { popUpTo(nav.graph.id) { inclusive = true } } },
            ) }
        }
        composable(Routes.PARENT_SETTINGS) {
            ParentSettingsScreen(graph, onBack = back, onDeveloper = { nav.navigate(Routes.DEVELOPER) })
        }
        composable(Routes.DEVELOPER) { DeveloperScreen(graph, onBack = back) }
        composable(Routes.TEACHER_CARD) { TeacherCardScreen(graph, onBack = back) }
        composable(Routes.TEACH_OLLIE) { com.aksharlens.ui.guide.GuidedScreen(graph, com.aksharlens.ui.guide.GuideFeature.TEACH_OLLIE) { TeachOllieScreen(graph, onBack = back) } }
        composable(Routes.LETTER_TRACE) { com.aksharlens.ui.guide.GuidedScreen(graph, com.aksharlens.ui.guide.GuideFeature.LETTER_TRACE) { LetterTraceScreen(graph, onBack = back) } }
        composable(Routes.MY_STORY) { MyStoryScreen(onBack = back) }
        composable(Routes.SILENT_READING) { com.aksharlens.ui.guide.GuidedScreen(graph, com.aksharlens.ui.guide.GuideFeature.SILENT_READING) { SilentReadingScreen(onBack = back) } }
        composable(Routes.PARENT_PROGRESS) { com.aksharlens.ui.profile.ParentProgressScreen(graph, onBack = back) }
        composable(Routes.WRITE_HEAR) { com.aksharlens.ui.guide.GuidedScreen(graph, com.aksharlens.ui.guide.GuideFeature.WRITE_HEAR) { com.aksharlens.ui.practise.write.WriteWhatYouHearScreen(graph, onBack = back) } }
        composable(Routes.WRITING_PHOTO) { com.aksharlens.ui.guide.GuidedScreen(graph, com.aksharlens.ui.guide.GuideFeature.WRITING_PHOTO) { com.aksharlens.ui.practise.write.WritingPhotoScreen(graph, onBack = back) } }
        composable(Routes.TODAY) { com.aksharlens.ui.guide.GuidedScreen(graph, com.aksharlens.ui.guide.GuideFeature.TODAY) { com.aksharlens.ui.practise.lesson.TodayLessonScreen(graph, onBack = back) } }
    }
}
