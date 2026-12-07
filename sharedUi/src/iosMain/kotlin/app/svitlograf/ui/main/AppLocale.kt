package app.svitlograf.ui.main

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import app.svitlograf.apple.AppGroup
import app.svitlograf.localization.AppLanguage
import app.svitlograf.ui.LocalAppLanguage
import platform.Foundation.NSLocale
import platform.Foundation.NSUserDefaults
import platform.Foundation.preferredLanguages

/**
 * The in-app language for Compose. Compose resources read `NSLocale.preferredLanguages`, which
 * follows a runtime write to AppleLanguages, so the choice is written there and the content
 * rebuilt on a change (the scroll position resets on a language switch). At launch the stored
 * tag is written again: a reinstall or another process can leave it and AppleLanguages apart.
 */
internal object AppLocale {
    var tag: String? by mutableStateOf(AppGroup.prefs.language.ifEmpty { null })
        private set

    /** Syncs AppleLanguages with the stored tag; "System" leaves a per-app iOS setting alone. */
    fun restore() {
        tag?.let(::writeAppleLanguages)
    }

    fun select(language: AppLanguage) {
        val newTag = language.tag.ifEmpty { null }

        writeAppleLanguages(newTag)
        tag = newTag
    }

    private const val APPLE_LANGUAGES = "AppleLanguages"

    private fun writeAppleLanguages(tag: String?) {
        val defaults = NSUserDefaults.standardUserDefaults

        if (tag == null) defaults.removeObjectForKey(APPLE_LANGUAGES)
        else defaults.setObject(listOf(tag), APPLE_LANGUAGES)
    }
}

/**
 * Rebuilds [content] when the language changes and always provides [LocalAppLanguage] (the system
 * one for "System"), so what reads the language (region names) switches at once, not at the next
 * launch.
 */
@Composable
internal fun AppLocaleContent(content: @Composable () -> Unit) = key(AppLocale.tag) {
    val language = AppLanguage.ofTexts(AppLocale.tag ?: systemLanguageCode())

    CompositionLocalProvider(LocalAppLanguage provides language, content = content)
}

/** The language code Compose resources resolve to once `AppleLanguages` is removed. */
private fun systemLanguageCode(): String =
    (NSLocale.preferredLanguages.firstOrNull() as? String)?.substringBefore('-').orEmpty()
