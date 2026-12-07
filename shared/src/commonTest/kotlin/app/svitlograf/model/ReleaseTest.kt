package app.svitlograf.model

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNull

class ReleaseTest {
    @Test fun parsesAllFieldsAndIgnoresUnknownKeys() {
        val release = Release.parse(
            """
            {"versionCode": 13, "versionName": "1.3.0", "file": "svitlograf-1.3.0.apk",
             "bytes": 4200000, "sha256": "ab", "publishedAt": "2026-12-01",
             "notes": {"en": "New", "uk": "Нове"}}
            """,
        )

        assertEquals(13, release.versionCode)
        assertEquals("1.3.0", release.versionName)
        assertEquals("svitlograf-1.3.0.apk", release.file)
        assertEquals(4_200_000L, release.bytes)
        assertEquals(mapOf("en" to "New", "uk" to "Нове"), release.notes)
    }

    @Test fun notesAreOptional() {
        val release = Release.parse(release(sha256 = "ab"))

        assertEquals(emptyMap(), release.notes)
        assertNull(release.notes("uk"))
    }

    @Test fun uppercaseChecksumIsLowercased() {
        assertEquals("abcdef", Release.parse(release(sha256 = "ABCDEF")).sha256)
    }

    @Test fun fileNameMustBeAPlainApk() {
        assertFailsWith<IllegalArgumentException> {
            Release.parse(release(file = "../evil.apk"))
        }
        assertFailsWith<IllegalArgumentException> {
            Release.parse(release(file = "update.zip"))
        }
    }

    @Test fun missingKeysAreRejected() {
        assertFailsWith<IllegalArgumentException> {
            Release.parse("""{"versionCode": 1, "file": "a.apk"}""")
        }
        assertFailsWith<IllegalArgumentException> { Release.parse("{") }
    }

    @Test fun toJsonParsesBackToTheSameRelease() {
        val release = Release.parse(
            """
            {"versionCode": 7, "versionName": "1.2.1", "file": "a.apk", "bytes": 5, "sha256": "ab",
             "notes": {"en": "Fixes"}}
            """,
        )

        assertEquals(release, Release.parse(release.toJson()))
    }

    private fun release(file: String = "a.apk", sha256: String = "ab"): String =
        """{"versionCode": 1, "versionName": "1.0", "file": "$file", "bytes": 5,""" +
            """ "sha256": "$sha256"}"""
}
