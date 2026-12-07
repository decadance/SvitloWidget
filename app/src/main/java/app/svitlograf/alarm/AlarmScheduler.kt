package app.svitlograf.alarm

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import app.svitlograf.AlarmReceiver
import app.svitlograf.BuildConfig
import app.svitlograf.alert.ReminderPlanner
import app.svitlograf.model.Feed
import app.svitlograf.model.FollowedSchedule
import app.svitlograf.model.Place
import app.svitlograf.model.PowerSnapshot
import app.svitlograf.notification.Notifier
import app.svitlograf.schedule.ScheduleCalculator
import app.svitlograf.storage.FeedStorage
import app.svitlograf.storage.PreferenceStorage
import java.time.LocalDateTime
import kotlinx.datetime.toJavaLocalDateTime
import kotlinx.datetime.toJavaZoneId
import kotlinx.datetime.toKotlinLocalDateTime

/** Exact alarms: a widget tick at each on/off switch, and a reminder before each outage. */
object AlarmScheduler {
    const val ACTION_TICK = "app.svitlograf.TICK"
    const val ACTION_REMIND = "app.svitlograf.REMIND"

    fun canScheduleExact(ctx: Context): Boolean =
        Build.VERSION.SDK_INT < Build.VERSION_CODES.S ||
            ctx.getSystemService(AlarmManager::class.java).canScheduleExactAlarms()

    fun reschedule(ctx: Context) {
        val prefs = PreferenceStorage(ctx)
        val feed = FeedStorage(ctx).load()
        val now = ScheduleCalculator.now().toJavaLocalDateTime()
        val places = prefs.places

        scheduleWidgetTick(ctx, prefs, feed, places, now)
        scheduleReminders(ctx, prefs, feed, places, now)
    }

    fun onRemind(ctx: Context, intent: Intent) {
        val prefs = PreferenceStorage(ctx)
        val scheduleKey = intent.getStringExtra(EXTRA_KEY) ?: return
        val startMs = intent.getLongExtra(EXTRA_START, 0)
        if (prefs.lastReminded(scheduleKey) == startMs) return

        val places = prefs.places
        val upcoming = ReminderPlanner.findOutage(
            places,
            FeedStorage(ctx).load(),
            scheduleKey,
            startMs,
        ) ?: return
        val minutesLeft = ReminderPlanner.minutesLeft(
            ScheduleCalculator.now(),
            upcoming.interval.start,
            prefs.minutesBefore,
        )

        Notifier.reminder(
            ctx,
            upcoming.schedule,
            upcoming.interval,
            minutesLeft,
            manyPlaces = places.size > 1,
        )
        prefs.setLastReminded(scheduleKey, startMs)
    }

    private const val EXTRA_START = "start"
    private const val EXTRA_KEY = "key"
    private const val TICK_REQUEST = 1
    private const val REMIND_REQUEST_BASE = 10_000
    private const val MIDNIGHT_DELAY_S = 5L
    private const val LATE_DELAY_S = 2L
    private const val LIVE_TICK_MINUTES = 5L

    /**
     * Widget refresh at the earliest on/off switch of any place, or just after midnight. While a
     * live countdown is shown it also comes every few minutes, to move its progress; in debug
     * builds the fake outage's start and end are ticks too.
     */
    private fun scheduleWidgetTick(
        ctx: Context,
        prefs: PreferenceStorage,
        feed: Feed?,
        places: List<Place>,
        now: LocalDateTime,
    ) {
        val midnight = now
            .toLocalDate()
            .plusDays(1)
            .atStartOfDay()
            .plusSeconds(MIDNIGHT_DELAY_S)
        val switches = places.mapNotNull { place ->
            PowerSnapshot
                .build(feed?.region(place.region), place.group, now.toKotlinLocalDateTime())
                .nextChange
                ?.toJavaLocalDateTime()
                ?.plusSeconds(1)
        }

        val liveTick = now.plusMinutes(LIVE_TICK_MINUTES).takeIf {
            prefs.liveNotificationIds.isNotEmpty()
        }
        val debugTicks = debugOutageTicks(prefs).filter { it.isAfter(now) }
        val ticks = switches + midnight + debugTicks + listOfNotNull(liveTick)

        setAlarm(ctx, ticks.min(), pendingIntent(ctx, TICK_REQUEST, ACTION_TICK))
    }

    /** The fake outage's start and just after its end; debug builds only. */
    private fun debugOutageTicks(prefs: PreferenceStorage): List<LocalDateTime> {
        val outage = prefs.debugOutage?.takeIf { BuildConfig.DEBUG } ?: return emptyList()

        return listOf(outage.start, outage.end).map {
            it.toJavaLocalDateTime().plusSeconds(1)
        }
    }

    /** One reminder alarm per followed schedule, keyed by the smallest place id that follows it. */
    private fun scheduleReminders(
        ctx: Context,
        prefs: PreferenceStorage,
        feed: Feed?,
        places: List<Place>,
        now: LocalDateTime,
    ) {
        val alarmManager = ctx.getSystemService(AlarmManager::class.java)
        val activeCodes = mutableSetOf<Int>()

        for (schedule in FollowedSchedule.from(places) { it.notifyBefore }) {
            val start = nextOutageStart(feed, schedule, now) ?: continue
            val startMs = epochMillis(start)
            if (prefs.lastReminded(schedule.key) == startMs) continue

            val requestCode = REMIND_REQUEST_BASE + schedule.firstPlaceId
            val remindAt = start.minusMinutes(prefs.minutesBefore.toLong())
            val fireAt = if (remindAt.isBefore(now)) now.plusSeconds(LATE_DELAY_S) else remindAt

            setAlarm(
                ctx,
                fireAt,
                pendingIntent(ctx, requestCode, ACTION_REMIND, schedule.key, startMs),
            )
            activeCodes += requestCode
        }

        (prefs.reminderCodes - activeCodes).forEach {
            alarmManager.cancel(pendingIntent(ctx, it, ACTION_REMIND))
        }
        prefs.reminderCodes = activeCodes
    }

    /** The next outage start to remind about; none while the region is in emergency mode. */
    private fun nextOutageStart(
        feed: Feed?,
        schedule: FollowedSchedule,
        now: LocalDateTime,
    ): LocalDateTime? =
        ReminderPlanner
            .nextOutageStart(feed, schedule, now.toKotlinLocalDateTime())
            ?.toJavaLocalDateTime()

    private fun setAlarm(ctx: Context, time: LocalDateTime, operation: PendingIntent) {
        val alarmManager = ctx.getSystemService(AlarmManager::class.java)
        val timeMs = epochMillis(time)

        if (canScheduleExact(ctx)) {
            try {
                alarmManager.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, timeMs, operation)
                return
            } catch (_: SecurityException) {
                // Exact alarm permission revoked meanwhile: fall back to an inexact alarm.
            }
        }

        alarmManager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, timeMs, operation)
    }

    private fun epochMillis(kyivTime: LocalDateTime): Long =
        kyivTime.atZone(ScheduleCalculator.KYIV.toJavaZoneId()).toInstant().toEpochMilli()

    private fun pendingIntent(
        ctx: Context,
        requestCode: Int,
        action: String,
        scheduleKey: String? = null,
        startMs: Long = 0,
    ) =
        PendingIntent.getBroadcast(
            ctx,
            requestCode,
            Intent(ctx, AlarmReceiver::class.java)
                .setAction(action)
                .putExtra(EXTRA_KEY, scheduleKey)
                .putExtra(EXTRA_START, startMs),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
}
