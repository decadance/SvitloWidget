package app.svitlograf.model

import java.text.Collator
import java.util.Locale

actual fun List<Region>.sortedByName(language: String): List<Region> {
    val collator = Collator.getInstance(Locale.forLanguageTag(language))

    return sortedWith(compareBy(collator) { it.name(language) })
}
