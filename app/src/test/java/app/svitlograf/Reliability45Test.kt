package app.svitlograf

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.time.LocalDate
import java.net.ConnectException
import java.net.UnknownHostException
import java.net.SocketTimeoutException
import javax.net.ssl.SSLException

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class Reliability45Test {
    private val ctx: Context get() = ApplicationProvider.getApplicationContext()
    private val secret = "QA_Private_712"
    @Test fun networkFailuresKeepOnlyCodes() {
        listOf(ConnectException(secret) to "OFFLINE", UnknownHostException(secret) to "DNS",
            SocketTimeoutException(secret) to "TIMEOUT", SSLException(secret) to "TLS").forEachIndexed { i, (ex, code) ->
            Store.fetch(ctx, 300 + i) { _, _ -> throw ex }
            val report = AppLog.buildReport(ctx)
            assertTrue(report.contains("#"+ (300+i)+" NETWORK "+code))
            assertFalse(report.contains(secret))
        }
    }
    @Test fun workerRetryAndBadPayload() {
        Diagnostics.event(ctx,Diagnostics.Stage.PERIODIC, Diagnostics.Code.START, 370)
        val json = """{"date_today":"DAY","regions":[{}]}""".replace("DAY",LocalDate.now(KYIV).toString())
        Store.fetch(ctx, 370) { _, _ -> Net.Reply(200,json,secret) }
        Diagnostics.event(ctx,Diagnostics.Stage.WORKER,Diagnostics.Code.RETRY,370,value=2)
        SourceHealth.record(ctx,"worker",false,secret,secret)
        val r = ProblemReport.compose(2, "QA", AppLog.buildReport(ctx))
        assertTrue(r.startsWith("Svitlograf / background\n\nQA\n\nApp:"))
        listOf("PERIODIC START","NETWORK OK","PARSER INVALID_REGION","WORKER RETRY").forEach { assertTrue(r.contains("#370 $it")) }
        assertTrue(r.contains("attempt=2"))
        assertFalse(r.contains(secret))
    }
    @Test fun localPreferencesAndLogsStayPrivate() {
        ctx.getSharedPreferences(Prefs.NAME,0).edit().putString("address",secret).apply()
        ctx.getSharedPreferences("diagnostics_v1",0).edit().putString("events",secret).apply()
        ctx.getFileStreamPath("svitlograf.log").writeText("https://example.invalid/$secret\nBearer $secret\njava.io.IOException: $secret")
        assertFalse(AppLog.buildReport(ctx).contains(secret))
        assertEquals("Svitlograf / network\n\nQA",ProblemReport.compose(1, " QA ",null))
        assertEquals("Svitlograf / crash\n\nQA",ProblemReport.compose(5,"QA",null))
    }
    @Test fun structuredWindowStaysBounded() {
        for(i in 1..160) Diagnostics.event(ctx, Diagnostics.Stage.WORKER,Diagnostics.Code.RETRY,i,value=i.toLong())
        val lines=Diagnostics.report(ctx).lines()
        assertEquals(129,lines.size)
        assertTrue(lines[1].contains("#33 WORKER RETRY"))
        assertTrue(lines.last().contains("attempt=160"))
        assertTrue(AppLog.buildReport(ctx).length < 48000)
    }

    @Test fun offlineWorkWaitsAndRepeatedTriggersDoNotPileUp() {
        androidx.work.testing.WorkManagerTestInitHelper.initializeTestWorkManager(
            ctx, androidx.work.Configuration.Builder().setExecutor(androidx.work.testing.SynchronousExecutor()).build()
        )
        val wm=androidx.work.WorkManager.getInstance(ctx)
        repeat(3) { Sync.schedulePeriodic(ctx) }
        repeat(3) { Sync.now(ctx,"widget_request") }
        for (name in listOf("sync","sync_now")) {
            val live=wm.getWorkInfosForUniqueWork(name).get().filterNot { it.state.isFinished }
            assertEquals(1,live.size)
            assertEquals(androidx.work.WorkInfo.State.ENQUEUED,live.single().state)
            assertEquals(androidx.work.NetworkType.CONNECTED, live.single().constraints.requiredNetworkType)
            assertEquals(0,live.single().runAttemptCount)
        }
        assertTrue(wm.getWorkInfosForUniqueWork("sync_now").get().any { "widget_request" in it.tags })
        wm.cancelAllWork().result.get()
    }
}
