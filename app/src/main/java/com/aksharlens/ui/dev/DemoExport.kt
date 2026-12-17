package com.aksharlens.ui.dev

import android.content.ContentValues
import android.content.Context
import android.os.Build
import android.provider.MediaStore
import com.aksharlens.core.debug.DevLog
import com.aksharlens.lens.demo.DemoFiles
import java.io.File

/**
 * Plan task 39: copies the demo page recorded on this phone (Live Lens, hold Ollie 2 s) to
 * Downloads/Akshar-demo, so a grown-up can send the three files to the team and they can be
 * bundled in assets/demo/ (a reinstall then keeps the demo page). Local copy only, nothing is sent.
 * The recording is a textbook page and a finger path, no child data.
 */
object DemoExport {
    /** Number of files saved, or null when there is no recording or the phone is too old (Android 9 or below). */
    fun toDownloads(context: Context): Int? {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) return null
        val dir = DemoFiles.recordingDir(context)
        val files = listOf(DemoFiles.PAGE, DemoFiles.PATH, DemoFiles.PHOTO).map { File(dir, it) }.filter { it.exists() }
        if (files.none { it.name == DemoFiles.PAGE }) return null
        val resolver = context.contentResolver
        var saved = 0
        for (f in files) {
            val values = ContentValues().apply {
                put(MediaStore.Downloads.DISPLAY_NAME, f.name)
                put(MediaStore.Downloads.MIME_TYPE, if (f.name.endsWith(".jpg")) "image/jpeg" else "application/json")
                put(MediaStore.Downloads.RELATIVE_PATH, "Download/Akshar-demo")
            }
            val uri = resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values) ?: continue
            runCatching {
                resolver.openOutputStream(uri)?.use { out -> f.inputStream().use { it.copyTo(out) } }
                saved++
            }.onFailure { DevLog.e("ui", "demo export: could not copy ${f.name}", it) }
        }
        DevLog.i("ui", "demo page exported: $saved files to Download/Akshar-demo")
        return saved
    }
}
