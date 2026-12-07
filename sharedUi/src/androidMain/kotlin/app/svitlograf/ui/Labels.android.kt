package app.svitlograf.ui

import androidx.compose.runtime.Composable
import app.svitlograf.model.WidgetSizeClass
import app.svitlograf.sharedui.resources.Res
import app.svitlograf.sharedui.resources.live_updates_sub
import app.svitlograf.sharedui.resources.looks_hint
import app.svitlograf.sharedui.resources.permissions_sub
import org.jetbrains.compose.resources.StringResource

actual val permissionsHint: StringResource = Res.string.permissions_sub

actual val liveCountdownHint: StringResource = Res.string.live_updates_sub

actual val looksHint: StringResource = Res.string.looks_hint

@Composable
actual fun WidgetSizeClass.pickerLabel(): String = label
