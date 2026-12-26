package app.svitlograf

import android.content.Context
import com.google.android.gms.tasks.Tasks
import com.google.firebase.FirebaseApp
import com.google.firebase.FirebaseOptions
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.crashlytics.FirebaseCrashlytics
import com.google.firebase.perf.FirebasePerformance
import java.net.HttpURLConnection
import java.net.URL
import java.util.UUID
import java.util.concurrent.CompletableFuture
import java.util.concurrent.TimeUnit
import kotlin.concurrent.thread

internal object CloudReports {
    const val available = true
    private const val NAME = "report-inbox"
    private const val CONSENT = "firebase_telemetry_v1"
    private fun prefs(ctx: Context) = ctx.getSharedPreferences("diagnostics_v1", 0)
    fun enabled(ctx: Context) = prefs(ctx).getBoolean(CONSENT, false)

    private val startup = CompletableFuture<Boolean>()

    fun resumeMonitoring(ctx: Context) {
        if (!enabled(ctx)) {
            startup.complete(false)
            return
        }
        val app = ctx.applicationContext
        thread(name = "Svitlograf-monitor") {
            // A queued startup must never turn monitoring back on after revocation.
            val ready = synchronized(this) { enabled(app) && enable(app, true) }
            startup.complete(ready)
        }
    }

    @Synchronized
    fun enable(ctx: Context, value: Boolean): Boolean {
        val app = ctx.applicationContext
        if (!value) prefs(app).edit().putBoolean(CONSENT, false).apply()
        return runCatching {
            if (value) {
                checkNotNull(FirebaseApp.initializeApp(app))
            } else if (FirebaseApp.getApps(app).none { it.name == FirebaseApp.DEFAULT_APP_NAME }) {
                return true
            }
            FirebaseCrashlytics.getInstance().setCrashlyticsCollectionEnabled(value)
            FirebasePerformance.getInstance().isPerformanceCollectionEnabled = value
            prefs(app).edit().putBoolean(CONSENT, value).apply()
            true
        }.getOrDefault(false)
    }

    // Manual Firebase initialization can skip the SDK startup trace. Time the first home draw separately.
    private val firstHome = java.util.concurrent.atomic.AtomicBoolean(true)

    fun beginHomeDraw(ctx: Context): (() -> Unit)? {
        if (!firstHome.getAndSet(false) || !enabled(ctx)) return null
        val start = android.os.Process.getStartElapsedRealtime()
        if (android.os.SystemClock.elapsedRealtime() - start !in 0L..10_000L) return null
        val opened = android.os.SystemClock.elapsedRealtime()
        val trace = startup.thenApply { ready ->
            if (ready && enabled(ctx)) runCatching {
                FirebasePerformance.getInstance().newTrace("home_first_draw").apply { start() }
            }.getOrNull() else null
        }
        return {
            val drawn = android.os.SystemClock.elapsedRealtime()
            val elapsed = drawn - start
            // Never wait for the SDK on a frame. The counters include any setup overlap.
            trace.thenAccept { sample ->
                if (sample != null && enabled(ctx) && elapsed in 1L..30_000L) runCatching {
                    sample.putMetric("process_to_home_ms", elapsed)
                    sample.putMetric("home_layout_ms", drawn - opened)
                    sample.stop()
                }
            }
            Unit
        }
    }

    // A separate Firebase app keeps manual reports independent of default telemetry initialization.
    private fun guest(ctx: Context): FirebaseAuth {
        val opts = checkNotNull(FirebaseOptions.fromResource(ctx))
        check(opts.projectId == ReportPayload.PROJECT)
        val app = FirebaseApp.getApps(ctx).firstOrNull { it.name == NAME }
            ?: FirebaseApp.initializeApp(ctx, opts, NAME)
        return FirebaseAuth.getInstance(app)
    }

    /** Called only from the report preview, on a single background thread. No automatic upload queue. */
    fun send(ctx: Context, category: Int, body: String): Int {
        val auth = guest(ctx.applicationContext)
        val user = auth.currentUser ?: Tasks.await(auth.signInAnonymously(), 18, TimeUnit.SECONDS).user ?: return 0
        check(user.isAnonymous)
        val token = Tasks.await(user.getIdToken(false), 15, TimeUnit.SECONDS).token ?: return 0
        val variant = if (ctx.packageName.endsWith(".proto")) "proto" else BuildConfig.FLAVOR
        val id = UUID.randomUUID().toString().replace("-", "")
        val payload = ReportPayload.commit(user.uid, id, variant, category, body).toByteArray()
        val conn = URL(ReportPayload.ENDPOINT).openConnection() as HttpURLConnection
        return try {
            conn.instanceFollowRedirects = false
            conn.connectTimeout = 8_000
            conn.readTimeout = 15_000
            conn.requestMethod = "POST"
            conn.doOutput = true
            conn.setRequestProperty("Authorization", "Bearer $token")
            conn.setRequestProperty("Content-Type", "application/json; charset=utf-8")
            conn.setFixedLengthStreamingMode(payload.size)
            conn.outputStream.use { it.write(payload) }
            val code = conn.responseCode
            if (code == 200) {
                val reply = conn.inputStream.bufferedReader().use { it.readText() }
                if (ReportPayload.confirmed(code, reply)) 200 else 0
            } else code
        } finally {
            conn.disconnect()
        }
    }
}
