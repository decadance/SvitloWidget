package app.svitlograf.ui

import androidx.compose.runtime.Composable
import app.svitlograf.apple.AppleWidgetFamily
import app.svitlograf.model.WidgetSizeClass
import app.svitlograf.sharedui.resources.Res
import app.svitlograf.sharedui.resources.live_updates_sub_ios
import app.svitlograf.sharedui.resources.looks_hint_ios
import app.svitlograf.sharedui.resources.permissions_sub_ios
import app.svitlograf.sharedui.resources.size_large
import app.svitlograf.sharedui.resources.size_lock_circle
import app.svitlograf.sharedui.resources.size_lock_rectangle
import app.svitlograf.sharedui.resources.size_medium
import app.svitlograf.sharedui.resources.size_small
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource

actual val permissionsHint: StringResource = Res.string.permissions_sub_ios

actual val liveCountdownHint: StringResource = Res.string.live_updates_sub_ios

actual val looksHint: StringResource = Res.string.looks_hint_ios

@Composable
actual fun WidgetSizeClass.pickerLabel(): String =
    AppleWidgetFamily.of(this)?.let { family -> stringResource(family.label) } ?: label

private val AppleWidgetFamily.label: StringResource
    get() = when (this) {
        AppleWidgetFamily.SMALL -> Res.string.size_small
        AppleWidgetFamily.MEDIUM -> Res.string.size_medium
        AppleWidgetFamily.LARGE -> Res.string.size_large
        AppleWidgetFamily.LOCK_CIRCLE -> Res.string.size_lock_circle
        AppleWidgetFamily.LOCK_RECTANGLE -> Res.string.size_lock_rectangle
    }
