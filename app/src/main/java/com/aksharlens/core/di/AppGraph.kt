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
    private val speakerLazy = lazy { LanguageModule.speaker(app) }
    private val readAloudLazy = lazy { LanguageModule.readAloudChecker(app) }
    val speaker: Speaker by speakerLazy
    val readAloudChecker: ReadAloudChecker by readAloudLazy

    /**
     * Frees the big native models when Android says the app should give memory back
     * (ComponentCallbacks2.onTrimMemory). Models that were never loaded are not created here.
     * [background]: the app is no longer visible, so the voices can go too.
     */
    fun trimMemory(background: Boolean) {
        if (readAloudLazy.isInitialized()) readAloudLazy.value.release()
        if (background && speakerLazy.isInitialized()) speakerLazy.value.releaseModels()
    }

    val profileRepository: ProfileRepository by lazy { DataModule.profileRepository(app) }
    val screeningContent: ScreeningContent by lazy { DataModule.screeningContent() }
    val screeningScorer: ScreeningScorer by lazy { DataModule.screeningScorer() }
    val teacherCardEncoder: TeacherCardEncoder by lazy { DataModule.teacherCardEncoder() }
}
