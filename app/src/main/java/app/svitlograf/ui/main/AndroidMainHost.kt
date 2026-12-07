package app.svitlograf.ui.main

import androidx.appcompat.app.AppCompatActivity
import app.svitlograf.model.WidgetSizeClass
import app.svitlograf.storage.FeedStorage
import app.svitlograf.storage.PreferenceStorage
import app.svitlograf.sync.ChannelChecker
import app.svitlograf.sync.HttpChannelFetcher
import app.svitlograf.ui.navigation.ChannelMapNavigator
import app.svitlograf.ui.system.AppPermission
import app.svitlograf.ui.system.openExactAlarmSettings
import app.svitlograf.ui.system.openNotificationSettings
import app.svitlograf.ui.system.openPrivacy
import app.svitlograf.ui.system.pinWidget
import app.svitlograf.ui.system.requestBatteryExemption
import kotlinx.coroutines.flow.Flow

/** [MainHost] on Android: the activity opens the system screens, the application backs the data. */
class AndroidMainHost(
    private val activity: AppCompatActivity,
    private val mapNavigator: ChannelMapNavigator,
    override val shortcuts: Flow<AppShortcut>,
) : MainHost {
    override val channelLinks: Flow<String>
        get() = mapNavigator.channelLinks

    override val usesSnackbars: Boolean = true

    override fun createViewModel(): MainViewModel {
        val app = activity.application
        val prefs = PreferenceStorage(app)
        val feedStorage = FeedStorage(app)

        return MainViewModel(
            prefs = prefs,
            feedStorage = feedStorage,
            platform = AndroidMainPlatform(app),
            channels = ChannelChecker(prefs, feedStorage, HttpChannelFetcher()),
        )
    }

    override fun handle(effect: MainEffect) = MainEffectHandler(activity).handle(effect)

    override fun pinWidget(placeId: Int, size: WidgetSizeClass?, lookIndex: Int?): Boolean =
        activity.pinWidget(placeId, size, lookIndex)

    override fun allow(permission: AppPermission) = when (permission) {
        AppPermission.NOTIFICATIONS -> activity.openNotificationSettings()
        AppPermission.EXACT_ALARMS -> activity.openExactAlarmSettings()
        AppPermission.BATTERY_EXEMPTION -> activity.requestBatteryExemption()
    }

    override fun openPrivacy() = activity.openPrivacy()

    override fun openMap() = mapNavigator.open()
}
