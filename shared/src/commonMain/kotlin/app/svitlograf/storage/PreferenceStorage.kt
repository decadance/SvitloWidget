package app.svitlograf.storage

import app.svitlograf.model.ChannelState
import app.svitlograf.model.Feed
import app.svitlograf.model.Interval
import app.svitlograf.model.Place
import app.svitlograf.schedule.ScheduleCalculator
import com.russhwolf.settings.ObservableSettings
import com.russhwolf.settings.SettingsListener
import kotlinx.datetime.LocalDate
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put

/**
 * Everything the app keeps in its preferences: addresses, widget bindings, settings and
 * notification state.
 */
class PreferenceStorage(
    private val settings: ObservableSettings,
    /**
     * Reads the integers a string set under the given legacy key held (`reminder_codes`,
     * `live_ids`), for the one-time migrations.
     */
    private val legacyIntSet: (key: String) -> Set<Int> = { emptySet() },
) {
    companion object {
        const val NAME = "svitlograf"

        /** Reminder lead times the user can pick for [minutesBefore], minutes. */
        val MINUTES_BEFORE_CHOICES = listOf(5, 10, 15, 30, 60)
        const val DEFAULT_MINUTES_BEFORE = 15

        /** The key the string set of reminder codes used; settings can't hold sets. */
        internal const val LEGACY_REMINDER_CODES = "reminder_codes"

        /** The key the string set of live notification ids used. */
        internal const val LEGACY_LIVE_IDS = "live_ids"

        private const val PLACES = "places"
        private const val NEXT_PLACE_ID = "next_place_id"
        private const val SELECTED_PLACE = "selected_place"
        private const val LANGUAGE = "language"
        private const val OLD_PREVIEW_KEY = "preview_key"
        private const val MINUTES_BEFORE = "minutes_before"
        private const val FETCHED_AT = "fetched_at"
        private const val LAST_ERROR = "last_error"
        private const val ETAG = "etag"
        private const val REMINDER_CODES = "reminder_code_list"
        private const val LIVE_UPDATES = "live_updates"
        private const val LIVE_IDS = "live_id_list"
        private const val LIVE_DISMISSED_PREFIX = "live_dismissed_"
        private const val DEBUG_OUTAGE = "debug_outage"
        private const val SHORTCUTS_SIGNATURE = "shortcuts_sig"
        private const val UPDATE_CHECKED_AT = "update_checked_at"
        private const val UPDATE_AVAILABLE = "update_available"
        private const val UPDATE_NOTIFIED = "update_notified"
        private const val WIDGET_PREFIX = "widget_"
        private const val CHANNEL_PREFIX = "sb_"

        private const val FIRST_PLACE_ID = 1

        /** Read default for a widget binding that is missing; never a real place id. */
        private const val NO_PLACE = -1

        private val LEGACY_KEYS = listOf(
            "region",
            "group",
            "notify_changes",
            "notify_before",
            "emergency_seen",
            "last_reminded",
        )
    }

    init {
        migrate()
    }

    /** The widget looks and generated previews. */
    val widgets = WidgetStorage(settings)

    // Addresses

    val places: List<Place>
        get() = Place.listFromJson(settings.getStringOrNull(PLACES)).ifEmpty {
            // Unreadable or empty list: start over with one empty address rather than crash.
            listOf(appendPlace(emptyList(), name = ""))
        }

    var selectedPlace: Int
        get() = if (settings.hasKey(SELECTED_PLACE)) {
            settings.getInt(SELECTED_PLACE, FIRST_PLACE_ID)
        } else {
            places.firstOrNull()?.id ?: FIRST_PLACE_ID
        }
        set(value) = settings.putInt(SELECTED_PLACE, value)

    // Settings and sync state

    /**
     * The language picked in the app ("uk", "en", or "" for the system one): the Android 12 and
     * older choice (see LanguageManager) and the iOS in-app language shared with its extensions.
     */
    var language: String
        get() = settings.getString(LANGUAGE, "")
        set(value) = settings.putString(LANGUAGE, value)

    var minutesBefore: Int
        get() = settings.getInt(MINUTES_BEFORE, DEFAULT_MINUTES_BEFORE)
        set(value) = settings.putInt(MINUTES_BEFORE, value)

    var fetchedAt: Long
        get() = settings.getLong(FETCHED_AT, 0)
        set(value) = settings.putLong(FETCHED_AT, value)

    var lastError: String?
        get() = settings.getStringOrNull(LAST_ERROR)
        set(value) = putOrRemove(LAST_ERROR, value)

    var etag: String?
        get() = settings.getStringOrNull(ETAG)
        set(value) = putOrRemove(ETAG, value)

    /**
     * Request codes of reminder alarms that may be pending, so removed places' alarms get
     * cancelled.
     */
    var reminderCodes: Set<Int>
        get() = settings
            .getStringOrNull(REMINDER_CODES)
            .orEmpty()
            .split(',')
            .mapNotNull { it.toIntOrNull() }
            .toSet()
        set(value) = putOrRemove(REMINDER_CODES, value.joinToString(",").takeIf { it.isNotEmpty() })

    // Live countdown and shortcuts (Android)

    /** Whether the live countdown notification is on. */
    var liveCountdown: Boolean
        get() = settings.getBoolean(LIVE_UPDATES, false)
        set(value) = settings.putBoolean(LIVE_UPDATES, value)

    /** Ids of the live notifications shown, so ended ones get removed. */
    var liveNotificationIds: Set<Int>
        get() = settings
            .getStringOrNull(LIVE_IDS)
            .orEmpty()
            .split(',')
            .mapNotNull { it.toIntOrNull() }
            .toSet()
        set(value) = putOrRemove(LIVE_IDS, value.joinToString(",").takeIf { it.isNotEmpty() })

    /** Debug builds only: a fake outage the live countdown uses instead of the schedule. */
    var debugOutage: Interval?
        get() = settings.getStringOrNull(DEBUG_OUTAGE)?.let(::parseOutage)
        set(value) = putOrRemove(DEBUG_OUTAGE, value?.let(::formatOutage))

    /** What the launcher shortcuts were last published for. */
    var shortcutsSignature: String?
        get() = settings.getStringOrNull(SHORTCUTS_SIGNATURE)
        set(value) = putOrRemove(SHORTCUTS_SIGNATURE, value)

    // App updates (GitHub build only)

    var updateCheckedAt: Long
        get() = settings.getLong(UPDATE_CHECKED_AT, 0)
        set(value) = settings.putLong(UPDATE_CHECKED_AT, value)

    var availableUpdate: String?
        get() = settings.getStringOrNull(UPDATE_AVAILABLE)
        set(value) = putOrRemove(UPDATE_AVAILABLE, value)

    var updateNotified: Int
        get() = settings.getInt(UPDATE_NOTIFIED, 0)
        set(value) = settings.putInt(UPDATE_NOTIFIED, value)

    fun place(id: Int): Place? = places.firstOrNull { it.id == id }

    fun addPlace(name: String = ""): Place = appendPlace(places, name)

    fun updatePlace(place: Place) = savePlaces(places.map { if (it.id == place.id) place else it })

    /**
     * Removes a place; widgets showing it fall back to the first remaining one. Keeps at least one
     * place.
     */
    fun deletePlace(id: Int) {
        val rest = places.filter { it.id != id }
        if (rest.isEmpty()) return

        val wasSelected = selectedPlace == id

        settings.putString(PLACES, Place.listToJson(rest))
        widgetKeys().filter { settings.getInt(it, NO_PLACE) == id }.forEach { settings.remove(it) }
        if (wasSelected) settings.putInt(SELECTED_PLACE, rest.first().id)
    }

    /**
     * After a place changes region/group, treats what is already published for it as seen, so the
     * change doesn't announce the schedule as new.
     */
    fun reseed(place: Place, feed: Feed?, today: LocalDate) {
        val region = feed?.region(place.region) ?: return
        val group = place.group ?: return

        setEmergencySeen(region.id, region.emergency)
        // Always, not only on first use: a schedule picked again after a break would otherwise
        // compare against days seen back then and announce today's schedule as new.
        setSeen(region.id, group, region.signaturesFrom(group, today))
    }

    fun bindWidget(widgetId: Int, placeId: Int) = settings.putInt(widgetKey(widgetId), placeId)

    /** Forgets a removed widget's binding and its looks. */
    fun unbindWidget(widgetId: Int) {
        settings.remove(widgetKey(widgetId))
        widgets.forget(widgetId)
    }

    fun isBound(widgetId: Int) = settings.hasKey(widgetKey(widgetId))

    /** The place a widget shows; unbound widgets (e.g. placed before 1.1) show the first place. */
    fun placeForWidget(widgetId: Int): Place? {
        val all = places
        val placeId = settings.getInt(widgetKey(widgetId), NO_PLACE)

        return all.firstOrNull { it.id == placeId } ?: all.firstOrNull()
    }

    fun widgetsFor(placeId: Int): List<Int> = widgetKeys()
        .filter { settings.getInt(it, NO_PLACE) == placeId }
        .mapNotNull { it.removePrefix(WIDGET_PREFIX).toIntOrNull() }

    fun recordFetch(newEtag: String?, nowMs: Long) {
        etag = newEtag
        fetchedAt = nowMs
        lastError = null
    }

    fun recordNotModified(nowMs: Long) {
        fetchedAt = nowMs
        lastError = null
    }

    fun lastReminded(scheduleKey: String): Long = settings.getLong(remindedKey(scheduleKey), 0)

    fun setLastReminded(scheduleKey: String, startMs: Long) =
        settings.putLong(remindedKey(scheduleKey), startMs)

    /** The start of the outage the user hid the live countdown for, epoch ms; 0 if none. */
    fun liveDismissed(scheduleKey: String): Long =
        settings.getLong("$LIVE_DISMISSED_PREFIX$scheduleKey", 0)

    fun setLiveDismissed(scheduleKey: String, startMs: Long) =
        settings.putLong("$LIVE_DISMISSED_PREFIX$scheduleKey", startMs)

    fun emergencySeen(region: String): Boolean = settings.getBoolean(emergencyKey(region), false)

    fun setEmergencySeen(region: String, emergency: Boolean) =
        settings.putBoolean(emergencyKey(region), emergency)

    /** Day signatures already announced for a schedule. */
    fun seen(region: String, group: String): Map<LocalDate, String>? = runCatching {
        val raw = settings.getStringOrNull(seenKey(region, group)) ?: return null

        Json
            .parseToJsonElement(raw)
            .jsonObject
            .entries
            .associate { (date, signature) ->
                LocalDate.parse(date) to signature.jsonPrimitive.content
            }
    }.getOrNull()

    fun setSeen(region: String, group: String, signatures: Map<LocalDate, String>) {
        val json = buildJsonObject {
            signatures.forEach { (date, signature) -> put(date.toString(), signature) }
        }

        settings.putString(seenKey(region, group), json.toString())
    }

    /** What the last check of the SvitloBot channel [name] found; null before the first one. */
    fun channelState(name: String): ChannelState? =
        ChannelState.fromJson(settings.getStringOrNull(channelKey(name)))

    fun setChannelState(state: ChannelState) =
        settings.putString(channelKey(state.name), state.toJson())

    /**
     * Calls [onChange] when background sync or an update check changes what the screen shows (the
     * fetch time, the last error, the available update). Keep the returned listeners: the
     * preferences hold them weakly. [SettingsListener.deactivate] each when done.
     */
    fun observeSyncState(onChange: () -> Unit): List<SettingsListener> = listOf(
        settings.addLongListener(FETCHED_AT, 0) { onChange() },
        settings.addStringOrNullListener(LAST_ERROR) { onChange() },
        settings.addStringOrNullListener(UPDATE_AVAILABLE) { onChange() },
    )

    private fun widgetKey(widgetId: Int) = "$WIDGET_PREFIX$widgetId"

    private fun widgetKeys() = settings.keys.filter { it.startsWith(WIDGET_PREFIX) }

    private fun channelKey(name: String) = "$CHANNEL_PREFIX$name"

    private fun seenKey(region: String, group: String) = "seen_${region}_$group"

    private fun remindedKey(scheduleKey: String) = "reminded_$scheduleKey"

    private fun emergencyKey(region: String) = "emergency_$region"

    private fun formatOutage(outage: Interval) = listOf(outage.start, outage.end)
        .joinToString(",") { ScheduleCalculator.epochMillis(it).toString() }

    private fun parseOutage(raw: String): Interval? {
        val (start, end) = raw.split(',').mapNotNull { it.toLongOrNull() }.takeIf { it.size == 2 }
            ?: return null

        return Interval(
            ScheduleCalculator.fromEpochMillis(start),
            ScheduleCalculator.fromEpochMillis(end),
        )
    }

    private fun putOrRemove(key: String, value: String?) {
        if (value == null) settings.remove(key) else settings.putString(key, value)
    }

    private fun savePlaces(places: List<Place>) =
        settings.putString(PLACES, Place.listToJson(places))

    /** Saves [existing] plus a new, unconfigured place that takes the next free id. */
    private fun appendPlace(existing: List<Place>, name: String): Place {
        val nextId = settings.getInt(NEXT_PLACE_ID, FIRST_PLACE_ID)
        val place = Place(id = nextId, name = name, region = null, group = null)

        settings.putString(PLACES, Place.listToJson(existing + place))
        settings.putInt(NEXT_PLACE_ID, nextId + 1)

        return place
    }

    private fun migrate() {
        migrateSingleAddress()
        migrateReminderCodes()
        migrateLiveIds()
        // The old single preview key; per-provider signatures replaced it.
        if (settings.hasKey(OLD_PREVIEW_KEY)) settings.remove(OLD_PREVIEW_KEY)
    }

    /** 1.0 kept a single region/group; turn it into the first place. Runs once. */
    private fun migrateSingleAddress() {
        if (settings.hasKey(PLACES) || !settings.hasKey("region")) return

        val first = Place(
            id = FIRST_PLACE_ID,
            name = "",
            region = settings.getStringOrNull("region"),
            group = settings.getStringOrNull("group"),
            notifyChanges = settings.getBoolean("notify_changes", true),
            notifyBefore = settings.getBoolean("notify_before", true),
        )

        settings.putString(PLACES, Place.listToJson(listOf(first)))
        settings.putInt(NEXT_PLACE_ID, FIRST_PLACE_ID + 1)
        first.region?.let {
            settings.putBoolean(emergencyKey(it), settings.getBoolean("emergency_seen", false))
        }
        first.scheduleKey?.let {
            settings.putLong(remindedKey(it), settings.getLong("last_reminded", 0))
        }
        LEGACY_KEYS.forEach { settings.remove(it) }
    }

    /** Before 1.3 the reminder codes were a string set, which settings can't hold. Runs once. */
    private fun migrateReminderCodes() {
        if (!settings.hasKey(LEGACY_REMINDER_CODES)) return

        reminderCodes = legacyIntSet(LEGACY_REMINDER_CODES)
        settings.remove(LEGACY_REMINDER_CODES)
    }

    /** The live notification ids were a string set too. Runs once. */
    private fun migrateLiveIds() {
        if (!settings.hasKey(LEGACY_LIVE_IDS)) return

        liveNotificationIds = legacyIntSet(LEGACY_LIVE_IDS)
        settings.remove(LEGACY_LIVE_IDS)
    }
}
