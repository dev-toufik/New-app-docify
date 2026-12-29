package com.example.data

import android.content.Context
import com.example.model.ScanFilter
import com.example.model.ThemePreference
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

data class DocifySettings(
    val themePreference: ThemePreference = ThemePreference.SYSTEM,
    val autoCaptureEnabled: Boolean = true,
    val defaultFilter: ScanFilter = ScanFilter.ENHANCED_TEXT,
    val appLockEnabled: Boolean = false,
    val autoBackupEnabled: Boolean = false,
    val backupConsentGiven: Boolean = false,
    val lastBackupAt: Long? = null
)

class AppPrefs(context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences("docify_prefs", Context.MODE_PRIVATE)

    private val _settings = MutableStateFlow(load())
    val settings: StateFlow<DocifySettings> = _settings.asStateFlow()

    private fun load(): DocifySettings {
        val themeName = prefs.getString(KEY_THEME, ThemePreference.SYSTEM.name) ?: ThemePreference.SYSTEM.name
        val filterName = prefs.getString(KEY_DEFAULT_FILTER, ScanFilter.ENHANCED_TEXT.name) ?: ScanFilter.ENHANCED_TEXT.name
        val lastBackup = prefs.getLong(KEY_LAST_BACKUP, -1L).takeIf { it > 0L }
        return DocifySettings(
            themePreference = ThemePreference.entries.firstOrNull { it.name == themeName } ?: ThemePreference.SYSTEM,
            autoCaptureEnabled = prefs.getBoolean(KEY_AUTO_CAPTURE, true),
            defaultFilter = ScanFilter.fromStored(filterName),
            appLockEnabled = prefs.getBoolean(KEY_APP_LOCK, false),
            autoBackupEnabled = prefs.getBoolean(KEY_AUTO_BACKUP, false),
            backupConsentGiven = prefs.getBoolean(KEY_BACKUP_CONSENT, false),
            lastBackupAt = lastBackup
        )
    }

    fun setTheme(pref: ThemePreference) {
        prefs.edit().putString(KEY_THEME, pref.name).apply()
        _settings.value = _settings.value.copy(themePreference = pref)
    }

    fun setAutoCapture(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_AUTO_CAPTURE, enabled).apply()
        _settings.value = _settings.value.copy(autoCaptureEnabled = enabled)
    }

    fun setDefaultFilter(filter: ScanFilter) {
        prefs.edit().putString(KEY_DEFAULT_FILTER, filter.name).apply()
        _settings.value = _settings.value.copy(defaultFilter = filter)
    }

    fun setAppLock(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_APP_LOCK, enabled).apply()
        _settings.value = _settings.value.copy(appLockEnabled = enabled)
    }

    fun setAutoBackup(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_AUTO_BACKUP, enabled).apply()
        _settings.value = _settings.value.copy(autoBackupEnabled = enabled)
    }

    fun setBackupConsent(given: Boolean) {
        prefs.edit().putBoolean(KEY_BACKUP_CONSENT, given).apply()
        _settings.value = _settings.value.copy(backupConsentGiven = given)
    }

    fun setLastBackupAt(timestamp: Long?) {
        prefs.edit().putLong(KEY_LAST_BACKUP, timestamp ?: -1L).apply()
        _settings.value = _settings.value.copy(lastBackupAt = timestamp)
    }

    companion object {
        private const val KEY_THEME = "theme_pref"
        private const val KEY_AUTO_CAPTURE = "auto_capture"
        private const val KEY_DEFAULT_FILTER = "default_filter"
        private const val KEY_APP_LOCK = "app_lock"
        private const val KEY_AUTO_BACKUP = "auto_backup"
        private const val KEY_BACKUP_CONSENT = "backup_consent"
        private const val KEY_LAST_BACKUP = "last_backup_at"
    }
}
