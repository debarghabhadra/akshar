package com.aksharlens.data.settings

import android.content.Context
import android.content.SharedPreferences
import androidx.core.content.edit
import com.aksharlens.core.contracts.Lang
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Small grown-up settings kept on the phone (TASKS C9, C11). SharedPreferences, never synced
 * (allowBackup=false). One instance per process.
 */
class LocalSettings private constructor(private val prefs: SharedPreferences) {

    private val _demoSafeMode = MutableStateFlow(prefs.getBoolean(KEY_DEMO, false))
    val demoSafeMode: StateFlow<Boolean> = _demoSafeMode.asStateFlow()

    private val _developerMode = MutableStateFlow(prefs.getBoolean(KEY_DEV, false))
    val developerMode: StateFlow<Boolean> = _developerMode.asStateFlow()

    private val _defaultLang = MutableStateFlow(Lang.entries.firstOrNull { it.name == prefs.getString(KEY_LANG, null) } ?: Lang.HINDI)
    val defaultLang: StateFlow<Lang> = _defaultLang.asStateFlow()

    fun setDemoSafeMode(on: Boolean) { _demoSafeMode.value = on; prefs.edit { putBoolean(KEY_DEMO, on) } }
    fun setDeveloperMode(on: Boolean) { _developerMode.value = on; prefs.edit { putBoolean(KEY_DEV, on) } }
    fun setDefaultLang(lang: Lang) { _defaultLang.value = lang; prefs.edit { putString(KEY_LANG, lang.name) } }

    /** "Delete all data" also resets these. */
    fun clear() {
        prefs.edit { clear() }
        _demoSafeMode.value = false; _developerMode.value = false; _defaultLang.value = Lang.HINDI
    }

    companion object {
        private const val KEY_DEMO = "demo_safe_mode"
        private const val KEY_DEV = "developer_mode"
        private const val KEY_LANG = "default_lang"

        @Volatile private var instance: LocalSettings? = null

        fun get(context: Context): LocalSettings = instance ?: synchronized(this) {
            instance ?: LocalSettings(context.applicationContext.getSharedPreferences("akshar_settings", Context.MODE_PRIVATE)).also { instance = it }
        }
    }
}
