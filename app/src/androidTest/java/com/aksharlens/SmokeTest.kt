package com.aksharlens

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4

import com.aksharlens.core.contracts.ChildProfile
import com.aksharlens.core.contracts.Lang
import com.aksharlens.core.contracts.ScreeningResult
import com.aksharlens.core.contracts.SupportFlag
import com.aksharlens.data.RoomProfileRepository
import com.aksharlens.data.db.AksharDatabase
import com.aksharlens.data.settings.AppLanguage
import com.aksharlens.data.settings.DataWipe
import com.aksharlens.data.settings.LocalSettings
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

/**
 * On-device smoke tests (CI emulator job): the app starts, the local database reads and writes,
 * the language choice survives, and Delete all data leaves nothing of the child behind.
 */
@RunWith(AndroidJUnit4::class)
class SmokeTest {
    private val context: Context get() = ApplicationProvider.getApplicationContext()

    @Test
    fun appStartsWithoutCrashing() {
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            scenario.onActivity { assertTrue(!it.isFinishing) }
        }
    }

    @Test
    fun databaseSavesReadsAndDeletes() = runBlocking {
        val db = Room.inMemoryDatabaseBuilder(context, AksharDatabase::class.java).build()
        try {
            val repo = RoomProfileRepository(db)
            repo.saveChild(ChildProfile(firstName = "Asha", age = 7, classLabel = "2"))
            assertEquals("Asha", repo.observeChild().first()?.firstName)

            val result = ScreeningResult(
                takenAtMs = 1_000L, lang = Lang.HINDI, rounds = emptyList(),
                flag = SupportFlag.ON_TRACK, supportAreas = emptyList(), strengths = emptyList(),
            )
            repo.saveScreening(result)
            assertEquals(1_000L, repo.observeLatestScreening().first()?.takenAtMs)
            repo.deleteScreeningsTakenAt(1_000L)
            assertNull(repo.observeLatestScreening().first())

            repo.deleteAll()
            assertNull(repo.observeChild().first())
        } finally {
            db.close()
        }
    }

    @Test
    fun hindiChoiceIsSavedToDisk() {
        LocalSettings.get(context).setAppLanguage(AppLanguage.HINDI)
        val saved = context.getSharedPreferences("akshar_settings", Context.MODE_PRIVATE).getString("app_language", null)
        assertEquals("HINDI", saved)
    }

    @Test
    fun deleteAllDataClearsSettingsFilesAndChild() = runBlocking {
        val app = context.applicationContext as AksharApp
        LocalSettings.get(app).setAppLanguage(AppLanguage.HINDI)
        app.graph.profileRepository.saveChild(ChildProfile(firstName = "Asha", age = 7))
        val note = File(app.filesDir, "smoke-note.txt").apply { writeText("child data") }

        DataWipe.everything(app, app.graph)

        assertNull(app.graph.profileRepository.observeChild().first())
        assertTrue("files left in filesDir", !note.exists())
        val prefs = app.getSharedPreferences("akshar_settings", Context.MODE_PRIVATE)
        assertNull(prefs.getString("app_language", null))
    }

    @Test
    fun hindiAppStartsAndSurvivesRecreate() {
        LocalSettings.get(context).setAppLanguage(AppLanguage.HINDI)
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            scenario.recreate() // rotation, dark mode or a system language change
            scenario.onActivity { assertTrue(!it.isFinishing) }
        }
        LocalSettings.get(context).setAppLanguage(AppLanguage.BOTH)
    }

    @Test
    fun deleteAllDataLocksParentAreaAndEmptiesTheDatabaseFile() = runBlocking {
        val app = context.applicationContext as AksharApp
        app.graph.profileRepository.saveChild(ChildProfile(firstName = "Asha", age = 7))
        com.aksharlens.ui.parent.ParentSession.open()

        DataWipe.everything(app, app.graph)

        assertTrue("parent area still open", !com.aksharlens.ui.parent.ParentSession.isOpen)
        // Read the on-disk database with a fresh connection, not the app's cached one.
        val fresh = Room.databaseBuilder(app, AksharDatabase::class.java, "akshar.db").build()
        try {
            assertNull(RoomProfileRepository(fresh).observeChild().first())
        } finally {
            fresh.close()
        }
    }
}
