package app.svitlograf.ui.main

import app.svitlograf.localization.AppLanguage
import app.svitlograf.model.WidgetSizeClass
import app.svitlograf.ui.component.LiveDebugAction
import app.svitlograf.ui.system.AppPermission

/**
 * Routes screen actions to the view model, or to the host for what needs the system.
 * [onPinUnsupported] runs when the platform can't pin a widget.
 */
class MainActionRouter(
    private val viewModel: MainViewModel,
    private val host: MainHost,
    private val onPinUnsupported: () -> Unit,
) : MainActions {
    override fun selectPlace(placeId: Int) = viewModel.selectPlace(placeId)
    override fun addPlace() = viewModel.addPlace()
    override fun rename(placeId: Int, text: String) = viewModel.rename(placeId, text)
    override fun setRegion(regionId: String) = viewModel.setRegion(regionId)
    override fun setGroup(group: String?) = viewModel.setGroup(group)
    override fun addWidget() = pinWidget(size = null)
    override fun deletePlace(placeId: Int) = viewModel.deletePlace(placeId)
    override fun attachChannel(text: String) = viewModel.attachChannel(text)
    override fun checkChannel(text: String) = viewModel.checkChannel(text)
    override fun pickChannelOnMap() = host.openMap()
    override fun removeChannel() = viewModel.removeChannel()

    override fun setNotifyChanges(enabled: Boolean) = viewModel.setNotifyChanges(enabled)
    override fun setNotifyBefore(enabled: Boolean) = viewModel.setNotifyBefore(enabled)
    override fun setReminderMinutes(minutes: Int) = viewModel.setReminderMinutes(minutes)
    override fun setLanguage(language: AppLanguage) = viewModel.setLanguage(language)
    override fun allow(permission: AppPermission) = host.allow(permission)

    override fun setLiveCountdown(enabled: Boolean) = viewModel.setLiveCountdown(enabled)
    override fun runLiveDebug(action: LiveDebugAction) = viewModel.runLiveDebug(action)

    override fun setLook(size: WidgetSizeClass, index: Int) = viewModel.setLook(size, index)
    override fun addLook(size: WidgetSizeClass) = pinWidget(size)

    override fun refreshNow() = viewModel.refreshNow()
    override fun checkUpdates() = viewModel.checkUpdates(manual = true)
    override fun startUpdate() = viewModel.startUpdate()
    override fun openPrivacy() = host.openPrivacy()

    /** Pins the selected address's widget; at [size] in the look chosen for it, when given. */
    private fun pinWidget(size: WidgetSizeClass?) {
        val state = viewModel.state.value
        val lookIndex = size?.let(state.widget.looks::index)

        if (!host.pinWidget(state.place.id, size, lookIndex)) onPinUnsupported()
    }
}
