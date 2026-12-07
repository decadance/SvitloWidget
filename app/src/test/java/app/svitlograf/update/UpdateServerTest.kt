package app.svitlograf.update

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import app.svitlograf.BuildConfig
import com.sun.net.httpserver.HttpServer
import java.io.File
import java.net.InetSocketAddress
import java.security.MessageDigest
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** The app against a local copy of the Mac mini's update folder. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class UpdateServerTest {
    @After fun stop() {
        server.stop(0)
        UpdateManager.baseOverride = null
    }

    @Test fun findsDownloadsAndVerifiesNewerVersion() {
        UpdateManager.baseOverride = baseUrl
        latest = manifest(BuildConfig.VERSION_CODE + 1)

        val release = UpdateManager.check(ctx)

        assertNotNull(release)
        assertEquals(release, UpdateManager.available(ctx))

        var lastProgress = 0f
        val downloaded = UpdateManager.download(ctx, release!!) { lastProgress = it }

        assertEquals(1f, lastProgress)
        assertArrayEquals(apk, downloaded.readBytes())
        assertEquals(File(ctx.cacheDir, "updates"), downloaded.parentFile)
    }

    @Test fun ignoresSameVersionAndForgetsStaleOffer() {
        UpdateManager.baseOverride = baseUrl
        latest = manifest(BuildConfig.VERSION_CODE + 1)

        assertNotNull(UpdateManager.check(ctx))

        latest = manifest(BuildConfig.VERSION_CODE)

        assertNull(UpdateManager.check(ctx))
        assertNull(UpdateManager.available(ctx))
    }

    @Test fun rejectsTamperedApk() {
        UpdateManager.baseOverride = baseUrl
        latest = manifest(BuildConfig.VERSION_CODE + 1, sha256 = "0".repeat(64))
        val release = UpdateManager.check(ctx)!!

        val error = runCatching { UpdateManager.download(ctx, release) {} }.exceptionOrNull()

        assertEquals("checksum mismatch", error?.message)
        assertEquals(0, File(ctx.cacheDir, "updates").listFiles()!!.size)
    }

    @Test fun serverDownKeepsQuiet() {
        UpdateManager.baseOverride = "http://127.0.0.1:1/svitlograf"

        assertNull(UpdateManager.check(ctx))
    }

    private val ctx: Context get() = ApplicationProvider.getApplicationContext()
    private val apk = ByteArray(300_000) { (it * 31).toByte() }
    private var latest = ""
    private val server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0).apply {
        createContext("/svitlograf/") { exchange ->
            val path = exchange.requestURI.path.removePrefix("/svitlograf/")
            val body = when (path) {
                "latest.json" -> latest.toByteArray()
                "svitlograf-9.0.0.apk" -> apk
                else -> null
            }

            if (body == null) {
                exchange.sendResponseHeaders(404, -1)
                exchange.close()
                return@createContext
            }

            exchange.sendResponseHeaders(200, body.size.toLong())
            exchange.responseBody.use { it.write(body) }
        }
        start()
    }
    private val baseUrl get() = "http://127.0.0.1:${server.address.port}/svitlograf"

    private fun manifest(versionCode: Int, sha256: String = sha256Hex(apk)) =
        """{"versionCode":$versionCode,"versionName":"9.0.0","file":"svitlograf-9.0.0.apk",""" +
            """"bytes":${apk.size},"sha256":"$sha256","notes":{"en":"x"}}"""

    private fun sha256Hex(bytes: ByteArray) = MessageDigest
        .getInstance("SHA-256")
        .digest(bytes)
        .joinToString("") { "%02x".format(it) }
}
