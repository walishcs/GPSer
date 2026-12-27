package com.gpser

import com.gpser.util.AppLanguage
import org.junit.Assert.assertEquals
import org.junit.Test

class AppLocaleManagerTest {

    @Test
    fun fromTag_resolvesAllSupportedLanguagesAndSystemFallback() {
        assertEquals(AppLanguage.SYSTEM, AppLanguage.fromTag(""))
        assertEquals(AppLanguage.SYSTEM, AppLanguage.fromTag(null))
        assertEquals(AppLanguage.SYSTEM, AppLanguage.fromTag("unknown"))
        assertEquals(AppLanguage.ENGLISH, AppLanguage.fromTag("en"))
        assertEquals(AppLanguage.ZH_HANT, AppLanguage.fromTag("zh-Hant"))
        assertEquals(AppLanguage.ZH_HANS, AppLanguage.fromTag("zh-Hans"))
        assertEquals(AppLanguage.JAPANESE, AppLanguage.fromTag("ja"))
        assertEquals(AppLanguage.KOREAN, AppLanguage.fromTag("ko"))
        assertEquals(AppLanguage.FILIPINO, AppLanguage.fromTag("fil"))
        assertEquals(AppLanguage.INDONESIAN, AppLanguage.fromTag("id"))
        assertEquals(AppLanguage.MALAY, AppLanguage.fromTag("ms"))
        assertEquals(AppLanguage.TAIWANESE, AppLanguage.fromTag("nan-Hant-TW"))
    }
}
