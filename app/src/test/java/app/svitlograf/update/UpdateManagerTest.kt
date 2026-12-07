package app.svitlograf.update

import app.svitlograf.model.Release
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class UpdateManagerTest {
    @Test fun parsesSleepHubStyleManifest() {
        val release = Release.parse(json)

        assertEquals(3, release.versionCode)
        assertEquals("Нове", release.notes("uk"))
        assertEquals("New", release.notes("de"))
        assertEquals(release, Release.parse(release.toJson()))
    }

    @Test fun comparesVersionCodes() {
        val release = Release.parse(json)

        assertTrue(UpdateManager.isNewer(release, current = 2))
        assertFalse(UpdateManager.isNewer(release, current = 3))
    }

    @Test fun rejectsPathsInFileName() {
        assertThrows(IllegalArgumentException::class.java) {
            Release.parse(json.replace("svitlograf-1.2.0.apk", "../evil.apk"))
        }
    }

    @Test fun verifiesSizeAndChecksum() {
        val release = Release.parse(json)
        val genuine = File.createTempFile("upd", ".apk").apply { writeText("hello") }

        UpdateManager.verify(genuine, release)

        val tampered = File.createTempFile("upd", ".apk").apply { writeText("hellO") }

        assertThrows(IllegalStateException::class.java) { UpdateManager.verify(tampered, release) }
        assertFalse(tampered.exists())
    }

    private val json = """
        {"versionCode": 3, "versionName": "1.2.0", "file": "svitlograf-1.2.0.apk", "bytes": 5,
         "sha256": "2CF24DBA5FB0A30E26E83B2AC5B9E29E1B161E5C1FA7425E73043362938B9824",
         "notes": {"en": "New", "uk": "Нове"}, "publishedAt": "2026-11-06T12:00:00+00:00"}
    """.trimIndent()
}
