package com.example.trafficjam.service.language

import android.app.LocaleManager
import android.content.Context
import android.os.Build
import android.os.LocaleList
import java.util.Locale

/**
 * App language chosen in "Ich". Uses Android's per-app language (Android 13+), so the choice also
 * shows up in the system settings. Older Android versions follow the system language.
 */
object AppLanguage {
    /** Languages with a full translation; German is the base. */
    val SUPPORTED = listOf("de", "en", "it", "hu", "sl", "hr", "cs", "pl", "tr", "fr", "es", "nl", "ro", "pt")

    /** Languages offered for "Ich spreche" (more than the app is translated into). */
    val SPOKEN_CHOICES = listOf(
        "de", "en", "it", "hu", "sl", "hr", "bs", "sr", "cs", "sk", "pl", "tr",
        "ro", "bg", "sq", "fr", "es", "pt", "nl", "uk", "ru", "ar"
    )

    val canChoose: Boolean get() = Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU

    /** The chosen language code, or null when the app follows the phone. */
    fun current(context: Context): String? {
        if (!canChoose) return null
        val locales = context.getSystemService(LocaleManager::class.java).applicationLocales
        return if (locales.isEmpty) null else locales[0].language
    }

    /** null = like the phone. The activity is recreated by the system. */
    fun set(context: Context, language: String?) {
        if (!canChoose) return
        context.getSystemService(LocaleManager::class.java).applicationLocales =
            if (language == null) LocaleList.getEmptyLocaleList() else LocaleList.forLanguageTags(language)
    }

    /** "Deutsch", "Hrvatski", ... – each language in its own words. */
    fun nativeName(code: String): String {
        val locale = Locale.forLanguageTag(code)
        return locale.getDisplayLanguage(locale).replaceFirstChar { it.titlecase(locale) }
    }
}
