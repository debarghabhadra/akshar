package com.aksharlens.data

import android.app.Application
import com.aksharlens.core.contracts.ProfileRepository
import com.aksharlens.core.contracts.ScreeningContent
import com.aksharlens.core.contracts.ScreeningScorer
import com.aksharlens.core.contracts.TeacherCardEncoder
import com.aksharlens.core.fakes.FakeScreeningContent
import com.aksharlens.core.fakes.FakeScreeningScorer
import com.aksharlens.core.fakes.InMemoryProfileRepository
import com.aksharlens.core.fakes.SimpleTeacherCardEncoder

/**
 * TRACK C owns this file. Swap each fake for the real implementation here, and nowhere else.
 *  - profileRepository() -> data/RoomProfileRepository (db/AksharDatabase)
 *  - screeningContent()  -> data/screening/BundledScreeningContent (Hindi + English sets)
 *  - screeningScorer()   -> keep the PRD rule; move to data/screening/RuleScreeningScorer
 *  - teacherCardEncoder()-> data/qr/PlainTextTeacherCardEncoder (+ ZXing bitmap in ui/profile)
 */
object DataModule {
    @Suppress("UNUSED_PARAMETER")
    fun profileRepository(app: Application): ProfileRepository = InMemoryProfileRepository()
    fun screeningContent(): ScreeningContent = FakeScreeningContent()
    fun screeningScorer(): ScreeningScorer = FakeScreeningScorer()
    fun teacherCardEncoder(): TeacherCardEncoder = SimpleTeacherCardEncoder()
}
