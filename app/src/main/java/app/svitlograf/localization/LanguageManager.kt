package app.svitlograf.localization

import android.app.LocaleManager
import android.content.Context
import android.content.res.Configuration
import android.os.Build
import android.os.LocaleList
import androidx.appcompat.app.AppCompatDelegate
import androidx.core.os.LocaleListCompat
import app.svitlograf.R
import app.svitlograf.model.Place
import app.svitlograf.storage.PreferenceStorage
import java.util.Locale

/**
 * The language picked in the app: one of [supported], stored by its tag.
 *
 * Activities get it from AppCompat, but the widget and notifications are built from broadcast
 * receivers and workers, where the per-app language isn't reliably applied (the widget switched to
 * the system language after a resize). Background code therefore localizes its context explicitly.
 */
object LanguageManager {
    /** The languages the user can pick, in picker order. */
    val supported: List<AppLanguage> = AppLanguage.entries

    fun selected(ctx: Context): AppLanguage = AppLanguage.fromTag(selectedTag(ctx))

    /** The picked language's tag: "uk", "en", or "" for the system one. */
    fun selectedTag(ctx: Context): String {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            // The system keeps the per-app language from Android 13 on; it is also changed from
            // system Settings.
            val locales = ctx.getSystemService(LocaleManager::class.java)?.applicationLocales

            return if (locales == null || locales.isEmpty) "" else locales[0].language
        }

        return PreferenceStorage(ctx).language
    }

    /** Remembers [language] and switches the app to it. */
    fun select(ctx: Context, language: AppLanguage) {
        val tag = language.tag
        PreferenceStorage(ctx).language = tag

        val locales = if (tag.isEmpty()) {
            LocaleListCompat.getEmptyLocaleList()
        } else {
            LocaleListCompat.forLanguageTags(tag)
        }
        AppCompatDelegate.setApplicationLocales(locales)
    }

    /**
     * Compose resources look strings up in the JVM default locale, not the activity's
     * configuration; keep it at the activity's language so the shared screens follow the in-app
     * switch.
     */
    fun applyDefault(configuration: Configuration) = LocaleList.setDefault(configuration.locales)
}

/** This context with the app's language applied; returns itself when it already matches. */
fun Context.localized(): Context = withLanguage(LanguageManager.selected(this))

/**
 * This context with its texts in [language]; returns itself for the system language or when it
 * already matches. Unlike [localized] it asks no system service, so previews can render with it.
 */
fun Context.withLanguage(language: AppLanguage): Context {
    if (language == AppLanguage.SYSTEM || locale().language == language.tag) return this

    val configuration = Configuration(resources.configuration).apply {
        setLocale(Locale.forLanguageTag(language.tag))
    }

    return createConfigurationContext(configuration)
}

fun Context.locale(): Locale = resources.configuration.locales[0]

/** "uk" or "en": the language of this context's texts. */
fun Context.language(): String = AppLanguage.ofTexts(locale().language).tag

/** The place's name, or "Address N" while it has none, in this context's language. */
fun Place.displayName(ctx: Context): String =
    name.ifBlank { ctx.getString(R.string.place_default, id) }
