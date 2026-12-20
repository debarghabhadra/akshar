package com.aksharlens.data.progress

import android.content.Context
import android.content.SharedPreferences
import androidx.core.content.edit
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * How many stars the child has joined in the night sky (the stars page), over all shapes.
 * One star becomes ready per practice day; the child joins it with a finger. On the phone only.
 */
class SkyStore private constructor(private val prefs: SharedPreferences) {
    private val _joined = MutableStateFlow(prefs.getInt(KEY_JOINED, 0))
    val joined: StateFlow<Int> = _joined.asStateFlow()

    /** Joins the next star, but never more than [ready] stars in all. */
    fun join(ready: Int) {
        if (_joined.value >= ready) return
        _joined.value += 1
        prefs.edit { putInt(KEY_JOINED, _joined.value) }
    }

    /** "Delete all data" starts a fresh sky. */
    fun clear() {
        prefs.edit { clear() }
        _joined.value = 0
    }

    companion object {
        private const val KEY_JOINED = "joined"
        @Volatile private var instance: SkyStore? = null

        fun get(context: Context): SkyStore = instance ?: synchronized(this) {
            instance ?: SkyStore(context.applicationContext.getSharedPreferences("akshar_sky", Context.MODE_PRIVATE)).also { instance = it }
        }
    }
}
