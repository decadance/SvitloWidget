package app.svitlograf

import android.animation.ValueAnimator
import android.content.Intent
import android.content.res.Configuration
import android.graphics.drawable.BitmapDrawable
import android.os.Build
import android.os.Bundle
import android.os.LocaleList
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import androidx.compose.runtime.remember
import androidx.core.animation.doOnEnd
import androidx.core.graphics.drawable.toDrawable
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.core.view.drawToBitmap
import androidx.lifecycle.viewmodel.navigation3.rememberViewModelStoreNavEntryDecorator
import androidx.navigation3.runtime.entryProvider
import androidx.navigation3.runtime.rememberNavBackStack
import androidx.navigation3.runtime.rememberSaveableStateHolderNavEntryDecorator
import androidx.navigation3.ui.NavDisplay
import app.svitlograf.alarm.AlarmScheduler
import app.svitlograf.localization.LanguageManager
import app.svitlograf.notification.LiveCountdown
import app.svitlograf.notification.Notifier
import app.svitlograf.shortcut.AppShortcuts
import app.svitlograf.storage.FeedStorage
import app.svitlograf.storage.PreferenceStorage
import app.svitlograf.sync.SyncScheduler
import app.svitlograf.ui.channelmap.ChannelMapScreen
import app.svitlograf.ui.component.ChannelMap
import app.svitlograf.ui.component.WidgetPreviewProvider
import app.svitlograf.ui.main.AndroidMainHost
import app.svitlograf.ui.main.AppShortcut
import app.svitlograf.ui.main.MainScreen
import app.svitlograf.ui.navigation.ChannelMapDestination
import app.svitlograf.ui.navigation.ChannelMapNavigator
import app.svitlograf.ui.navigation.MainDestination
import app.svitlograf.ui.theme.SvitlografTheme
import app.svitlograf.widget.WidgetPreviewPublisher
import app.svitlograf.widget.WidgetUpdater
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.receiveAsFlow

/**
 * The app's Compose host (settings screen). The widget address picker is [WidgetConfigActivity].
 */
class MainActivity : AppCompatActivity() {
    companion object {
        const val EXTRA_PLACE = "place"

        private const val OPAQUE = 255
        private const val LANGUAGE_FADE_MS = 180L
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        installSplashScreen()
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        LanguageManager.applyDefault(resources.configuration)
        locales = resources.configuration.locales

        Notifier.createChannels(this)
        SyncScheduler.schedulePeriodic(this)
        if (FeedStorage(this).load() == null) SyncScheduler.now(this)
        WidgetPreviewPublisher.refresh(this)

        // A recreation reuses the last delivered intent; neither its address nor its shared link
        // may be applied again.
        if (savedInstanceState == null) handleIntent(intent)

        setContent {
            SvitlografTheme {
                WidgetPreviewProvider {
                    val backStack = rememberNavBackStack(MainDestination)
                    val mapNavigator = remember(backStack) {
                        ChannelMapNavigator(backStack, channelLinks)
                    }

                    NavDisplay(
                        backStack = backStack,
                        entryDecorators = listOf(
                            rememberSaveableStateHolderNavEntryDecorator(),
                            rememberViewModelStoreNavEntryDecorator(),
                        ),
                        entryProvider = entryProvider {
                            entry<MainDestination> {
                                MainScreen(
                                    remember {
                                        AndroidMainHost(
                                            activity = this@MainActivity,
                                            mapNavigator = mapNavigator,
                                            shortcuts = shortcuts.receiveAsFlow(),
                                        )
                                    },
                                )
                            }
                            entry<ChannelMapDestination> {
                                ChannelMapScreen(onBack = mapNavigator::close) { modifier ->
                                    ChannelMap(onChannel = mapNavigator::pick, modifier = modifier)
                                }
                            }
                        },
                    )
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleIntent(intent)
    }

    override fun onResume() {
        super.onResume()
        // Language may have changed: refresh channel names and the home-screen widgets.
        Notifier.createChannels(this)
        WidgetUpdater.updateAll(this)
        LiveCountdown.refresh(this)
        AppShortcuts.update(this)
        AlarmScheduler.reschedule(this)
    }

    override fun onPause() {
        super.onPause()
        // What the picker's previews show may have changed in the app.
        WidgetPreviewPublisher.refresh(this)
    }

    override fun onConfigurationChanged(newConfig: Configuration) {
        val languageChanged = newConfig.locales != locales
        // Taken before recomposition: it still shows the old language.
        val oldLanguageSnapshot = if (languageChanged) snapshotWindow() else null

        super.onConfigurationChanged(newConfig)
        LanguageManager.applyDefault(newConfig)
        // Below 33 AppCompat calls this directly, without dispatching to the views; Compose needs
        // it.
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) {
            window.decorView.dispatchConfigurationChanged(newConfig)
        }
        if (!languageChanged) return

        locales = newConfig.locales
        Notifier.createChannels(this)
        WidgetUpdater.updateAll(this)
        WidgetPreviewPublisher.refresh(this)
        oldLanguageSnapshot?.let(::fadeOutSnapshot)
    }

    private lateinit var locales: LocaleList

    /** Channel links for the settings: shared to the app or picked on the map. */
    private val channelLinks = Channel<String>(Channel.UNLIMITED)

    /** Shortcut-menu actions for the screen to carry out. */
    private val shortcuts = Channel<AppShortcut>(Channel.UNLIMITED)

    private fun handleIntent(intent: Intent) {
        when (intent.action) {
            // A channel link shared from Telegram, for the selected address.
            Intent.ACTION_SEND ->
                channelLinks.trySend(intent.getStringExtra(Intent.EXTRA_TEXT).orEmpty())
            AppShortcuts.ACTION_REFRESH -> shortcuts.trySend(AppShortcut.REFRESH)
            AppShortcuts.ACTION_MAP -> shortcuts.trySend(AppShortcut.MAP)
            else -> selectPlaceFromIntent(intent)
        }
    }

    private fun selectPlaceFromIntent(intent: Intent?) {
        val placeId = intent?.getIntExtra(EXTRA_PLACE, -1) ?: -1
        if (placeId <= 0) return

        val prefs = PreferenceStorage(this)
        if (prefs.place(placeId) != null) prefs.selectedPlace = placeId
    }

    /** A bitmap of the window as it looks now, or null before the first layout. */
    private fun snapshotWindow(): BitmapDrawable? {
        val decor = window.decorView
        val laidOut = decor.isLaidOut && decor.width > 0 && decor.height > 0

        return if (laidOut) decor.drawToBitmap().toDrawable(resources) else null
    }

    /** Lays [snapshot] over the window and fades it out, so the language switch cross-fades. */
    private fun fadeOutSnapshot(snapshot: BitmapDrawable) {
        val decor = window.decorView
        snapshot.setBounds(0, 0, decor.width, decor.height)
        decor.overlay.add(snapshot)

        ValueAnimator.ofInt(OPAQUE, 0).apply {
            duration = LANGUAGE_FADE_MS
            addUpdateListener { snapshot.alpha = it.animatedValue as Int }
            doOnEnd {
                decor.overlay.remove(snapshot)
                snapshot.bitmap.recycle()
            }
            start()
        }
    }
}
