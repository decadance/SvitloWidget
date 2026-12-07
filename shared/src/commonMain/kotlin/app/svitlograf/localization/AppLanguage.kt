package app.svitlograf.localization

/**
 * A language the user can pick in the app, in picker order; [tag] is what gets stored ("" follows
 * the system).
 */
enum class AppLanguage(val tag: String) {
    SYSTEM(""),
    UKRAINIAN("uk"),
    ENGLISH("en"),
    ;

    companion object {
        /** The language stored as [tag]; a tag the app has no texts for follows the system. */
        fun fromTag(tag: String): AppLanguage = entries.firstOrNull { it.tag == tag } ?: SYSTEM

        /**
         * The language the app's texts are shown in for the [language] code: Ukrainian, or English
         * for everything else.
         */
        fun ofTexts(language: String): AppLanguage =
            if (language == UKRAINIAN.tag) UKRAINIAN else ENGLISH
    }
}
