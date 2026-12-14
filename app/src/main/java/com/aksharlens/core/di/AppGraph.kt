package com.aksharlens.core.di

import android.app.Application
import com.aksharlens.core.contracts.Clock
import com.aksharlens.core.contracts.ProfileRepository
import com.aksharlens.core.contracts.ReadAloudChecker
import com.aksharlens.core.contracts.ScreeningContent
import com.aksharlens.core.contracts.ScreeningScorer
import com.aksharlens.core.contracts.Speaker
import com.aksharlens.core.contracts.TeacherCardEncoder
import com.aksharlens.core.contracts.WordDecoder
import com.aksharlens.data.DataModule
import com.aksharlens.language.LanguageModule
import kotlinx.coroutines.flow.MutableStateFlow

/**
 * Manual DI, owned by the integrator. Each track swaps fakes for real code ONLY inside its own
 * module object (LensModule / LanguageModule / DataModule + ScreeningModule), never here.
 */
class AppGraph(val app: Application) {
    val clock: Clock = Clock.SYSTEM

    /** Demo safe mode: Live Lens replays a recorded page + finger path instead of the camera. */
    val demoSafeMode = MutableStateFlow(false)

    val wordDecoder: WordDecoder by lazy { LanguageModule.wordDecoder() }
    val speaker: Speaker by lazy { LanguageModule.speaker(app) }
    val readAloudChecker: ReadAloudChecker by lazy { LanguageModule.readAloudChecker(app) }

    val profileRepository: ProfileRepository by lazy { DataModule.profileRepository(app) }
    val screeningContent: ScreeningContent by lazy { DataModule.screeningContent() }
    val screeningScorer: ScreeningScorer by lazy { DataModule.screeningScorer() }
    val teacherCardEncoder: TeacherCardEncoder by lazy { DataModule.teacherCardEncoder() }
}
