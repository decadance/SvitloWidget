package app.svitlograf.ui.widgetconfig

import androidx.lifecycle.ViewModel
import app.svitlograf.localization.AppLanguage
import app.svitlograf.model.Feed
import app.svitlograf.model.Place
import app.svitlograf.model.PowerSnapshot
import app.svitlograf.model.WidgetSizeClass
import app.svitlograf.storage.FeedStorage
import app.svitlograf.storage.PreferenceStorage
import app.svitlograf.ui.UiClock
import app.svitlograf.ui.component.WidgetPreviewState
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.datetime.LocalDateTime

class WidgetConfigViewModel(
    private val prefs: PreferenceStorage,
    private val feedStorage: FeedStorage,
    private val widgetId: Int,
    /** The widget's looks can be picked here (Android 12+). */
    private val looksAvailable: Boolean,
    /** The size the widget has now; null when the launcher doesn't tell. */
    private val currentSize: WidgetSizeClass?,
    /**
     * Called with the widget id once it is bound to an address, so the platform redraws it. The
     * platform should do that on its own scope: the screen closes right away, which would cancel
     * ours.
     */
    private val onBound: (widgetId: Int) -> Unit,
) : ViewModel() {
    val state: StateFlow<WidgetConfigUiState> by lazy { mutableState.asStateFlow() }

    fun refresh() {
        mutableState.value = loadState()
    }

    /**
     * Picks the address to show. Where the looks can be picked it only selects the address, for
     * [done] to bind, and returns null; an address that isn't set up yet, or no look picker,
     * finishes at once like [choose].
     */
    fun select(placeId: Int): WidgetConfigResult? {
        val place = prefs.place(placeId)
        if (!looksAvailable || place == null || !place.configured) return choose(placeId)

        selectedId = place.id
        refresh()

        return null
    }

    /** Picks the look at [size] for this widget; null: the same as in the app. */
    fun pickLook(size: WidgetSizeClass, index: Int?) {
        picks[size] = index
        // Only the rows change: rebuilding the preview would redraw every look card.
        mutableState.update { it.copy(rows = rows()) }
    }

    /**
     * Saves the picked looks and binds the selected address. Without one set up, the first
     * address is bound and the app opens to set it up.
     */
    fun done(): WidgetConfigResult {
        WidgetSizeClass.entries.forEach { size ->
            prefs.widgets.setWidgetLook(widgetId, size, picks[size])
        }

        val place = selectedPlace() ?: return choose(prefs.places.first().id)

        return bind(place, openApp = false)
    }

    fun choose(placeId: Int): WidgetConfigResult {
        val place = prefs.place(placeId) ?: prefs.places.first()
        return bind(place, openApp = !place.configured)
    }

    fun newAddress(): WidgetConfigResult? {
        if (prefs.places.size >= Place.MAX) return null

        // A fresh install has one empty address: use it instead of adding a second.
        val place = prefs.places.singleOrNull()?.takeIf { !it.configured } ?: prefs.addPlace()
        return bind(place, openApp = true)
    }

    private val mutableState by lazy { MutableStateFlow(loadState()) }

    /** The address the user selected, if any. */
    private var selectedId: Int? = null

    /** The looks this widget picked: its own stored ones until the user changes them. */
    private val picks: MutableMap<WidgetSizeClass, Int?> =
        WidgetSizeClass.entries.associateWithTo(mutableMapOf()) { size ->
            prefs.widgets.widgetLook(widgetId, size)
        }

    private fun loadState(): WidgetConfigUiState {
        val feed = feedStorage.load()
        val now = UiClock.now()
        val places = prefs.places
        val selected = selectedPlace().takeIf { looksAvailable }

        return WidgetConfigUiState(
            items = places.map { itemFor(it, feed, now) },
            current = if (prefs.isBound(widgetId)) prefs.placeForWidget(widgetId)?.id else null,
            canAdd = places.size < Place.MAX,
            pickLooks = looksAvailable,
            selected = selected?.id,
            preview = selected?.let { place ->
                WidgetPreviewState.of(place, feed, prefs, AppLanguage.SYSTEM, now)
            },
            rows = if (looksAvailable) rows() else emptyList(),
        )
    }

    /**
     * The address the widget will show: the selected one, else the one it is bound to, else the
     * first one that is set up; null when none is.
     */
    private fun selectedPlace(): Place? {
        val bound = prefs.placeForWidget(widgetId).takeIf { prefs.isBound(widgetId) }

        return listOfNotNull(selectedId?.let(prefs::place), bound)
            .plus(prefs.places)
            .firstOrNull { it.configured }
    }

    private fun rows(): List<WidgetLookRowState> {
        val others = WidgetSizeClass.entries.filter { it != currentSize }
        val sizes = listOfNotNull(currentSize) + others

        return sizes.map { size ->
            WidgetLookRowState(
                size = size,
                current = size == currentSize,
                appLook = size.looks[prefs.widgets.appLook(size)],
                picked = picks[size],
            )
        }
    }

    private fun itemFor(place: Place, feed: Feed?, now: LocalDateTime): WidgetConfigItem {
        val region = feed?.region(place.region)
        return WidgetConfigItem(place, region, PowerSnapshot.build(region, place.group, now).power)
    }

    private fun bind(place: Place, openApp: Boolean): WidgetConfigResult {
        prefs.bindWidget(widgetId, place.id)
        onBound(widgetId)
        if (openApp) prefs.selectedPlace = place.id

        return WidgetConfigResult(place.id, openApp)
    }
}
