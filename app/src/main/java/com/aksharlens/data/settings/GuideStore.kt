package com.aksharlens.data.settings

import android.content.Context
import android.content.SharedPreferences
import androidx.core.content.edit
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Which first-time guides were already shown (plan tasks 34–35). On the phone only, never synced.
 * Keys are feature names (see ui.guide.GuideFeature). Parents can switch guides off or reset them.
 */
class GuideStore private constructor(private val prefs: SharedPreferences) {

    private val _enabled = MutableStateFlow(prefs.getBoolean(KEY_ENABLED, true))
    val enabled: StateFlow<Boolean> = _enabled.asStateFlow()

    private val _seen = MutableStateFlow(prefs.getStringSet(KEY_SEEN, emptySet()).orEmpty().toSet())
    val seen: StateFlow<Set<String>> = _seen.asStateFlow()

    /** Show the guide by itself for [feature]? Only when guides are on and it was never finished. */
    fun shouldAutoShow(feature: String): Boolean = _enabled.value && feature !in _seen.value

    fun markSeen(feature: String) {
        if (feature in _seen.value) return
        _seen.value = _seen.value + feature
        prefs.edit { putStringSet(KEY_SEEN, _seen.value) }
    }

    fun setEnabled(on: Boolean) {
        _enabled.value = on
        prefs.edit { putBoolean(KEY_ENABLED, on) }
    }

    /** Every guide shows again the next time its feature opens. */
    fun resetAll() {
        _seen.value = emptySet()
        prefs.edit { remove(KEY_SEEN) }
    }

    /** "Delete all data" also resets guides. */
    fun clear() {
        prefs.edit { clear() }
        _enabled.value = true
        _seen.value = emptySet()
    }

    companion object {
        private const val KEY_ENABLED = "guides_enabled"
        private const val KEY_SEEN = "guides_seen"

        @Volatile private var instance: GuideStore? = null

        fun get(context: Context): GuideStore = instance ?: synchronized(this) {
            instance ?: GuideStore(context.applicationContext.getSharedPreferences("akshar_guides", Context.MODE_PRIVATE)).also { instance = it }
        }
    }
}
