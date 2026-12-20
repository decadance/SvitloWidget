package app.svitlograf

import android.content.Context
import android.content.Intent
import android.os.Build
import java.io.File
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter

/**
 * Lightweight local log and crash recorder stored in filesDir/svitlograf.log.
 * No third-party SDKs, no automatic uploads: the user shares the text report manually from Settings.
 */
object AppLog {
    private const val FILE_NAME = "svitlograf.log"
    private const val CRASH_FLAG = "log_has_crash"
    private const val MAX_BYTES = 256 * 1024L
    private const val SHARE_CHARS = 32_000
    private val fmt = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss.SSS")
    private val lock = Any()
    @Volatile private var installed = false

    fun install(context: Context) {
        val ctx = context.applicationContext
        if (installed) return
        installed = true
        val prev = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, throwable ->
            runCatching {
                val frames = generateSequence(throwable) { it.cause }.take(6).joinToString("\n") { error ->
                    error.javaClass.name + "\n" + error.stackTrace.take(64).joinToString("\n") { "\tat $it" }
                }
                writeSync(ctx, "CRASH", "App", frames)
                ctx.getSharedPreferences(Prefs.NAME, Context.MODE_PRIVATE).edit().putBoolean(CRASH_FLAG, true).commit()
            }
            prev?.uncaughtException(thread, throwable)
        }
        runCatching { writeSync(ctx, "I", "App", "Start ${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE}) ${BuildConfig.FLAVOR}/${BuildConfig.BUILD_TYPE}") }
    }

    fun hasCrash(context: Context): Boolean =
        context.getSharedPreferences(Prefs.NAME, Context.MODE_PRIVATE).getBoolean(CRASH_FLAG, false)

    fun clearCrashFlag(context: Context) {
        context.getSharedPreferences(Prefs.NAME, Context.MODE_PRIVATE).edit().putBoolean(CRASH_FLAG, false).apply()
    }

    fun share(context: Context) {
        val text = buildReport(context)
        val intent = Intent(Intent.ACTION_SEND)
            .setType("text/plain")
            .putExtra(Intent.EXTRA_SUBJECT, "Svitlograf ${BuildConfig.VERSION_NAME} log")
            .putExtra(Intent.EXTRA_TEXT, text)
        context.startActivity(Intent.createChooser(intent, context.getString(R.string.v2_log_send)))
        clearCrashFlag(context)
    }

    fun buildReport(context: Context): String {
        val file = File(context.filesDir, FILE_NAME)
        val tail = synchronized(lock) {
            if (!file.exists()) "(log is empty)"
            else file.readText().let { if (it.length > SHARE_CHARS) "…\n" + it.takeLast(SHARE_CHARS) else it }
        }
        return "${deviceHeader(context)}\n\n${safeLog(tail)}"
    }

    // Also filter reports written by older builds.
    private val safeLine = Regex("""(?:[\d :.\-]+\[(?:I/App] Start [\w./ -]+|CRASH/App])|[\w.$]+(?:Exception|Error)|\s*at [\w.$<>]+\([\w. :$-]+\))""")
    internal fun safeLog(raw: String) = raw.lineSequence().filter { safeLine.matches(it) }.joinToString("\n").ifEmpty { "(log is empty)" }

    private fun deviceHeader(context: Context): String {
        val cfg = context.resources.configuration
        return buildString {
            append("App: ${context.packageName} ${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE}) ${BuildConfig.FLAVOR}/${BuildConfig.BUILD_TYPE}\n")
            append("Device: ${Build.MANUFACTURER} ${Build.MODEL} (Android ${Build.VERSION.RELEASE}, SDK ${Build.VERSION.SDK_INT})\n")
            append("Window: ${cfg.screenWidthDp}x${cfg.screenHeightDp}dp, sw=${cfg.smallestScreenWidthDp}dp, font=${cfg.fontScale}, orient=${cfg.orientation}")
        }
    }

    private fun writeSync(context: Context, level: String, tag: String, msg: String) {
        synchronized(lock) {
            val file = File(context.filesDir, FILE_NAME)
            if (file.exists() && file.length() > MAX_BYTES) {
                val kept = runCatching { file.readText().takeLast((MAX_BYTES / 2).toInt()) }.getOrDefault("")
                file.writeText(kept)
            }
            val line = "${LocalDateTime.now().format(fmt)} [$level/$tag] $msg\n"
            file.appendText(line)
        }
    }
}
