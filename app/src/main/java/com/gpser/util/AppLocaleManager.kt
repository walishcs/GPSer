package com.gpser.util

import android.content.Context
import android.content.res.Configuration
import android.os.LocaleList
import java.util.Locale

enum class AppLanguage(
    val tag: String,
    val nativeLabel: String,
) {
    SYSTEM("", ""),
    ENGLISH("en", "English"),
    TAIWANESE("nan-Hant-TW", "臺語"),
    ZH_HANT("zh-Hant", "繁體中文（台灣）"),
    ZH_HANS("zh-Hans", "简体中文"),
    JAPANESE("ja", "日本語"),
    KOREAN("ko", "한국어"),
    FILIPINO("fil", "Filipino"),
    INDONESIAN("id", "Bahasa Indonesia"),
    MALAY("ms", "Bahasa Melayu"),
    ;

    companion object {
        fun fromTag(tag: String?): AppLanguage {
            val normalized = tag?.trim().orEmpty()
            return entries.firstOrNull { it.tag.equals(normalized, ignoreCase = true) } ?: SYSTEM
        }
    }
}

object AppLocaleManager {
    private const val PREFS_NAME = "locale_prefs"
    private const val KEY_LANGUAGE_TAG = "language_tag"

    fun getSelectedLanguage(context: Context): AppLanguage {
        val tag = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getString(KEY_LANGUAGE_TAG, "")
        return AppLanguage.fromTag(tag)
    }

    fun setSelectedLanguage(context: Context, language: AppLanguage) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_LANGUAGE_TAG, language.tag)
            .commit()
    }

    fun wrapContext(base: Context): Context {
        val selected = getSelectedLanguage(base)
        if (selected == AppLanguage.SYSTEM) {
            return base
        }
        val locale = Locale.forLanguageTag(selected.tag)
        Locale.setDefault(locale)
        val config = Configuration(base.resources.configuration)
        config.setLocale(locale)
        config.setLocales(LocaleList(locale))
        return base.createConfigurationContext(config)
    }
}
