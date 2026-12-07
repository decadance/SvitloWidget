package app.svitlograf

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * The widget and notifications read Android resources, the app screens Compose resources; the
 * strings both use must not drift apart.
 */
class SharedStringsTest {
    private companion object {
        val LANGUAGES = mapOf("values" to "values", "values-uk" to "values-uk")
        val SHARED = listOf("app_name", "group_lower", "place_default")
        val STRING = Regex("<string name=\"(\\w+)\"[^>]*>(.*?)</string>")
    }

    @Test fun sharedStringsAreIdenticalInBothResourceSets() {
        for ((android, compose) in LANGUAGES) {
            val androidStrings = strings("src/main/res/$android/strings.xml")
            val composeStrings =
                strings("../sharedUi/src/commonMain/composeResources/$compose/strings.xml")

            for (name in SHARED) {
                assertEquals("$name in $android", composeStrings[name], androidStrings[name])
            }
        }
    }

    private fun strings(path: String): Map<String, String> =
        STRING.findAll(File(path).readText()).associate {
            it.groupValues[1] to it.groupValues[2].replace("\\'", "'")
        }
}
