package com.aksharlens

import android.app.Application
import com.aksharlens.core.di.AppGraph

class AksharApp : Application() {
    /**
     * Gives native memory back (audit2 R2-HIGH-07): speech models when Android asks, and the
     * voices too once the app is in the background. Everything reloads on next use.
     */
    @Suppress("DEPRECATION") // the level constants are deprecated on API 34+ but still delivered
    override fun onTrimMemory(level: Int) {
        super.onTrimMemory(level)
        if (!::graph.isInitialized) return
        when {
            level >= android.content.ComponentCallbacks2.TRIM_MEMORY_BACKGROUND -> graph.trimMemory(background = true)
            level >= android.content.ComponentCallbacks2.TRIM_MEMORY_UI_HIDDEN -> graph.trimMemory(background = false)
            level >= android.content.ComponentCallbacks2.TRIM_MEMORY_RUNNING_LOW -> graph.trimMemory(background = false)
        }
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
        // The crash note handler is set once for the whole process, before any screen.
        com.aksharlens.ui.dev.CrashNote.install(this)
    }
}
