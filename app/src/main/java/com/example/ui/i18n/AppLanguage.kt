package com.example.ui.i18n

import java.util.Locale

enum class AppLanguage(
    val code: String,
    val nativeName: String,
    val englishName: String,
    val isRtl: Boolean = false
) {
    ENGLISH("en", "English", "English"),
    SPANISH("es", "Español", "Spanish"),
    PORTUGUESE("pt", "Português", "Portuguese"),
    FRENCH("fr", "Français", "French"),
    GERMAN("de", "Deutsch", "German"),
    ITALIAN("it", "Italiano", "Italian"),
    RUSSIAN("ru", "Русский", "Russian"),
    TURKISH("tr", "Türkçe", "Turkish"),
    ARABIC("ar", "العربية", "Arabic", isRtl = true),
    JAPANESE("ja", "日本語", "Japanese"),
    KOREAN("ko", "한국어", "Korean"),
    CHINESE("zh", "简体中文", "Chinese (Simplified)");

    companion object {
        fun fromCode(code: String?): AppLanguage {
            val clean = code?.trim()?.lowercase()?.substringBefore("-")?.substringBefore("_")
            return entries.firstOrNull { it.code == clean } ?: resolveDeviceDefault()
        }

        fun resolveDeviceDefault(): AppLanguage {
            val sysLang = Locale.getDefault().language.lowercase()
            return entries.firstOrNull { it.code == sysLang } ?: ENGLISH
        }
    }
}
