package com.example.data

import android.content.Context
import com.example.model.ExportFormat
import com.example.model.ExportResolution
import com.example.model.ScanFilter
import com.example.model.ThemePreference
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

data class DocifySettings(
    val themePreference: ThemePreference = ThemePreference.SYSTEM,
    val autoCaptureEnabled: Boolean = true,
    val defaultFilter: ScanFilter = ScanFilter.MAGIC_COLOR,
    val defaultScanQuality: ExportResolution = ExportResolution.HIGH,
    val defaultImageFormat: ExportFormat = ExportFormat.JPG,
    val defaultPdfQuality: Int = 85,
    val searchableOcrPdf: Boolean = true,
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
        val filterName = prefs.getString(KEY_DEFAULT_FILTER, ScanFilter.MAGIC_COLOR.name) ?: ScanFilter.MAGIC_COLOR.name
        val resName = prefs.getString(KEY_DEFAULT_SCAN_QUALITY, ExportResolution.HIGH.name) ?: ExportResolution.HIGH.name
        val fmtName = prefs.getString(KEY_DEFAULT_IMAGE_FORMAT, ExportFormat.JPG.name) ?: ExportFormat.JPG.name
        val lastBackup = prefs.getLong(KEY_LAST_BACKUP, -1L).takeIf { it > 0L }
        return DocifySettings(
            themePreference = ThemePreference.entries.firstOrNull { it.name == themeName } ?: ThemePreference.SYSTEM,
            autoCaptureEnabled = prefs.getBoolean(KEY_AUTO_CAPTURE, true),
            defaultFilter = ScanFilter.fromStored(filterName),
            defaultScanQuality = ExportResolution.entries.firstOrNull { it.name == resName } ?: ExportResolution.HIGH,
            defaultImageFormat = ExportFormat.entries.firstOrNull { it.name == fmtName && it != ExportFormat.ZIP && it != ExportFormat.PDF } ?: ExportFormat.JPG,
            defaultPdfQuality = prefs.getInt(KEY_DEFAULT_PDF_QUALITY, 85).coerceIn(35, 95),
            searchableOcrPdf = prefs.getBoolean(KEY_SEARCHABLE_OCR_PDF, true),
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

    fun setDefaultScanQuality(resolution: ExportResolution) {
        prefs.edit().putString(KEY_DEFAULT_SCAN_QUALITY, resolution.name).apply()
        _settings.value = _settings.value.copy(defaultScanQuality = resolution)
    }

    fun setDefaultImageFormat(format: ExportFormat) {
        prefs.edit().putString(KEY_DEFAULT_IMAGE_FORMAT, format.name).apply()
        _settings.value = _settings.value.copy(defaultImageFormat = format)
    }

    fun setDefaultPdfQuality(quality: Int) {
        val q = quality.coerceIn(35, 95)
        prefs.edit().putInt(KEY_DEFAULT_PDF_QUALITY, q).apply()
        _settings.value = _settings.value.copy(defaultPdfQuality = q)
    }

    fun setSearchableOcrPdf(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_SEARCHABLE_OCR_PDF, enabled).apply()
        _settings.value = _settings.value.copy(searchableOcrPdf = enabled)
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
        private const val KEY_DEFAULT_SCAN_QUALITY = "default_scan_quality"
        private const val KEY_DEFAULT_IMAGE_FORMAT = "default_image_format"
        private const val KEY_DEFAULT_PDF_QUALITY = "default_pdf_quality"
        private const val KEY_SEARCHABLE_OCR_PDF = "searchable_ocr_pdf"
        private const val KEY_APP_LOCK = "app_lock"
        private const val KEY_AUTO_BACKUP = "auto_backup"
        private const val KEY_BACKUP_CONSENT = "backup_consent"
        private const val KEY_LAST_BACKUP = "last_backup_at"
    }
}
