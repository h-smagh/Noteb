package com.example.data

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

data class UserPreferences(
    val themeMode: ThemeMode = ThemeMode.SYSTEM,
    val defaultStylePreset: PaperStylePreset = PaperStylePreset.EDITORIAL_IVORY,
    val defaultPdfPageSize: PdfPageSize = PdfPageSize.A4,
    val defaultSamsungMode: SamsungTransferMode = SamsungTransferMode.PDF,
    val defaultIncludeFooter: Boolean = true
)

class PreferencesRepository(context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences("notebridge_prefs", Context.MODE_PRIVATE)

    private val _preferences = MutableStateFlow(readFromDisk())
    val preferences: StateFlow<UserPreferences> = _preferences.asStateFlow()

    private fun readFromDisk(): UserPreferences {
        return UserPreferences(
            themeMode = runCatching {
                ThemeMode.valueOf(prefs.getString(KEY_THEME, ThemeMode.SYSTEM.name) ?: ThemeMode.SYSTEM.name)
            }.getOrDefault(ThemeMode.SYSTEM),
            defaultStylePreset = runCatching {
                PaperStylePreset.valueOf(
                    prefs.getString(KEY_STYLE, PaperStylePreset.EDITORIAL_IVORY.name)
                        ?: PaperStylePreset.EDITORIAL_IVORY.name
                )
            }.getOrDefault(PaperStylePreset.EDITORIAL_IVORY),
            defaultPdfPageSize = runCatching {
                PdfPageSize.valueOf(
                    prefs.getString(KEY_PAGE_SIZE, PdfPageSize.A4.name) ?: PdfPageSize.A4.name
                )
            }.getOrDefault(PdfPageSize.A4),
            defaultSamsungMode = runCatching {
                SamsungTransferMode.valueOf(
                    prefs.getString(KEY_SAMSUNG_MODE, SamsungTransferMode.PDF.name)
                        ?: SamsungTransferMode.PDF.name
                )
            }.getOrDefault(SamsungTransferMode.PDF),
            defaultIncludeFooter = prefs.getBoolean(KEY_FOOTER, true)
        )
    }

    fun updateThemeMode(mode: ThemeMode) {
        prefs.edit().putString(KEY_THEME, mode.name).apply()
        _preferences.value = _preferences.value.copy(themeMode = mode)
    }

    fun updateDefaultStylePreset(preset: PaperStylePreset) {
        prefs.edit().putString(KEY_STYLE, preset.name).apply()
        _preferences.value = _preferences.value.copy(defaultStylePreset = preset)
    }

    fun updateDefaultPdfPageSize(size: PdfPageSize) {
        prefs.edit().putString(KEY_PAGE_SIZE, size.name).apply()
        _preferences.value = _preferences.value.copy(defaultPdfPageSize = size)
    }

    fun updateDefaultSamsungMode(mode: SamsungTransferMode) {
        prefs.edit().putString(KEY_SAMSUNG_MODE, mode.name).apply()
        _preferences.value = _preferences.value.copy(defaultSamsungMode = mode)
    }

    fun updateDefaultIncludeFooter(include: Boolean) {
        prefs.edit().putBoolean(KEY_FOOTER, include).apply()
        _preferences.value = _preferences.value.copy(defaultIncludeFooter = include)
    }

    private companion object {
        const val KEY_THEME = "theme_mode"
        const val KEY_STYLE = "default_style"
        const val KEY_PAGE_SIZE = "default_page_size"
        const val KEY_SAMSUNG_MODE = "default_samsung_mode"
        const val KEY_FOOTER = "default_footer"
    }
}
