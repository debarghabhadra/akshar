package com.aksharlens.data

import android.app.Application
import com.aksharlens.core.contracts.ProfileRepository
import com.aksharlens.core.contracts.ScreeningContent
import com.aksharlens.core.contracts.ScreeningScorer
import com.aksharlens.core.contracts.TeacherCardEncoder
import com.aksharlens.data.db.AksharDatabase
import com.aksharlens.data.qr.PlainTextTeacherCardEncoder
import com.aksharlens.data.screening.BundledScreeningContent
import com.aksharlens.data.screening.RuleScreeningScorer

/**
 * TRACK C owns this file. Real implementations:
 *  - profileRepository() -> RoomProfileRepository (db/AksharDatabase), local only     REAL
 *  - screeningContent()  -> screening/BundledScreeningContent (Hindi + English sets)   REAL
 *  - screeningScorer()   -> screening/RuleScreeningScorer (PRD M4 rule)               REAL
 *  - teacherCardEncoder()-> qr/PlainTextTeacherCardEncoder (+ ZXing bitmap in ui)     REAL
 */
object DataModule {
    fun profileRepository(app: Application): ProfileRepository = RoomProfileRepository(AksharDatabase.create(app))
    fun screeningContent(): ScreeningContent = BundledScreeningContent()
    fun screeningScorer(): ScreeningScorer = RuleScreeningScorer()
    fun teacherCardEncoder(): TeacherCardEncoder = PlainTextTeacherCardEncoder()
}
