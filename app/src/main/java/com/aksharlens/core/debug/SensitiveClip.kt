package com.aksharlens.core.debug

import android.content.ClipData
import android.content.ClipDescription
import android.content.ClipboardManager
import android.os.Build
import android.os.PersistableBundle

/**
 * Copies Developer-mode text (logs, crash notes, traces) to the clipboard marked as sensitive, so
 * Android 13+ hides it from the clipboard preview and keyboard suggestions. Older phones ignore the flag.
 */
object SensitiveClip {
    fun set(cm: ClipboardManager, label: String, text: String) {
        val clip = ClipData.newPlainText(label, text)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            clip.description.extras = PersistableBundle().apply { putBoolean(ClipDescription.EXTRA_IS_SENSITIVE, true) }
        }
        cm.setPrimaryClip(clip)
    }
}
