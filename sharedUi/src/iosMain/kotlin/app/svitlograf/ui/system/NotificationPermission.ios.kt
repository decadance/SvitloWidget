package app.svitlograf.ui.system

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import app.svitlograf.ui.main.LocalAppShell

@Composable
actual fun NotificationPermissionRequest(needed: Boolean, onResult: () -> Unit) {
    val shell = LocalAppShell.current
    var asked by rememberSaveable { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        if (!asked && needed) {
            asked = true
            shell.requestNotifications(onResult)
        }
    }
}
