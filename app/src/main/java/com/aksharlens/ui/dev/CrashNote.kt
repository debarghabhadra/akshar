package com.aksharlens.ui.dev

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import androidx.core.content.edit
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import com.aksharlens.ui.theme.AksharColors
import com.aksharlens.ui.theme.AksharType

/**
 * If the app closes on an error, the error report is kept in the app's private storage on this
 * phone, never sent anywhere: the time, the thread name, the error type and message, and the code
 * lines it went through (Log.getStackTraceString, at most 12,000 characters). Error messages could
 * in principle include a word the app was handling, so the report is treated as private:
 * - debug builds only: after the next start a note offers to copy it for the team (once per error),
 *   and Developer mode can show and copy it too. Release builds keep it silently and never show it;
 * - copies are marked sensitive, so Android hides them in the clipboard preview;
 * - only the last crash is kept, for at most [KEEP_MS] (7 days); "Delete all data" removes it.
 */
object CrashNote {
    private const val PREFS = "crash_note"
    private const val KEY = "last"
    private const val KEY_SHOWN = "shown"
    private const val KEY_AT = "at"
    const val KEEP_MS = 7L * 24 * 60 * 60 * 1000

    @Volatile private var installed = false

    /** Once per process: an Activity created again must not wrap the handler again (audit2 R2-HIGH-03). */
    @Synchronized
    fun install(context: Context) {
        if (installed) return
        installed = true
        val app = context.applicationContext
        val previous = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, e ->
            runCatching {
                val text = "${java.util.Date()} on ${thread.name}\n" + android.util.Log.getStackTraceString(e).take(12_000)
                app.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit(commit = true) { putString(KEY, text); putBoolean(KEY_SHOWN, false); putLong(KEY_AT, System.currentTimeMillis()) }
            }
            previous?.uncaughtException(thread, e)
        }
    }

    fun last(context: Context): String? {
        val p = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val at = p.getLong(KEY_AT, 0L)
        // Older than a week (or saved before the time was kept): forget it.
        if (p.contains(KEY) && (at == 0L || System.currentTimeMillis() - at > KEEP_MS)) { clear(context); return null }
        return p.getString(KEY, null)
    }

    /** The last error, if its note has not been shown since it happened. */
    fun unseen(context: Context): String? {
        val text = last(context) ?: return null
        val p = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        return if (p.getBoolean(KEY_SHOWN, true)) null else text
    }

    fun markShown(context: Context) { context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit { putBoolean(KEY_SHOWN, true) } }

    fun clear(context: Context) { context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit { clear() } }

    fun copy(context: Context, text: String) {
        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        com.aksharlens.core.debug.SensitiveClip.set(cm, "Akshar crash", text)
    }

    /**
     * Shown once after the app closed on an error, before the app itself starts (so it still
     * shows if the same error would happen again straight away): the details and a Copy button.
     */
    @Composable
    fun Notice(t: String, onClose: () -> Unit) {
        val context = LocalContext.current
        var copied by remember { mutableStateOf(false) }
        fun close() { markShown(context); onClose() }
        AlertDialog(
            onDismissRequest = { close() },
            title = { Text("Akshar closed unexpectedly last time", style = AksharType.TitleMd, color = AksharColors.TextPrimary) },
            text = {
                Text(
                    t,
                    style = AksharType.LabelSm.copy(fontFamily = FontFamily.Monospace),
                    color = AksharColors.TextSecondary,
                    modifier = Modifier.heightIn(max = 280.dp).verticalScroll(rememberScrollState()),
                )
            },
            confirmButton = {
                TextButton(onClick = { copy(context, t); copied = true }) {
                    Text(if (copied) "Copied" else "Copy details", style = AksharType.LabelLg, color = AksharColors.Primary)
                }
            },
            dismissButton = {
                TextButton(onClick = { close() }) { Text("Close", style = AksharType.LabelLg, color = AksharColors.TextSecondary) }
            },
            containerColor = AksharColors.Surface,
        )
    }
}
