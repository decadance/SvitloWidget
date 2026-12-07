package app.svitlograf.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.platform.LocalLocale
import app.svitlograf.localization.AppLanguage
import app.svitlograf.model.Place
import app.svitlograf.model.WidgetLook
import app.svitlograf.model.WidgetSizeClass
import app.svitlograf.sharedui.resources.Res
import app.svitlograf.sharedui.resources.allow_background
import app.svitlograf.sharedui.resources.allow_exact
import app.svitlograf.sharedui.resources.allow_notifications
import app.svitlograf.sharedui.resources.debug_active
import app.svitlograf.sharedui.resources.debug_chip_off
import app.svitlograf.sharedui.resources.debug_chip_on
import app.svitlograf.sharedui.resources.debug_clear
import app.svitlograf.sharedui.resources.debug_end
import app.svitlograf.sharedui.resources.debug_no_exact
import app.svitlograf.sharedui.resources.debug_none
import app.svitlograf.sharedui.resources.debug_now
import app.svitlograf.sharedui.resources.debug_shown
import app.svitlograf.sharedui.resources.debug_soon
import app.svitlograf.sharedui.resources.lang_en
import app.svitlograf.sharedui.resources.lang_system
import app.svitlograf.sharedui.resources.lang_uk
import app.svitlograf.sharedui.resources.look_bar
import app.svitlograf.sharedui.resources.look_bar_desc
import app.svitlograf.sharedui.resources.look_big_countdown
import app.svitlograf.sharedui.resources.look_big_countdown_desc
import app.svitlograf.sharedui.resources.look_classic
import app.svitlograf.sharedui.resources.look_classic_desc
import app.svitlograf.sharedui.resources.look_column
import app.svitlograf.sharedui.resources.look_column_desc
import app.svitlograf.sharedui.resources.look_countdown
import app.svitlograf.sharedui.resources.look_countdown_bar_desc
import app.svitlograf.sharedui.resources.look_countdown_desc
import app.svitlograf.sharedui.resources.look_countdown_pill_desc
import app.svitlograf.sharedui.resources.look_day
import app.svitlograf.sharedui.resources.look_day_desc
import app.svitlograf.sharedui.resources.look_dial
import app.svitlograf.sharedui.resources.look_dial_desc
import app.svitlograf.sharedui.resources.look_no_background
import app.svitlograf.sharedui.resources.look_no_background_desc
import app.svitlograf.sharedui.resources.look_pill
import app.svitlograf.sharedui.resources.look_pill_desc
import app.svitlograf.sharedui.resources.look_ring
import app.svitlograf.sharedui.resources.look_ring_desc
import app.svitlograf.sharedui.resources.look_shape
import app.svitlograf.sharedui.resources.look_shape_desc
import app.svitlograf.sharedui.resources.look_status
import app.svitlograf.sharedui.resources.look_status_desc
import app.svitlograf.sharedui.resources.look_time
import app.svitlograf.sharedui.resources.look_time_desc
import app.svitlograf.sharedui.resources.look_two_days
import app.svitlograf.sharedui.resources.look_two_days_desc
import app.svitlograf.sharedui.resources.look_wide_countdown_desc
import app.svitlograf.sharedui.resources.look_wide_dial_desc
import app.svitlograf.sharedui.resources.place_default
import app.svitlograf.sharedui.resources.sb_checking
import app.svitlograf.sharedui.resources.sb_failed
import app.svitlograf.sharedui.resources.sb_group_found
import app.svitlograf.sharedui.resources.sb_group_label
import app.svitlograf.sharedui.resources.sb_group_many
import app.svitlograf.sharedui.resources.sb_group_other
import app.svitlograf.sharedui.resources.sb_group_same
import app.svitlograf.sharedui.resources.sb_group_unknown
import app.svitlograf.sharedui.resources.sb_hint
import app.svitlograf.sharedui.resources.sb_last_error
import app.svitlograf.sharedui.resources.sb_no_posts
import app.svitlograf.sharedui.resources.sb_now_off
import app.svitlograf.sharedui.resources.sb_now_on
import app.svitlograf.ui.component.ChannelGroup
import app.svitlograf.ui.component.ChannelStatus
import app.svitlograf.ui.component.LiveDebugAction
import app.svitlograf.ui.component.LiveDebugState
import app.svitlograf.ui.system.AppPermission
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource

/**
 * The place's name, or "Address N" while it has none. Reads the string in composition, so it
 * follows the in-app language switch, which the activity applies as a configuration change
 * without recreating.
 */
@Composable
fun Place.label(): String = name.ifBlank { stringResource(Res.string.place_default, id) }

val AppLanguage.label: StringResource
    get() = when (this) {
        AppLanguage.SYSTEM -> Res.string.lang_system
        AppLanguage.UKRAINIAN -> Res.string.lang_uk
        AppLanguage.ENGLISH -> Res.string.lang_en
    }

/** The widget look's name in the picker of its size. */
val WidgetLook.label: StringResource
    get() = when (this) {
        WidgetLook.SHAPE -> Res.string.look_shape
        WidgetLook.RING -> Res.string.look_ring
        WidgetLook.TIME -> Res.string.look_time
        WidgetLook.STATUS -> Res.string.look_status
        WidgetLook.COUNTDOWN_BAR,
        WidgetLook.COUNTDOWN,
        WidgetLook.WIDE_COUNTDOWN -> Res.string.look_countdown
        WidgetLook.PILL,
        WidgetLook.COUNTDOWN_PILL -> Res.string.look_pill
        WidgetLook.DAY -> Res.string.look_day
        WidgetLook.COLUMN -> Res.string.look_column
        WidgetLook.DIAL,
        WidgetLook.WIDE_DIAL -> Res.string.look_dial
        WidgetLook.TWO_DAYS -> Res.string.look_two_days
        WidgetLook.BAR -> Res.string.look_bar
        WidgetLook.NO_BACKGROUND -> Res.string.look_no_background
        WidgetLook.CLASSIC -> Res.string.look_classic
        WidgetLook.BIG_COUNTDOWN -> Res.string.look_big_countdown
    }

/** The line under the picker that says what the look shows. */
val WidgetLook.description: StringResource
    get() = when (this) {
        WidgetLook.SHAPE -> Res.string.look_shape_desc
        WidgetLook.RING -> Res.string.look_ring_desc
        WidgetLook.TIME -> Res.string.look_time_desc
        WidgetLook.STATUS -> Res.string.look_status_desc
        WidgetLook.COUNTDOWN_BAR -> Res.string.look_countdown_bar_desc
        WidgetLook.PILL -> Res.string.look_pill_desc
        WidgetLook.DAY -> Res.string.look_day_desc
        WidgetLook.COLUMN -> Res.string.look_column_desc
        WidgetLook.DIAL -> Res.string.look_dial_desc
        WidgetLook.COUNTDOWN -> Res.string.look_countdown_desc
        WidgetLook.TWO_DAYS -> Res.string.look_two_days_desc
        WidgetLook.BAR -> Res.string.look_bar_desc
        WidgetLook.NO_BACKGROUND -> Res.string.look_no_background_desc
        WidgetLook.WIDE_COUNTDOWN -> Res.string.look_wide_countdown_desc
        WidgetLook.WIDE_DIAL -> Res.string.look_wide_dial_desc
        WidgetLook.CLASSIC -> Res.string.look_classic_desc
        WidgetLook.BIG_COUNTDOWN -> Res.string.look_big_countdown_desc
        WidgetLook.COUNTDOWN_PILL -> Res.string.look_countdown_pill_desc
    }

val LiveDebugAction.label: StringResource
    get() = when (this) {
        LiveDebugAction.SOON -> Res.string.debug_soon
        LiveDebugAction.NOW -> Res.string.debug_now
        LiveDebugAction.ENDING -> Res.string.debug_end
        LiveDebugAction.CLEAR -> Res.string.debug_clear
    }

/** What the debug card says about the live countdown, one fact per line. */
@Composable
fun LiveDebugState.text(): String {
    val outage = fakeOutage

    return listOfNotNull(
        if (outage == null) {
            stringResource(Res.string.debug_none)
        } else {
            stringResource(Res.string.debug_active, outage)
        },
        stringResource(Res.string.debug_shown, shown),
        chipAllowed?.let { allowed ->
            stringResource(if (allowed) Res.string.debug_chip_on else Res.string.debug_chip_off)
        },
        stringResource(Res.string.debug_no_exact).takeIf { exactAlarmsMissing },
    ).joinToString("\n")
}

/** The permissions card's subtitle: it names the platform whose settings the buttons open. */
expect val permissionsHint: StringResource

/** The live countdown switch's subtitle: it says where the platform shows the countdown. */
expect val liveCountdownHint: StringResource

/** The look picker's hint: how the platform changes a widget's size or look. */
expect val looksHint: StringResource

/** The size's name in the look picker: the platform's widget sizes have their own names. */
@Composable
expect fun WidgetSizeClass.pickerLabel(): String

val AppPermission.label: StringResource
    get() = when (this) {
        AppPermission.NOTIFICATIONS -> Res.string.allow_notifications
        AppPermission.EXACT_ALARMS -> Res.string.allow_exact
        AppPermission.BATTERY_EXEMPTION -> Res.string.allow_background
    }

/** What the SvitloBot segment says, one fact per line. */
@Composable
fun ChannelStatus.text(): String = when (this) {
    ChannelStatus.NotSet -> stringResource(Res.string.sb_hint)
    ChannelStatus.Checking -> stringResource(Res.string.sb_checking)
    is ChannelStatus.Failed -> stringResource(Res.string.sb_failed, reason)
    is ChannelStatus.NoPosts -> stringResource(Res.string.sb_no_posts, title)
    is ChannelStatus.Known -> listOfNotNull(
        title,
        lastSwitch?.text(),
        schedule.text(),
        lastError?.let { error -> stringResource(Res.string.sb_last_error, error) },
    ).joinToString("\n")
}

/**
 * The in-app language where the platform's locale doesn't follow it (iOS); null follows
 * [LocalLocale], which is what Android's per-app language already changes.
 */
val LocalAppLanguage = compositionLocalOf<AppLanguage?> { null }

/** The language the app's texts are in: Ukrainian, or English for everything else. */
@Composable
fun textLanguage(): AppLanguage =
    LocalAppLanguage.current ?: AppLanguage.ofTexts(LocalLocale.current.language)

/** "Region, Group 2.1": the region in the app language. */
@Composable
fun ChannelGroup.label(): String {
    val language = textLanguage().tag

    return stringResource(Res.string.sb_group_label, regionName(language), group)
}

@Composable
private fun ChannelStatus.LastSwitch.text(): String {
    val label = if (on) Res.string.sb_now_on else Res.string.sb_now_off

    return stringResource(label, since)
}

@Composable
private fun ChannelStatus.Schedule.text(): String = when (this) {
    is ChannelStatus.Schedule.Same -> stringResource(Res.string.sb_group_same, group.label())
    is ChannelStatus.Schedule.Other -> stringResource(Res.string.sb_group_other, group.label())
    is ChannelStatus.Schedule.Found -> stringResource(Res.string.sb_group_found, group.label())
    is ChannelStatus.Schedule.Several -> stringResource(
        Res.string.sb_group_many,
        groups.map { group -> group.label() }.joinToString(", "),
    )
    ChannelStatus.Schedule.Unknown -> stringResource(Res.string.sb_group_unknown)
}
