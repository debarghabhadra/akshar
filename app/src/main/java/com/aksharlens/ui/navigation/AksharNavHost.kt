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
        val settings = com.aksharlens.data.settings.LocalSettings.get(graph.app)
        val chosen = settings.appLanguage.value != null
        start = when {
            !chosen -> Routes.LANGUAGE
            settings.appFont.value == null -> Routes.FONT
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
                nav.navigate(Routes.FONT) { popUpTo(Routes.LANGUAGE) { inclusive = true } }
            })
        }
        composable(Routes.FONT) {
            com.aksharlens.ui.onboarding.FontChoiceScreen(onDone = {
                val next = if (hasChild) Routes.HOME else Routes.ONBOARDING
                nav.navigate(next) { popUpTo(Routes.FONT) { inclusive = true } }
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
                onToday = { nav.navigate(Routes.TODAY) },
                onParent = { nav.navigate(Routes.PARENT_GATE) },
                onGame = { game -> nav.navigate(game.route) },
                onStars = { nav.navigate(Routes.STARS) },
            )
        }
        composable(Routes.STARS) { com.aksharlens.ui.stars.SkyScreen(graph, onBack = back) }
        composable(Routes.LIVE_LENS) {
            // Opens the camera straight away: no practice page and no guide on the first visit.
            // The "?" still shows the tips over the camera; demo safe mode stays a grown-up setting.
            com.aksharlens.ui.guide.GuidedScreen(graph, com.aksharlens.ui.guide.GuideFeature.LIVE_LENS, floatingHelp = true, autoShow = false) {
                LiveLensScreen(graph = graph, onExit = back)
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
        composable(Routes.PARENT_GATE) {
            ParentGateScreen(onBack = back, onUnlocked = {
                nav.navigate(Routes.PARENT_PROFILE) { popUpTo(Routes.HOME) }
            })
        }
        composable(Routes.PARENT_PROFILE) {
            // No spoken guide here: grown-ups read the page themselves.
            ParentProfileScreen(
                graph,
                onBack = back,
                onTeacherView = { nav.navigate(Routes.TEACHER_CARD) },
                onSettings = { nav.navigate(Routes.PARENT_SETTINGS) },
                onProgress = { nav.navigate(Routes.PARENT_PROGRESS) },
                onWritingCheck = { nav.navigate(Routes.WRITING_PHOTO) },
                // Settings are wiped too (language and fonts), so start again from the language picker.
                onDeleted = {
                    // No child and no code any more: onboarding must run again, and the grown-up
                    // area must ask for a new code (audit2 R2-HIGH-01).
                    hasChild = false
                    com.aksharlens.ui.parent.ParentSession.lock()
                    nav.navigate(Routes.LANGUAGE) { popUpTo(nav.graph.id) { inclusive = true } }
                },
            )
        }
        composable(Routes.PARENT_SETTINGS) {
            ParentSettingsScreen(graph, onBack = back, onDeveloper = { nav.navigate(Routes.DEVELOPER) })
        }
        // Developer tools: debug builds only. Release builds have no way in from the UI, and these
        // routes also refuse to draw there, in case one is ever reached another way (R2-MED-04).
        composable(Routes.DEVELOPER) {
            DebugOnly(back) {
                DeveloperScreen(
                    graph, onBack = back,
                    onGazeTest = { nav.navigate(Routes.GAZE_TEST) },
                    onWritingCheck = { nav.navigate(Routes.WRITING_CHECK) },
                )
            }
        }
        composable(Routes.GAZE_TEST) { DebugOnly(back) { SilentReadingScreen(onBack = back, dotTest = true) } }
        composable(Routes.WRITING_CHECK) { DebugOnly(back) { com.aksharlens.ui.dev.WritingCheckScreen(onBack = back) } }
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

/** Draws [content] only in debug builds; in a release build it goes straight back instead. */
@Composable
private fun DebugOnly(back: () -> Unit, content: @Composable () -> Unit) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val debug = remember { com.aksharlens.data.settings.DataWipe.isDebugBuild(context) }
    if (debug) content() else LaunchedEffect(Unit) { back() }
}
