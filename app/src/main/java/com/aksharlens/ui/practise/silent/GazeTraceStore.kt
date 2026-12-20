package com.aksharlens.ui.practise.silent

import android.content.ClipData
import android.content.ClipboardManager
import android.content.ContentValues
import android.content.Context
import android.os.Build
import android.provider.MediaStore
import com.aksharlens.core.debug.DevLog
import com.aksharlens.lens.gaze.GazeTrace

/**
 * The last Silent Reading run's gaze trace (numbers only, no pictures, no names), kept in memory
 * so a grown-up can copy it or save it from Developer mode for the team to replay and score.
 * Nothing is written anywhere unless they press save.
 */
object GazeTraceStore {
    @Volatile var last: GazeTrace? = null

    fun copy(context: Context): Boolean {
        val t = last ?: return false
        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        com.aksharlens.core.debug.SensitiveClip.set(cm, "Akshar gaze trace", t.encode())
        return true
    }

    /** Saves the trace as a text file in Download/Akshar-gaze. Returns a short note for the button. */
    fun saveToDownloads(context: Context): String {
        val t = last ?: return "No trace yet"
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) return "Needs Android 10: use Copy"
        return runCatching {
            val name = "gaze-${System.currentTimeMillis() / 1000}.txt"
            val values = ContentValues().apply {
                put(MediaStore.Downloads.DISPLAY_NAME, name)
                put(MediaStore.Downloads.MIME_TYPE, "text/plain")
                put(MediaStore.Downloads.RELATIVE_PATH, "Download/Akshar-gaze")
            }
            val resolver = context.contentResolver
            val uri = resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values) ?: return "Could not save"
            resolver.openOutputStream(uri)?.use { it.write(t.encode().toByteArray()) }
            DevLog.i("ui", "gaze trace saved: Download/Akshar-gaze/$name")
            "Saved to Download/Akshar-gaze"
        }.getOrElse { "Could not save: ${it.message}" }
    }
}
