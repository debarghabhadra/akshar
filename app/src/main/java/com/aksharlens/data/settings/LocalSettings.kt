package com.aksharlens.data.settings

import android.content.Context
import android.content.SharedPreferences
import androidx.core.content.edit
import com.aksharlens.core.contracts.Lang
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** The languages the family picked on first launch: what Ollie says and what the games teach. */
enum class AppLanguage(val langs: Set<Lang>) {
    ENGLISH(setOf(Lang.ENGLISH)),
    HINDI(setOf(Lang.HINDI)),
    BOTH(setOf(Lang.HINDI, Lang.ENGLISH)),
}

/** The letter style for English text, picked on first launch and changeable in Settings. */
enum class AppFont { LEXEND, OPEN_DYSLEXIC, ANDIKA }

/** The letter style for Hindi text. No ready dyslexia font exists for Devanagari, so these are clear, open ones. */
enum class HindiFont { NOTO, BALOO, MUKTA }

/**
 * Small grown-up settings kept on the phone (TASKS C9, C11). SharedPreferences, never synced
 * (allowBackup=false). One instance per process.
 */
class LocalSettings private constructor(private val prefs: SharedPreferences) {

    private val _demoSafeMode = MutableStateFlow(prefs.getBoolean(KEY_DEMO, false))
    val demoSafeMode: StateFlow<Boolean> = _demoSafeMode.asStateFlow()

    private val _developerMode = MutableStateFlow(prefs.getBoolean(KEY_DEV, false))
    val developerMode: StateFlow<Boolean> = _developerMode.asStateFlow()

    /** Show Ollie my writing also reads the page cropped and levelled (Developer mode switch; on by default). */
    private val _cleanWritingPhoto = MutableStateFlow(prefs.getBoolean(KEY_CLEAN_PHOTO, true))
    val cleanWritingPhoto: StateFlow<Boolean> = _cleanWritingPhoto.asStateFlow()

    private val _defaultLang = MutableStateFlow(Lang.entries.firstOrNull { it.name == prefs.getString(KEY_LANG, null) } ?: Lang.HINDI)
    val defaultLang: StateFlow<Lang> = _defaultLang.asStateFlow()

    /** null until chosen on first launch. */
    private val _appLanguage = MutableStateFlow(AppLanguage.entries.firstOrNull { it.name == prefs.getString(KEY_APP_LANG, null) })
    val appLanguage: StateFlow<AppLanguage?> = _appLanguage.asStateFlow()

    /** null until chosen on first launch (the app then uses Lexend). */
    private val _appFont = MutableStateFlow(AppFont.entries.firstOrNull { it.name == prefs.getString(KEY_FONT, null) })
    val appFont: StateFlow<AppFont?> = _appFont.asStateFlow()

    private val _hindiFont = MutableStateFlow(HindiFont.entries.firstOrNull { it.name == prefs.getString(KEY_HINDI_FONT, null) } ?: HindiFont.NOTO)
    val hindiFont: StateFlow<HindiFont> = _hindiFont.asStateFlow()
    fun setHindiFont(f: HindiFont) { _hindiFont.value = f; prefs.edit { putString(KEY_HINDI_FONT, f.name) } }

    /** Bigger Hindi letters with more space between lines. */
    private val _roomyHindi = MutableStateFlow(prefs.getBoolean(KEY_ROOMY_HINDI, false))
    val roomyHindi: StateFlow<Boolean> = _roomyHindi.asStateFlow()
    fun setRoomyHindi(on: Boolean) { _roomyHindi.value = on; prefs.edit { putBoolean(KEY_ROOMY_HINDI, on) } }

    fun setAppFont(f: AppFont) { _appFont.value = f; prefs.edit { putString(KEY_FONT, f.name) } }

    fun setAppLanguage(l: AppLanguage) {
        _appLanguage.value = l
        prefs.edit { putString(KEY_APP_LANG, l.name) }
        // Quick Check starts in the chosen language.
        if (l != AppLanguage.BOTH) setDefaultLang(l.langs.first())
    }

    /**
     * Developer mode filled the practice history with made-up sample days (screenshots). The
     * parent pages then show a "Sample data" label until practice is cleared or data deleted.
     */
    private val _sampleData = MutableStateFlow(prefs.getBoolean(KEY_SAMPLE, false))
    val sampleData: StateFlow<Boolean> = _sampleData.asStateFlow()
    fun setSampleData(on: Boolean) { _sampleData.value = on; prefs.edit { putBoolean(KEY_SAMPLE, on) } }

    fun setDemoSafeMode(on: Boolean) { _demoSafeMode.value = on; prefs.edit { putBoolean(KEY_DEMO, on) } }
    fun setDeveloperMode(on: Boolean) { _developerMode.value = on; prefs.edit { putBoolean(KEY_DEV, on) } }
    fun setCleanWritingPhoto(on: Boolean) { _cleanWritingPhoto.value = on; prefs.edit { putBoolean(KEY_CLEAN_PHOTO, on) } }
    fun setDefaultLang(lang: Lang) { _defaultLang.value = lang; prefs.edit { putString(KEY_LANG, lang.name) } }

    /** The parent area's password, as salt + hash; null until the parent sets one. */
    fun parentPassword(): ParentPassword.Stored? {
        val salt = prefs.getString(KEY_PW_SALT, null) ?: return null
        val hash = prefs.getString(KEY_PW_HASH, null) ?: return null
        return ParentPassword.Stored(salt, hash)
    }

    fun setParentPassword(stored: ParentPassword.Stored) {
        prefs.edit(commit = true) { putString(KEY_PW_SALT, stored.salt); putString(KEY_PW_HASH, stored.hash) }
    }

    /**
     * The grown-up 4-digit code, as salt + hash (same hashing as [ParentPassword]); null until set.
     * Kept under its own keys: a phone that saved an older, longer password is simply asked once
     * to choose a 4-digit code.
     */
    fun parentCode(): ParentPassword.Stored? {
        val salt = prefs.getString(KEY_CODE_SALT, null) ?: return null
        val hash = prefs.getString(KEY_CODE_HASH, null) ?: return null
        return ParentPassword.Stored(salt, hash, prefs.getInt(KEY_CODE_ITER, ParentPassword.LEGACY_ITERATIONS))
    }

    fun setParentCode(stored: ParentPassword.Stored) {
        prefs.edit(commit = true) {
            putString(KEY_CODE_SALT, stored.salt); putString(KEY_CODE_HASH, stored.hash); putInt(KEY_CODE_ITER, stored.iterations)
        }
    }

    /** Wrong grown-up codes in a row, and when the last one was typed ([CodeLockout]). */
    fun codeFailures(): Int = prefs.getInt(KEY_CODE_FAILS, 0)
    fun codeLastFailMs(): Long = prefs.getLong(KEY_CODE_FAIL_AT, 0L)
    /** Time since boot (SystemClock.elapsedRealtime) of the last wrong code; 0 = not known. */
    fun codeLastFailElapsedMs(): Long = prefs.getLong(KEY_CODE_FAIL_ELAPSED, 0L)
    fun recordCodeFailure(nowMs: Long, nowElapsedMs: Long) {
        prefs.edit(commit = true) {
            putInt(KEY_CODE_FAILS, codeFailures() + 1); putLong(KEY_CODE_FAIL_AT, nowMs); putLong(KEY_CODE_FAIL_ELAPSED, nowElapsedMs)
        }
    }
    fun resetCodeFailures() { prefs.edit { remove(KEY_CODE_FAILS); remove(KEY_CODE_FAIL_AT); remove(KEY_CODE_FAIL_ELAPSED) } }

    /** When Developer mode's sample Quick Check was saved, so "Clear all practice" can remove that row too. */
    fun sampleQuickCheckAt(): Long = prefs.getLong(KEY_SAMPLE_QC_AT, 0L)
    fun setSampleQuickCheckAt(ms: Long) { prefs.edit { if (ms > 0L) putLong(KEY_SAMPLE_QC_AT, ms) else remove(KEY_SAMPLE_QC_AT) } }

    /** "Delete all data" also resets these, the parent password included. */
    fun clear() {
        prefs.edit { clear() }
        _demoSafeMode.value = false; _developerMode.value = false; _defaultLang.value = Lang.HINDI
        _appLanguage.value = null
        _appFont.value = null
        _hindiFont.value = HindiFont.NOTO; _roomyHindi.value = false
        _cleanWritingPhoto.value = true
        _sampleData.value = false
    }

    companion object {
        private const val KEY_DEMO = "demo_safe_mode"
        private const val KEY_DEV = "developer_mode"
        private const val KEY_SAMPLE = "sample_practice_data"
        private const val KEY_SAMPLE_QC_AT = "sample_quick_check_at"
        private const val KEY_CODE_FAIL_ELAPSED = "code_fail_elapsed"
        private const val KEY_CLEAN_PHOTO = "clean_writing_photo"
        private const val KEY_LANG = "default_lang"
        private const val KEY_APP_LANG = "app_language"
        private const val KEY_FONT = "app_font"
        private const val KEY_HINDI_FONT = "hindi_font"
        private const val KEY_ROOMY_HINDI = "roomy_hindi"
        private const val KEY_PW_SALT = "parent_pw_salt"
        private const val KEY_PW_HASH = "parent_pw_hash"
        private const val KEY_CODE_SALT = "parent_code_salt"
        private const val KEY_CODE_HASH = "parent_code_hash"
        private const val KEY_CODE_ITER = "parent_code_iterations"
        private const val KEY_CODE_FAILS = "parent_code_failures"
        private const val KEY_CODE_FAIL_AT = "parent_code_fail_at"

        @Volatile private var instance: LocalSettings? = null

        fun get(context: Context): LocalSettings = instance ?: synchronized(this) {
            instance ?: LocalSettings(context.applicationContext.getSharedPreferences("akshar_settings", Context.MODE_PRIVATE)).also { instance = it }
        }
    }
}
