package app.svitlograf.update

import android.content.Context
import android.util.Log
import app.svitlograf.BuildConfig
import app.svitlograf.model.Release
import app.svitlograf.notification.Notifier
import app.svitlograf.storage.PreferenceStorage
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest
import java.util.concurrent.TimeUnit

/**
 * Self-updates for the GitHub build: the Mac mini serves `latest.json` and the APKs next to it
 * (same scheme as Sleep Hub). The Play build has no update URL, so all of this is off there.
 */
object UpdateManager {
    val enabled: Boolean get() = configuredUrl.isNotEmpty()

    /** Tests point this at a local server. */
    internal var baseOverride: String? = null

    fun isNewer(release: Release, current: Int = BuildConfig.VERSION_CODE) =
        release.versionCode > current

    /** The newer release already found, if any. */
    fun available(ctx: Context): Release? {
        val stored = PreferenceStorage(ctx).availableUpdate ?: return null
        val release = runCatching { Release.parse(stored) }.getOrNull()

        return release?.takeIf { isNewer(it) }
    }

    /**
     * Network call; returns a newer release or null and remembers the result.
     * Never throws on network or feed errors: then it logs and returns the last known one.
     */
    fun check(ctx: Context): Release? {
        if (!enabled) return null

        return try {
            val connection = openLatestConnection()
            PreferenceStorage(ctx).updateCheckedAt = System.currentTimeMillis()

            val latest = readLatest(connection) ?: return available(ctx)
            remember(ctx, latest)
        } catch (e: IOException) {
            lastKnownAfterFailure(ctx, e)
        } catch (e: IllegalArgumentException) {
            lastKnownAfterFailure(ctx, e)
        } catch (e: SecurityException) {
            // Thrown when the network is blocked for the app, e.g. by a firewall.
            lastKnownAfterFailure(ctx, e)
        }
    }

    /** From the background worker: at most every 6 h, notify once per version. */
    fun checkInBackground(ctx: Context) {
        if (!enabled) return

        val prefs = PreferenceStorage(ctx)
        if (System.currentTimeMillis() - prefs.updateCheckedAt < BACKGROUND_CHECK_EVERY_MS) return

        val release = check(ctx) ?: return
        if (prefs.updateNotified != release.versionCode) {
            Notifier.updateAvailable(ctx, release.versionName)
            prefs.updateNotified = release.versionCode
        }
    }

    fun dueForCheck(ctx: Context) =
        enabled &&
            System.currentTimeMillis() - PreferenceStorage(ctx).updateCheckedAt >
            FOREGROUND_CHECK_EVERY_MS

    /**
     * Downloads the APK into cache/updates, checking size and SHA-256. Blocking; call off the main
     * thread.
     */
    fun download(ctx: Context, release: Release, onProgress: (Float) -> Unit): File {
        val dir = updatesDir(ctx, keep = release.file)
        val target = File(dir, release.file)
        if (isDownloaded(target, release)) return target.also { onProgress(1f) }

        val part = File(dir, release.file + PART_SUFFIX)

        try {
            fetchApk(release, part, onProgress)
            verify(part, release)
            if (!part.renameTo(target)) part.copyTo(target, overwrite = true)

            return target
        } finally {
            part.delete()
        }
    }

    fun verify(apk: File, release: Release) {
        if (apk.length() != release.bytes) {
            apk.delete()
            error("size ${apk.length()} != ${release.bytes}")
        }

        if (sha256(apk) != release.sha256) {
            apk.delete()
            error("checksum mismatch")
        }
    }

    fun sha256(file: File): String {
        val digest = MessageDigest.getInstance("SHA-256")

        file.inputStream().use { input ->
            val buffer = ByteArray(BUFFER_BYTES)
            while (true) {
                val count = input.read(buffer)
                if (count < 0) break
                digest.update(buffer, 0, count)
            }
        }

        return digest.digest().toHexString()
    }

    private const val TAG = "UpdateManager"
    private const val PART_SUFFIX = ".part"
    private const val UPDATES_DIR = "updates"
    private const val CONNECT_TIMEOUT_MS = 15_000
    private const val READ_TIMEOUT_MS = 20_000
    private const val DOWNLOAD_READ_TIMEOUT_MS = 30_000
    private const val BUFFER_BYTES = 64 * 1024
    private const val PERCENT = 100

    private val BACKGROUND_CHECK_EVERY_MS = TimeUnit.HOURS.toMillis(6)
    private val FOREGROUND_CHECK_EVERY_MS = TimeUnit.MINUTES.toMillis(30)
    private val configuredUrl: String get() = baseOverride ?: BuildConfig.UPDATES_URL
    private val base: String get() = configuredUrl.trimEnd('/')

    /** An uncached request for `latest.json`; the timestamp defeats caching proxies too. */
    private fun openLatestConnection(): HttpURLConnection =
        openConnection("$base/latest.json?t=${System.currentTimeMillis()}", READ_TIMEOUT_MS).apply {
            useCaches = false
            setRequestProperty("Cache-Control", "no-cache")
        }

    /** Reads `latest.json` from [connection]; null when the server answers anything but 200. */
    private fun readLatest(connection: HttpURLConnection): Release? =
        try {
            if (connection.responseCode != HttpURLConnection.HTTP_OK) {
                null
            } else {
                Release.parse(connection.inputStream.bufferedReader().use { it.readText() })
            }
        } finally {
            connection.disconnect()
        }

    /**
     * Remembers [latest] as the pending update if it is newer than this build, and returns it only
     * then.
     */
    private fun remember(ctx: Context, latest: Release): Release? {
        val newer = latest.takeIf { isNewer(it) }
        PreferenceStorage(ctx).availableUpdate = newer?.toJson()

        return newer
    }

    private fun lastKnownAfterFailure(ctx: Context, error: Exception): Release? {
        Log.w(TAG, "Update check failed", error)

        return available(ctx)
    }

    /**
     * cache/updates, cleared of everything but [keep] (a finished download of the same release).
     */
    private fun updatesDir(ctx: Context, keep: String): File {
        val dir = File(ctx.cacheDir, UPDATES_DIR).apply { mkdirs() }
        dir.listFiles()?.filter { it.name != keep }?.forEach { it.delete() }

        return dir
    }

    private fun isDownloaded(target: File, release: Release) =
        target.exists() && target.length() == release.bytes && sha256(target) == release.sha256

    private fun fetchApk(release: Release, part: File, onProgress: (Float) -> Unit) {
        val connection = openConnection("$base/${release.file}", DOWNLOAD_READ_TIMEOUT_MS)

        try {
            val status = connection.responseCode
            if (status != HttpURLConnection.HTTP_OK) error("HTTP $status")

            connection.inputStream.use { input ->
                part.outputStream().use { output -> copy(input, output, release.bytes, onProgress) }
            }
        } finally {
            connection.disconnect()
        }
    }

    private fun openConnection(url: String, readTimeoutMs: Int): HttpURLConnection =
        (URL(url).openConnection() as HttpURLConnection).apply {
            connectTimeout = CONNECT_TIMEOUT_MS
            readTimeout = readTimeoutMs
            setRequestProperty("User-Agent", "svitlograf-android/${BuildConfig.VERSION_NAME}")
        }

    /** Copies the stream, reporting progress once per percent. */
    private fun copy(
        input: InputStream,
        output: OutputStream,
        total: Long,
        onProgress: (Float) -> Unit,
    ) {
        val buffer = ByteArray(BUFFER_BYTES)
        var copied = 0L
        var lastPercent = -1

        while (true) {
            val count = input.read(buffer)
            if (count < 0) break
            output.write(buffer, 0, count)
            copied += count

            val share = (copied.toFloat() / total).coerceAtMost(1f)
            val percent = (share * PERCENT).toInt()
            if (percent != lastPercent) {
                lastPercent = percent
                onProgress(share)
            }
        }

        if (lastPercent < PERCENT) onProgress(1f)
    }
}
