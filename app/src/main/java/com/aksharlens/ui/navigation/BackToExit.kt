package com.aksharlens.ui.navigation

import android.app.Activity
import android.os.SystemClock
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import com.aksharlens.ui.components.tr

/**
 * Home's Back button (audit3): the first press only says "Press Back again to exit", so a child
 * who taps Back once too often stays in the app. A second press within [WINDOW_MS] closes it.
 */
internal class BackToExit(private val windowMs: Long = WINDOW_MS) {
    private var lastPress = Long.MIN_VALUE

    /** True when this press should close the app; false when it should only show the hint. */
    fun press(nowMs: Long): Boolean {
        val exit = lastPress != Long.MIN_VALUE && nowMs - lastPress in 0..windowMs
        lastPress = if (exit) Long.MIN_VALUE else nowMs
        return exit
    }

    companion object { const val WINDOW_MS = 2_000L }
}

@Composable
internal fun HomeBackToExit() {
    val context = LocalContext.current
    val hint = tr("Press Back again to exit")
    val state = remember { BackToExit() }
    BackHandler {
        if (state.press(SystemClock.uptimeMillis())) (context as? Activity)?.finish()
        else Toast.makeText(context, hint, Toast.LENGTH_SHORT).show()
    }
}
