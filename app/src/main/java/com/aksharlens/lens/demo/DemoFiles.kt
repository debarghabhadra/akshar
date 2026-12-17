package com.aksharlens.lens.demo

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import com.aksharlens.core.contracts.FingerTip
import com.aksharlens.core.contracts.PageText
import com.aksharlens.core.debug.DevLog
import com.aksharlens.core.fakes.DemoPage
import java.io.File

/** A demo page: photo (optional), its text, and a finger path. */
class DemoContent(
    val photo: Bitmap?,
    val page: PageText,
    val path: List<Pair<Long, FingerTip?>>,
    val source: String,
)

/**
 * Where demo safe mode gets its page, in order:
 *  1. a recording made on this phone (app files/demo/),
 *  2. files shipped in the APK (assets/demo/),
 *  3. the built-in [DemoPage] (no photo; the screen draws the words on paper).
 */
object DemoFiles {
    private const val TAG = "lens"
    const val DIR = "demo"
    const val PHOTO = "page.jpg"
    const val PAGE = "page_text.json"
    const val PATH = "finger_path.json"

    fun recordingDir(context: Context) = File(context.filesDir, DIR)

    fun load(context: Context): DemoContent =
        fromRecording(context) ?: fromAssets(context) ?: DemoContent(null, DemoPage.page, DemoPage.fingerPath, "built-in")

    fun save(context: Context, photo: Bitmap?, page: PageText, path: List<Pair<Long, FingerTip?>>) =
        saveTo(recordingDir(context), photo, page, path)

    /**
     * Writes one recording into [dir]. A recording without a photo removes the previous
     * recording's photo, so an old page is never replayed under the new page's words.
     */
    fun saveTo(dir: File, photo: Bitmap?, page: PageText, path: List<Pair<Long, FingerTip?>>) {
        dir.mkdirs()
        if (photo != null) File(dir, PHOTO).outputStream().use { photo.compress(Bitmap.CompressFormat.JPEG, 85, it) }
        else File(dir, PHOTO).delete()
        File(dir, PAGE).writeText(DemoJson.pageToJson(page))
        File(dir, PATH).writeText(DemoJson.pathToJson(path))
        DevLog.i(TAG, "demo recording saved: ${page.words.size} words, ${path.size} finger samples, photo=${photo != null}")
    }

    private fun fromRecording(context: Context): DemoContent? = try {
        val dir = recordingDir(context)
        val pageFile = File(dir, PAGE)
        val pathFile = File(dir, PATH)
        if (!pageFile.exists() || !pathFile.exists()) {
            null
        } else {
            val photoFile = File(dir, PHOTO)
            val photo = if (photoFile.exists()) BitmapFactory.decodeFile(photoFile.path) else null
            DemoContent(photo, DemoJson.pageFromJson(pageFile.readText()), DemoJson.pathFromJson(pathFile.readText()), "recorded on this phone")
        }
    } catch (e: Exception) {
        DevLog.e(TAG, "demo recording unreadable; falling back", e)
        null
    }

    private fun fromAssets(context: Context): DemoContent? = try {
        val assets = context.assets
        val names = assets.list(DIR)?.toSet().orEmpty()
        if (PAGE !in names || PATH !in names) {
            null
        } else {
            val page = assets.open("$DIR/$PAGE").bufferedReader().use { DemoJson.pageFromJson(it.readText()) }
            val path = assets.open("$DIR/$PATH").bufferedReader().use { DemoJson.pathFromJson(it.readText()) }
            val photo = if (PHOTO in names) assets.open("$DIR/$PHOTO").use { BitmapFactory.decodeStream(it) } else null
            DemoContent(photo, page, path, "assets")
        }
    } catch (e: Exception) {
        DevLog.e(TAG, "demo assets unreadable; using built-in page", e)
        null
    }
}
