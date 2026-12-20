package com.aksharlens

import android.app.Application
import com.aksharlens.core.di.AppGraph

/** What [AksharApp.onTrimMemory] frees at a given trim level; null = nothing. */
internal data class TrimPlan(val voices: Boolean) {
    companion object {
        @Suppress("DEPRECATION")
        fun forLevel(level: Int): TrimPlan? = when {
            level >= android.content.ComponentCallbacks2.TRIM_MEMORY_UI_HIDDEN -> TrimPlan(voices = true)
            level >= android.content.ComponentCallbacks2.TRIM_MEMORY_RUNNING_CRITICAL -> TrimPlan(voices = true)
            level >= android.content.ComponentCallbacks2.TRIM_MEMORY_RUNNING_LOW -> TrimPlan(voices = false)
            else -> null
        }
    }
}

class AksharApp : Application() {
    /**
     * Gives native memory back (audit2 R2-HIGH-07, audit3): speech models when Android asks, and
     * the voices too as soon as the app is hidden (Home pressed) or memory is critical. Everything
     * reloads on next use. Unused voices are also freed in the foreground (NeuralSpeaker).
     */
    @Suppress("DEPRECATION") // the level constants are deprecated on API 34+ but still delivered
    override fun onTrimMemory(level: Int) {
        super.onTrimMemory(level)
        if (!::graph.isInitialized) return
        TrimPlan.forLevel(level)?.let { graph.trimMemory(voices = it.voices) }
    }

    lateinit var graph: AppGraph
        private set

    override fun onCreate() {
        super.onCreate()
        // Debug builds log any disk read or write left on the main thread (audit2 CT-13).
        if ((applicationInfo.flags and android.content.pm.ApplicationInfo.FLAG_DEBUGGABLE) != 0) {
            android.os.StrictMode.setThreadPolicy(
                android.os.StrictMode.ThreadPolicy.Builder().detectDiskReads().detectDiskWrites().penaltyLog().build(),
            )
        }
        graph = AppGraph(this)
        // Settings are read before the first frame (font, language). Loading the file here, off
        // the main thread, means that first read finds it ready instead of waiting on disk (audit3).
        Thread { com.aksharlens.data.settings.LocalSettings.get(this) }.apply { isDaemon = true; name = "akshar-settings" }.start()
        // The crash note handler is set once for the whole process, before any screen.
        com.aksharlens.ui.dev.CrashNote.install(this)
    }
}
