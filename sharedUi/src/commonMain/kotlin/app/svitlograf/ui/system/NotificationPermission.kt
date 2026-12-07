package app.svitlograf.ui.system

import androidx.compose.runtime.Composable

/**
 * Shows the system notification-permission dialog once, when the screen first appears and [needed]
 * is true. The "asked" flag survives configuration changes, so a rotation does not ask again.
 * [onResult] runs after the user answers. Platforms without the permission do nothing.
 */
@Composable
expect fun NotificationPermissionRequest(needed: Boolean, onResult: () -> Unit)
