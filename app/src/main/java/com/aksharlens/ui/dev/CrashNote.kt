package com.aksharlens.ui.dev

import android.content.Context

/**
 * If the app closes on an error, the error's stack is kept on this phone (app storage only, never
 * sent anywhere) so Developer mode can show and copy it after the next start. One crash is kept.
 */
object CrashNote {
    private const val PREFS = "crash_note"
    private const val KEY = "last"

    fun install(context: Context) {
        val app = context.applicationContext
        val previous = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, e ->
            runCatching {
                val text = "${java.util.Date()} on ${thread.name}\n" + android.util.Log.getStackTraceString(e).take(12_000)
                app.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putString(KEY, text).commit()
            }
            previous?.uncaughtException(thread, e)
        }
    }

    fun last(context: Context): String? = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(KEY, null)

    fun clear(context: Context) { context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().remove(KEY).apply() }
}
