package com.aksharlens.data.settings

import android.content.Context
import android.content.pm.ApplicationInfo
import android.os.Build
import android.provider.MediaStore
import androidx.core.content.edit
import com.aksharlens.core.debug.DevLog
import com.aksharlens.core.di.AppGraph
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

/**
 * "Delete all data" (parent area). Removes everything the app ever kept about the child on this
 * phone, so the promise on the screen and in the README is literally true:
 *
 * - the Room database (child, Quick Check results, reading events),
 * - every SharedPreferences file the app owns (settings, grown-up code, guides, night sky,
 *   Silent Reading history, crash note, code lockout),
 * - every file in the app's private files folder (skills, handwriting templates, last writing
 *   page, demo page photo/text/finger path, collected letter samples), except the speech model
 *   copy in files/vosk, which is unpacked from the APK and holds no child data,
 * - the cache folder,
 * - the copies the app itself saved to shared storage (Download/Akshar-*, Pictures/Akshar),
 * - in-memory state (recent page, gaze trace, log lines).
 *
 * The in-memory singletons are reset through their own clear() so the running app matches the
 * empty disk straight away.
 */
object DataWipe {
    /** Files in filesDir that are unpacked models, not user data. */
    private val KEEP_FILES = setOf("vosk")

    suspend fun everything(context: Context, graph: AppGraph) {
        val app = context.applicationContext
        graph.profileRepository.deleteAll()
        // Singletons first, so nothing writes old values back after the files are gone.
        LocalSettings.get(app).clear()
        GuideStore.get(app).clear()
        com.aksharlens.data.progress.SkillMemory.get(app).clear()
        com.aksharlens.data.progress.SkyStore.get(app).clear()
        com.aksharlens.ui.practise.write.WritingModels.clear(app)
        com.aksharlens.data.handwriting.WritingPageStore.get(app).delete()
        com.aksharlens.data.progress.RecentPage.clear()
        com.aksharlens.ui.practise.silent.GazeTraceStore.last = null
        graph.demoSafeMode.value = false
        withContext(Dispatchers.IO) {
            clearAllPrefs(app)
            val left = (app.filesDir.listFiles()?.filter { it.name !in KEEP_FILES }.orEmpty() + app.cacheDir.listFiles().orEmpty())
                .filterNot { it.deleteRecursively() }
            // Nothing is silently skipped: anything that could not be removed is named in the log.
            if (left.isNotEmpty()) DevLog.w("data", "delete all: could not remove ${left.joinToString { it.name }}")
            deleteSharedCopies(app)
        }
        DevLog.clear()
    }

    /** Empties every SharedPreferences file of the app (also ones added later). */
    private fun clearAllPrefs(app: Context) {
        val dir = File(app.applicationInfo.dataDir, "shared_prefs")
        dir.listFiles()?.filter { it.name.endsWith(".xml") }?.forEach { f ->
            val name = f.name.removeSuffix(".xml")
            runCatching { app.getSharedPreferences(name, Context.MODE_PRIVATE).edit(commit = true) { clear() } }
        }
    }

    /**
     * Removes the files this app saved to shared storage: teacher card pictures and Developer
     * mode exports. On Android 10+ an app sees and may delete only its own MediaStore entries, so
     * a parent's other files are never touched.
     */
    fun deleteSharedCopies(app: Context): Int {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) return 0
        val r = app.contentResolver
        var n = 0
        val path = MediaStore.MediaColumns.RELATIVE_PATH
        n += runCatching { r.delete(MediaStore.Downloads.EXTERNAL_CONTENT_URI, "$path LIKE ?", arrayOf("Download/Akshar-%")) }.getOrDefault(0)
        n += runCatching { r.delete(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, "$path LIKE ?", arrayOf("Pictures/Akshar%")) }.getOrDefault(0)
        DevLog.i("data", "deleted $n shared copies")
        return n
    }

    /** Debug builds only: the hidden Developer mode and its demo tools are not in release builds. */
    fun isDebugBuild(context: Context): Boolean =
        (context.applicationInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE) != 0
}
