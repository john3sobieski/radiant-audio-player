package com.example.localplayer

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.res.Configuration
import java.text.Collator
import java.util.Locale

/**
 * UI language. [SYSTEM] (tag = null) means "follow the phone's language": if the phone's language is not
 * supported by the app, English is shown (the default resources).
 */
enum class AppLanguage(val tag: String?) {
    SYSTEM(null),
    ENGLISH("en"),
    GERMAN("de"),
    RUSSIAN("ru"),
    UKRAINIAN("uk"),
    CHINESE("zh"),
    JAPANESE("ja"),
    FRENCH("fr"),
    CZECH("cs"),
    SPANISH("es"),
    POLISH("pl");

    val locale: Locale? get() = tag?.let { Locale.forLanguageTag(it) }

    /** Language name in the UI language [ui] ("German" in the English UI, "Allemand" in the French one). */
    fun displayName(ui: Locale): String = locale?.getDisplayLanguage(ui).orEmpty().capitalized(ui)

    /** Название языка на нём самом («Deutsch», «Русский», «日本語»): по нему язык находят, даже если интерфейс непонятен. */
    fun nativeName(): String = locale?.let { it.getDisplayLanguage(it).capitalized(it) }.orEmpty()

    companion object {
        /** All languages except [SYSTEM], alphabetically (by name in the UI language [ui]). */
        fun sortedFor(ui: Locale): List<AppLanguage> {
            val collator = Collator.getInstance(ui)
            return entries.filter { it != SYSTEM }.sortedWith { a, b -> collator.compare(a.displayName(ui), b.displayName(ui)) }
        }

        fun fromTag(tag: String?): AppLanguage = entries.firstOrNull { it.tag != null && it.tag == tag } ?: SYSTEM
    }
}

private fun String.capitalized(l: Locale): String = replaceFirstChar { it.titlecase(l) }

/**
 * Storing and applying the chosen language.
 *
 * The language is applied in [MainActivity.attachBaseContext]: the activity gets resources with the right locale, so
 * `stringResource` and `plurals` pick the translation themselves. Changing language = saving the choice + `recreate()` on the activity.
 */
object AppLocale {

    private const val PREFS = "settings"
    private const val KEY = "app_language"

    fun saved(ctx: Context): AppLanguage =
        AppLanguage.fromTag(ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(KEY, null))

    fun save(ctx: Context, lang: AppLanguage) {
        ctx.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().apply {
            if (lang.tag == null) remove(KEY) else putString(KEY, lang.tag)
        }.apply()
    }

    /**
     * Context with the chosen language. For [AppLanguage.SYSTEM] returns [base] as is, but resets
     * `Locale.getDefault()` to the system value (otherwise after manually choosing a language number formatting
     * would stay in the old locale).
     */
    fun wrap(base: Context): Context {
        val locale = saved(base).locale
        if (locale == null) {
            Locale.setDefault(base.resources.configuration.locales[0])
            return base
        }
        Locale.setDefault(locale)
        return localized(base)
    }

    /** Context with the chosen language, without side effects (does not touch `Locale.getDefault()`). */
    fun localized(base: Context): Context {
        val locale = saved(base).locale ?: return base
        val cfg = Configuration(base.resources.configuration)
        cfg.setLocale(locale)
        return base.createConfigurationContext(cfg)
    }

    /** String in the chosen language for code outside the UI (service, notifications). */
    fun string(ctx: Context, id: Int): String = localized(ctx).getString(id)
}

/** Finds the activity behind Compose context wrappers. */
internal tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}
