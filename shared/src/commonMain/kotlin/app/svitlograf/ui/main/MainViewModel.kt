package app.svitlograf.ui.main

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.svitlograf.localization.AppLanguage
import app.svitlograf.model.ChannelLink
import app.svitlograf.model.Feed
import app.svitlograf.model.GroupMatch
import app.svitlograf.model.Interval
import app.svitlograf.model.Place
import app.svitlograf.model.Release
import app.svitlograf.model.WidgetSizeClass
import app.svitlograf.schedule.ScheduleCalculator
import app.svitlograf.schedule.ScheduleFormatter
import app.svitlograf.storage.FeedStorage
import app.svitlograf.storage.PreferenceStorage
import app.svitlograf.sync.ChannelChecker
import app.svitlograf.ui.UiClock
import app.svitlograf.ui.component.ChannelSectionState
import app.svitlograf.ui.component.LiveDebugAction
import app.svitlograf.ui.component.LiveDebugState
import app.svitlograf.ui.component.WidgetPreviewState
import app.svitlograf.ui.system.AppPermission
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.TimeMark
import kotlin.time.TimeSource
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.datetime.LocalDateTime

class MainViewModel(
    private val prefs: PreferenceStorage,
    private val feedStorage: FeedStorage,
    private val platform: MainPlatform,
    private val channels: ChannelChecker,
) : ViewModel() {
    companion object {
        private const val PERCENT = 100

        /** The loading indicator stays this long, so a fast sync doesn't make it flicker. */
        private const val MIN_SYNCING_MS = 900L
        private const val MILLIS_PER_MINUTE = 60_000L
        private const val MILLIS_PER_SECOND = 1_000L
    }

    val state: StateFlow<MainUiState> by lazy { mutableState.asStateFlow() }
    val effects: Flow<MainEffect> by lazy { effectChannel.receiveAsFlow() }

    fun onResume() {
        refresh()

        if (platform.updateCheckDue()) checkUpdates(manual = false)

        if (installWhenAllowed && platform.canInstallUpdates()) {
            installWhenAllowed = false
            startUpdate()
        }
    }

    /** Reloads everything the screen shows from storage and the system. */
    fun refresh() {
        val loadedFeed = feedStorage.load()
        feed = loadedFeed
        val places = prefs.places
        val place = current
        val region = loadedFeed?.region(place.region)
        val language = AppLanguage.fromTag(platform.languageTag)
        val update = if (platform.updatesEnabled) platform.availableUpdate() else null
        val now = UiClock.now()

        mutableState.update {
            it.copy(
                places = places,
                place = place,
                regions = loadedFeed?.regions.orEmpty(),
                region = region,
                hasFeed = loadedFeed != null,
                reminderChoices = PreferenceStorage.MINUTES_BEFORE_CHOICES,
                reminderMinutes = reminderMinutes(),
                languages = AppLanguage.entries,
                language = language,
                missingPermissions = missingPermissions(places),
                update = update,
                updatesEnabled = platform.updatesEnabled,
                appVersion = platform.appVersion,
                fetchedAt = fetchedAt(),
                lastError = prefs.lastError,
                showLiveCountdown = platform.liveCountdownSupported,
                liveCountdown = prefs.liveCountdown,
                debug = debugState(),
                showLooks = platform.widgetLooks,
                lookSizes = platform.lookSizes,
                channel = ChannelSectionState.create(
                    place = place,
                    state = place.channel?.let(prefs::channelState),
                    checking = place.channel != null && checkingChannel == place.channel,
                    regions = loadedFeed?.regions.orEmpty(),
                    today = now.date,
                ),
                widget = WidgetPreviewState.of(place, loadedFeed, prefs, language, now),
            )
        }
    }

    /** Fetches the schedule now. */
    fun refreshNow() = platform.syncNow()

    // Addresses

    fun selectPlace(placeId: Int) {
        if (placeId == prefs.selectedPlace) return

        prefs.selectedPlace = placeId
        refresh()
    }

    fun addPlace() {
        if (prefs.places.size >= Place.MAX) return

        prefs.selectedPlace = prefs.addPlace().id
        refresh()
    }

    /**
     * Takes the place id so a save on focus loss after the selection moved still hits the right
     * place.
     */
    fun rename(placeId: Int, text: String) {
        val place = prefs.place(placeId) ?: return
        val name = text.trim()
        if (name != place.name) placeChanged(place.copy(name = name))
    }

    /** Keeps the group if the new region has one with the same name. */
    fun setRegion(regionId: String) {
        val region = feed?.region(regionId) ?: return
        val place = current
        if (region.id == place.region) return

        placeChanged(
            place.copy(
                region = region.id,
                group = place.group?.takeIf { it in region.groups.keys },
            ),
        )
    }

    fun setGroup(group: String?) {
        if (group != current.group) placeChanged(current.copy(group = group))
    }

    fun deletePlace(placeId: Int) {
        prefs.deletePlace(placeId)
        platform.updateWidgets()
        platform.rescheduleAlarms()
        refresh()
    }

    // Notifications and settings

    fun setNotifyChanges(enabled: Boolean) {
        if (enabled == current.notifyChanges) return

        prefs.updatePlace(current.copy(notifyChanges = enabled))
        refresh()
    }

    fun setNotifyBefore(enabled: Boolean) {
        if (enabled == current.notifyBefore) return

        prefs.updatePlace(current.copy(notifyBefore = enabled))
        platform.rescheduleAlarms()
        refresh()
    }

    fun setReminderMinutes(minutes: Int) {
        if (minutes == prefs.minutesBefore) return

        prefs.minutesBefore = minutes
        platform.rescheduleAlarms()
        refresh()
    }

    /**
     * Switches the live countdown. Where the status bar chip needs a separate permission, the
     * platform is asked to open its settings.
     */
    fun setLiveCountdown(enabled: Boolean) {
        if (enabled == prefs.liveCountdown) return

        prefs.liveCountdown = enabled
        platform.refreshLive()
        if (enabled && platform.canPromoteLive == false) {
            effectChannel.trySend(MainEffect.OpenPromotionSettings)
        }
        refresh()
    }

    /** Chooses the look the widgets get at [size]; only the state changes, nothing reloads. */
    fun setLook(size: WidgetSizeClass, index: Int) {
        prefs.widgets.setAppLook(size, index)
        platform.updateWidgets()
        refresh()
    }

    /** Debug builds: starts or clears a fake outage for the live countdown. */
    fun runLiveDebug(action: LiveDebugAction) {
        if (!platform.debugTools) return

        if (action == LiveDebugAction.CLEAR) {
            prefs.debugOutage = null
        } else {
            prefs.debugOutage = Interval(
                start = fromNow(action.startInMinutes),
                end = fromNow(action.endInMinutes),
            )
            prefs.liveCountdown = true
        }
        platform.refreshLive()
        refresh()
    }

    fun setLanguage(language: AppLanguage) {
        if (language.tag == platform.languageTag) return

        platform.selectLanguage(language)
        refresh()
    }

    // SvitloBot channel

    /**
     * Attaches the channel in [text] (a link, "@name", or text shared from Telegram) to the
     * selected address and reads it.
     */
    fun attachChannel(text: String) = setChannel(ChannelLink.find(text))

    /** "Check": reads the channel in [text], or the selected address's own when [text] has none. */
    fun checkChannel(text: String) = setChannel(ChannelLink.find(text) ?: current.channel)

    fun removeChannel() {
        val place = current

        if (place.channel != null) placeChanged(place.copy(channel = null))
    }

    // App updates

    /** A [manual] check says so when the app is already up to date. */
    fun checkUpdates(manual: Boolean) {
        if (checkingUpdates) return

        checkingUpdates = true
        viewModelScope.launch {
            val release = withContext(Dispatchers.IO) { platform.checkForUpdate() }
            checkingUpdates = false
            refresh()
            if (manual && release == null) effectChannel.send(MainEffect.UpToDate)
        }
    }

    fun startUpdate() {
        val release = platform.availableUpdate() ?: return
        if (mutableState.value.downloading) return
        if (!platform.canInstallUpdates()) {
            askForInstallPermission()
            return
        }

        mutableState.update { it.copy(downloading = true, progress = 0) }
        viewModelScope.launch { downloadAndInstall(release) }
    }

    override fun onCleared() {
        syncListeners.forEach { it.deactivate() }
    }

    private val mutableState = MutableStateFlow(MainUiState())
    private val effectChannel = Channel<MainEffect>(Channel.BUFFERED)
    private var feed: Feed? = null
    private var checkingUpdates = false
    private var checkingChannel: String? = null
    private var installWhenAllowed = false

    // The preferences hold their listeners weakly, so these must stay fields.
    private val syncListeners = prefs.observeSyncState(::refresh)

    /** The address being edited; always one of prefs.places. */
    private val current: Place
        get() = prefs.place(prefs.selectedPlace) ?: prefs.places.first()
            .also { prefs.selectedPlace = it.id }

    // Runs after the fields above are set: init blocks and property initializers run in source
    // order.
    init {
        refresh()
        viewModelScope.launch { showSyncing() }
    }

    /** The loading indicator follows the sync, but stays at least [MIN_SYNCING_MS]. */
    private suspend fun showSyncing() {
        var shownSince: TimeMark? = null

        platform.syncing.distinctUntilChanged().collectLatest { syncing ->
            if (syncing) {
                shownSince = TimeSource.Monotonic.markNow()
            } else {
                shownSince?.let { delay(MIN_SYNCING_MS.milliseconds - it.elapsedNow()) }
            }
            mutableState.update { it.copy(syncing = syncing) }
        }
    }

    private fun debugState(): LiveDebugState? {
        if (!platform.debugTools) return null

        val outage = prefs.debugOutage

        return LiveDebugState(
            fakeOutage = outage?.let {
                val day = it.start.date

                "${ScheduleFormatter.time(it.start, day)}–${ScheduleFormatter.time(it.end, day)}"
            },
            shown = prefs.liveNotificationIds.size,
            chipAllowed = platform.canPromoteLive,
            exactAlarmsMissing = !platform.canScheduleExactAlarms,
        )
    }

    /** Kyiv time [minutes] from now, down to the second. */
    private fun fromNow(minutes: Long): LocalDateTime {
        val nowMs = ScheduleCalculator.epochMillis(ScheduleCalculator.now())
        val truncatedMs = nowMs / MILLIS_PER_SECOND * MILLIS_PER_SECOND

        return ScheduleCalculator.fromEpochMillis(truncatedMs + minutes * MILLIS_PER_MINUTE)
    }

    private fun placeChanged(place: Place) {
        prefs.updatePlace(place)
        prefs.reseed(place, feedStorage.load(), ScheduleCalculator.now().date)
        platform.updateWidgets()
        platform.rescheduleAlarms()
        refresh()
    }

    /** Stores [name] on the selected address and reads it; null: the text had no channel. */
    private fun setChannel(name: String?) {
        if (name == null) {
            effectChannel.trySend(MainEffect.BadChannelLink)
            return
        }

        val place = current.copy(channel = name)

        prefs.updatePlace(place)
        checkingChannel = name
        refresh()

        viewModelScope.launch {
            val state = withContext(Dispatchers.IO) { channels.check(name, place) }

            if (checkingChannel == name) checkingChannel = null
            adoptSchedule(name, state.match)
        }
    }

    /**
     * An address without a schedule yet takes the one its channel follows; the address that is
     * selected now only, and only while it still has that channel.
     */
    private fun adoptSchedule(channel: String, match: GroupMatch?) {
        val place = current

        if (match != null && !place.configured && place.channel == channel) {
            placeChanged(place.copy(region = match.region, group = match.group))
        } else {
            platform.updateWidgets()
            refresh()
        }
    }

    /** The stored lead time, or the default if it is not one of the choices. */
    private fun reminderMinutes(): Int =
        prefs.minutesBefore.takeIf { it in PreferenceStorage.MINUTES_BEFORE_CHOICES }
            ?: PreferenceStorage.DEFAULT_MINUTES_BEFORE

    /** Kyiv time of the last fetch, formatted, or null if there was none. */
    private fun fetchedAt(): String? =
        prefs.fetchedAt.takeIf { it != 0L }
            ?.let(ScheduleCalculator::fromEpochMillis)
            ?.let(ScheduleFormatter::dateTime)

    /** The permissions the app still lacks, in the order their buttons appear. */
    private fun missingPermissions(places: List<Place>): List<AppPermission> = buildList {
        if (!platform.notificationsAllowed) add(AppPermission.NOTIFICATIONS)
        // Reminders need exact alarms to fire on time.
        if (places.any { it.notifyBefore } && !platform.canScheduleExactAlarms) {
            add(AppPermission.EXACT_ALARMS)
        }
        if (!platform.ignoresBatteryOptimizations) add(AppPermission.BATTERY_EXEMPTION)
    }

    /**
     * Installing needs the "install unknown apps" permission; the update starts once the user is
     * back with it.
     */
    private fun askForInstallPermission() {
        installWhenAllowed = true
        effectChannel.trySend(MainEffect.AskInstallPermission)
    }

    private suspend fun downloadAndInstall(release: Release) {
        val result = withContext(Dispatchers.IO) {
            runCatching { platform.downloadUpdate(release, ::showProgress) }
        }
        mutableState.update { it.copy(downloading = false, progress = 0) }

        result.onSuccess { effectChannel.send(MainEffect.Install(it)) }
        result.onFailure { error ->
            val reason = error.message ?: error::class.simpleName.orEmpty()

            effectChannel.send(MainEffect.UpdateFailed(reason))
        }
    }

    private fun showProgress(fraction: Float) {
        mutableState.update { it.copy(progress = (fraction * PERCENT).toInt()) }
    }
}
