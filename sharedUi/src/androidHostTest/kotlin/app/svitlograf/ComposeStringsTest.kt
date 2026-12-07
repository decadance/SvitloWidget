package app.svitlograf

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test

/** The Compose resources must say the same thing in both languages. */
class ComposeStringsTest {
    private companion object {
        val STRING = Regex("<string\\s([^>]*)>(.*?)</string>", RegexOption.DOT_MATCHES_ALL)
        val NAME = Regex("name=\"(\\w+)\"")
        val PLACEHOLDER = Regex("%\\d+\\$[sd]")
    }

    @Test fun ukrainianHasEveryEnglishString() {
        assertEquals(english.keys, ukrainian.keys)
    }

    @Test fun placeholdersMatchPerString() {
        english.forEach { (name, text) ->
            assertEquals(name, placeholders(text), placeholders(ukrainian.getValue(name)))
        }
    }

    @Test fun textsUseNoAndroidEscapes() {
        (english + ukrainian).forEach { (name, text) ->
            assertFalse("$name has \\'", text.contains("\\'"))
            assertFalse("$name has %%", text.contains("%%"))
        }
    }

    private val english = strings("values")

    private val ukrainian = strings("values-uk")

    /** The module directory is the working directory of host tests. */
    private fun strings(directory: String): Map<String, String> {
        val file = File("src/commonMain/composeResources/$directory/strings.xml")

        return STRING.findAll(file.readText())
            .filterNot { it.groupValues[1].contains("translatable=\"false\"") }
            .associate { NAME.find(it.groupValues[1])!!.groupValues[1] to it.groupValues[2] }
    }

    private fun placeholders(text: String): List<String> =
        PLACEHOLDER.findAll(text).map { it.value }.toList()
}
