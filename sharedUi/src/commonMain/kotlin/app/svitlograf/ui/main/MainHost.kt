package app.svitlograf.ui.main

import app.svitlograf.model.WidgetSizeClass
import app.svitlograf.ui.system.AppPermission
import kotlinx.coroutines.flow.Flow

/** What the main screen needs from the app around it. */
interface MainHost {
    /** Channel links from outside the screen: picked on the SvitloBot map or shared to the app. */
    val channelLinks: Flow<String>

    /** The app icon's shortcut menu entries the user picked, for the screen to carry out. */
    val shortcuts: Flow<AppShortcut>

    /** The screen shows the update and link messages as snackbars; otherwise [handle] does. */
    val usesSnackbars: Boolean

    fun createViewModel(): MainViewModel

    /**
     * Carries out what the ViewModel can't do itself: the APK installer, system settings and,
     * unless [usesSnackbars], messages.
     */
    fun handle(effect: MainEffect)

    /**
     * Asks the system to pin a widget of the address [placeId], at [size] in the look at
     * [lookIndex] when they are given. False when the platform can't pin: the user has to add it
     * from the home screen.
     */
    fun pinWidget(
        placeId: Int,
        size: WidgetSizeClass? = null,
        lookIndex: Int? = null,
    ): Boolean

    /** Opens the system screen that grants [permission]. */
    fun allow(permission: AppPermission)

    fun openPrivacy()

    /** Opens the SvitloBot map, where the user picks a channel for the selected address. */
    fun openMap()
}
