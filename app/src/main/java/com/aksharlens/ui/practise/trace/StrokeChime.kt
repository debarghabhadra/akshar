package com.aksharlens.ui.practise.trace

import android.media.AudioAttributes
import android.media.SoundPool
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import com.aksharlens.R

/**
 * A short, soft two-note chime (bundled, about 0.2 s) for the end of each stroke. Plays once
 * per stroke, quietly, never loops. Returns a function that plays it.
 */
@Composable
fun rememberStrokeChime(): () -> Unit {
    val context = LocalContext.current
    val holder = remember {
        val pool = SoundPool.Builder()
            .setMaxStreams(2)
            .setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_ASSISTANCE_SONIFICATION)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                    .build(),
            )
            .build()
        val id = runCatching { pool.load(context, R.raw.stroke_chime, 1) }.getOrDefault(0)
        pool to id
    }
    DisposableEffect(Unit) { onDispose { holder.first.release() } }
    return remember { { if (holder.second != 0) holder.first.play(holder.second, VOLUME, VOLUME, 1, 0, 1f) } }
}

private const val VOLUME = 0.45f
