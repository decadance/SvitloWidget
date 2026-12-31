package app.svitlograf

import app.svitlograf.Diagnostics.Code as Outcome
import app.svitlograf.Diagnostics.Stage as Step

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.OutOfQuotaPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.Worker
import androidx.work.WorkerParameters
import java.time.LocalDateTime
import java.util.concurrent.TimeUnit

class SyncWorker(ctx: Context, params: WorkerParameters) : Worker(ctx, params) {
    override fun doWork(): Result {
        val ctx = applicationContext
        val trace = Diagnostics.newRun()
        val started = Diagnostics.clock()
        val trigger = when {
            "widget_request" in tags -> Step.WIDGET_REQUEST
            "system_request" in tags -> Step.BOOT
            "foreground_request" in tags -> Step.REQUEST
            else -> Step.PERIODIC
        }
        Diagnostics.event(ctx, trigger, Outcome.START, trace)
        val ok = try {
            Store.sync(ctx, trace)
        } catch (e: Exception) {
            Diagnostics.event(ctx, Step.WORKER, Diagnostics.reason(e), trace, started, runAttemptCount.toLong())
            SourceHealth.record(ctx, "worker", false, "sync")
            throw e
        }
        SourceHealth.record(ctx, "worker", ok, "sync")
        Diagnostics.event(ctx, Step.WORKER, if (ok) Outcome.OK else Outcome.RETRY, trace, started, runAttemptCount.toLong())
        Updates.checkInBackground(ctx)
        return if (ok) Result.success() else Result.retry()
    }
}

object Sync {
    fun onSelection(ctx: Context, place: Place) {
        if (!place.configured) return
        val prefs = Prefs(ctx)
        if (QueueCatalog.missingSchedule(Store.load(ctx), place, java.time.LocalDate.now(KYIV)) ||
            prefs.isStale(place.region, place.group) ||
            place.region in setOf("poltavska-oblast", "dnipro-dnem", "dnipropetrovska-oblast") ||
            place.region == Volyn.ID && System.currentTimeMillis() - prefs.volynFetchedAt > 15 * 60_000
        ) now(ctx)
    }

    private val net = Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build()

    fun schedulePeriodic(ctx: Context) {
        val req = PeriodicWorkRequestBuilder<SyncWorker>(15, TimeUnit.MINUTES)
            .setConstraints(net)
            .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 1, TimeUnit.MINUTES)
            .build()
        WorkManager.getInstance(ctx).enqueueUniquePeriodicWork("sync", ExistingPeriodicWorkPolicy.KEEP, req)
    }

    fun now(ctx: Context, trigger: String = "foreground_request") {
        val req = OneTimeWorkRequestBuilder<SyncWorker>()
            .addTag(trigger)
            .setConstraints(net)
            .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 1, TimeUnit.MINUTES)
            .apply {
                // Below API 31 expedited work needs a foreground notification; plain work is fine there.
                if (Build.VERSION.SDK_INT >= 31) setExpedited(OutOfQuotaPolicy.RUN_AS_NON_EXPEDITED_WORK_REQUEST)
            }
            .build()
        WorkManager.getInstance(ctx).enqueueUniqueWork("sync_now", ExistingWorkPolicy.REPLACE, req)
    }
}

object Alarms {
    const val ACTION_TICK = "app.svitlograf.TICK"
    const val ACTION_REMIND = "app.svitlograf.REMIND"
    private const val EXTRA_START = "start"
    private const val EXTRA_KEY = "key"
    private const val REMIND_BASE = 10_000

    private fun pi(ctx: Context, code: Int, action: String, key: String? = null, start: Long = 0) = PendingIntent.getBroadcast(
        ctx, code,
        Intent(ctx, AlarmReceiver::class.java).setAction(action).putExtra(EXTRA_KEY, key).putExtra(EXTRA_START, start),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
    )

    fun canExact(ctx: Context): Boolean =
        Build.VERSION.SDK_INT < 31 || ctx.getSystemService(AlarmManager::class.java).canScheduleExactAlarms()

    private fun at(ctx: Context, time: LocalDateTime, pi: PendingIntent) {
        val am = ctx.getSystemService(AlarmManager::class.java)
        val ms = time.atZone(KYIV).toInstant().toEpochMilli()
        if (canExact(ctx)) {
            try {
                am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, ms, pi)
                return
            } catch (_: SecurityException) {
            }
        }
        am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, ms, pi)
    }

    fun reschedule(ctx: Context) {
        val prefs = Prefs(ctx)
        val feed = Store.load(ctx)
        val now = LocalDateTime.now(KYIV)
        val am = ctx.getSystemService(AlarmManager::class.java)
        val places = prefs.places

        // Widget refresh at the earliest on/off switch of any place, or at midnight.
        val midnight = now.toLocalDate().plusDays(1).atStartOfDay().plusSeconds(5)
        val switches = places.mapNotNull { Snapshot.build(feed?.region(it.region), it.group, now).nextChange?.plusSeconds(1) }
        // While a live notification is shown, move its progress bar every 5 minutes.
        val live = if (prefs.liveIds.isNotEmpty()) listOf(now.plusMinutes(5)) else emptyList()
        val debug = (if (BuildConfig.DEBUG) prefs.debugOutage else null)
            ?.let { listOf(it.start, it.end) }.orEmpty().map { it.plusSeconds(1) }.filter { it.isAfter(now) }
        // WorkManager may not run offline. Expire the schedule and the last successful channel check.
        val clock = System.currentTimeMillis()
        val expiry = places.filter { it.configured }.flatMap { p ->
            val feedExpiry = prefs.fetchedAt(p.region, p.group) + STALE_MS
            val channel = Svitlobot.state(ctx, p.channel)?.let { Facts.expiresAt(it) }
            val house = if (p.address?.consented == true) Dtek.state(ctx, p.id)?.checkedAt?.plus(Dtek.FRESH_MS) else null
            listOfNotNull(feedExpiry, channel, house).filter { it > clock }.map {
                java.time.Instant.ofEpochMilli(it + 1_000L).atZone(KYIV).toLocalDateTime()
            }
        }
        val quiet = if (prefs.liveUpdates) Quiet.read(ctx).nextBoundary(java.time.ZonedDateTime.now()) else null
        at(ctx, (switches + expiry + live + debug + listOfNotNull(quiet) + midnight).min(), pi(ctx, 1, ACTION_TICK))

        // One reminder alarm per followed schedule, keyed by the smallest place id that follows it.
        val active = mutableSetOf<Int>()
        for (s in Schedules.followed(places) { it.notifyBefore }) {
            val code = REMIND_BASE + s.places.minOf { it.id }
            val region = feed?.region(s.region) ?: continue
            if (prefs.warning(region, s.group) != null) continue
            val next = Logic.intervals(region.days(s.group)).firstOrNull { it.start.isAfter(now) } ?: continue
            val startMs = next.start.atZone(KYIV).toInstant().toEpochMilli()
            if (prefs.lastReminded(s.key) == startMs) continue
            val fireAt = next.start.minusMinutes(prefs.minutesBefore.toLong()).let { if (it.isBefore(now)) now.plusSeconds(2) else it }
            at(ctx, fireAt, pi(ctx, code, ACTION_REMIND, s.key, startMs))
            active += code
        }
        (prefs.reminderCodes - active).forEach { am.cancel(pi(ctx, it, ACTION_REMIND)) }
        prefs.reminderCodes = active
    }

    internal fun reminderMinutes(remaining: Long, lead: Int): Long? =
        if (remaining in 1..lead * 60_000L) (remaining + 59_999) / 60_000 else null

    fun onRemind(ctx: Context, intent: Intent) {
        val prefs = Prefs(ctx)
        val key = intent.getStringExtra(EXTRA_KEY) ?: return
        val startMs = intent.getLongExtra(EXTRA_START, 0)
        val places = prefs.places
        val s = Schedules.followed(places) { it.notifyBefore }.firstOrNull { it.key == key } ?: return
        if (prefs.lastReminded(key) == startMs) return
        // Only remind if the outage is still in the current schedule.
        val region = Store.load(ctx)?.region(s.region) ?: return
        if (prefs.warning(region, s.group) != null) {
            Diagnostics.event(ctx, Step.ALARM, Outcome.STALE)
            return
        }
        val iv = Logic.intervals(region.days(s.group))
            .firstOrNull { it.start.atZone(KYIV).toInstant().toEpochMilli() == startMs } ?: return
        val mins = reminderMinutes(startMs - System.currentTimeMillis(), prefs.minutesBefore) ?: return
        // Consume suppressed reminders too: reschedule() would otherwise retry every two seconds.
        prefs.setLastReminded(key, startMs)
        val eligible = s.matching(ctx, Power.ON)
        val sent = eligible != null && Notifier.reminder(ctx, eligible, iv, mins, places.size > 1)
        Diagnostics.event(ctx, Step.ALARM, if (sent) Outcome.OK else Outcome.SUPPRESSED)
    }
}

class AlarmReceiver : BroadcastReceiver() {
    override fun onReceive(ctx: Context, intent: Intent) {
        val pending = goAsync()
        executor.execute {
            try {
                handle(ctx.applicationContext, intent)
            } finally {
                pending?.finish()
            }
        }
    }

    private fun handle(ctx: Context, intent: Intent) {
        when (intent.action) {
            Alarms.ACTION_REMIND -> Alarms.onRemind(ctx, intent)
            Live.ACTION_DISMISS -> Live.onDismiss(ctx, intent)
            Intent.ACTION_BOOT_COMPLETED, Intent.ACTION_MY_PACKAGE_REPLACED,
            Intent.ACTION_TIME_CHANGED, Intent.ACTION_TIMEZONE_CHANGED -> {
                Sync.schedulePeriodic(ctx)
                Sync.now(ctx, "system_request")
            }
        }
        Widget.updateAll(ctx)
        Live.refresh(ctx)
        Shortcuts.update(ctx)
        Alarms.reschedule(ctx)
    }

    companion object {
        private val executor = java.util.concurrent.Executors.newSingleThreadExecutor()
    }
}
