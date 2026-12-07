package app.svitlograf.ui.main

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.AndroidUiModes.UI_MODE_NIGHT_YES
import androidx.compose.ui.tooling.preview.Devices.FOLDABLE
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import app.svitlograf.sharedui.resources.Res
import app.svitlograf.sharedui.resources.add_widget_manual
import app.svitlograf.sharedui.resources.app_name
import app.svitlograf.sharedui.resources.app_subtitle
import app.svitlograf.sharedui.resources.refreshing
import app.svitlograf.sharedui.resources.retry
import app.svitlograf.sharedui.resources.sb_bad_link
import app.svitlograf.sharedui.resources.up_to_date
import app.svitlograf.sharedui.resources.update_failed
import app.svitlograf.ui.component.LanguageSection
import app.svitlograf.ui.component.LiveDebugCard
import app.svitlograf.ui.component.LooksSection
import app.svitlograf.ui.component.MainFooter
import app.svitlograf.ui.component.PermissionsCard
import app.svitlograf.ui.component.PlaceEditor
import app.svitlograf.ui.component.RefreshButton
import app.svitlograf.ui.component.ReminderSection
import app.svitlograf.ui.component.ScreenScaffold
import app.svitlograf.ui.component.UpdateCard
import app.svitlograf.ui.preview.MainScreenFakes
import app.svitlograf.ui.system.NotificationPermissionRequest
import app.svitlograf.ui.theme.SvitlografTheme
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.getString
import org.jetbrains.compose.resources.stringResource

@Composable
fun MainScreen(host: MainHost) {
    val viewModel = viewModel { host.createViewModel() }
    val state by viewModel.state.collectAsStateWithLifecycle()
    val snackbars = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()

    LaunchedEffect(viewModel, host) {
        viewModel.effects.collect { effect ->
            launch { handleEffect(effect, host, viewModel, snackbars) }
        }
    }

    LaunchedEffect(viewModel, host) {
        host.shortcuts.collect { shortcut ->
            launch { handleShortcut(shortcut, host, viewModel, snackbars) }
        }
    }

    LaunchedEffect(viewModel, host) {
        host.channelLinks.collect(viewModel::attachChannel)
    }

    LifecycleResumeEffect(viewModel) {
        viewModel.onResume()
        onPauseOrDispose { }
    }

    NotificationPermissionRequest(state.needsNotificationPermission, onResult = viewModel::refresh)

    val actions = remember(viewModel, host, snackbars) {
        MainActionRouter(
            viewModel = viewModel,
            host = host,
            onPinUnsupported = {
                scope.launch { snackbars.showMessage(getString(Res.string.add_widget_manual)) }
            },
        )
    }

    MainScreenContent(state, actions, snackbarHost = { SnackbarHost(snackbars) })
}

@Composable
private fun MainScreenContent(
    state: MainUiState,
    actions: MainActions,
    snackbarHost: @Composable () -> Unit = {},
) {
    ScreenScaffold(
        title = stringResource(Res.string.app_name),
        snackbarHost = snackbarHost,
    ) { innerPadding ->
        Column(
            Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(innerPadding)
                .padding(start = 16.dp, end = 16.dp, bottom = 24.dp),
        ) {
            Text(
                stringResource(Res.string.app_subtitle),
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 4.dp),
            )

            state.update?.let {
                UpdateCard(
                    it,
                    state.downloading,
                    state.progress,
                    actions::startUpdate
                )
            }

            PlaceEditor(state.placeEditor, actions)

            ReminderSection(
                choices = state.reminderChoices,
                selected = state.reminderMinutes,
                live = state.liveCountdown.takeIf { state.showLiveCountdown },
                onSelect = actions::setReminderMinutes,
                onLive = actions::setLiveCountdown,
            )

            state.debug?.let { LiveDebugCard(it, actions::runLiveDebug) }

            if (state.showLooks) {
                LooksSection(state.widget, state.lookSizes, actions::setLook, actions::addLook)
            }

            LanguageSection(state.languages, state.language, actions::setLanguage)

            if (state.missingPermissions.isNotEmpty()) {
                PermissionsCard(state.missingPermissions, actions::allow)
            }

            RefreshButton(actions::refreshNow, Modifier.padding(top = 24.dp))

            MainFooter(
                state.fetchedAt,
                state.lastError,
                state.appVersion,
                onCheckUpdates = actions::checkUpdates.takeIf { state.updatesEnabled },
                onOpenPrivacy = actions::openPrivacy,
            )
        }
    }
}

/**
 * Shows the messages among the effects as snackbars where the host [MainHost.usesSnackbars];
 * the host handles the rest, and everything else on other hosts.
 */
private suspend fun handleEffect(
    effect: MainEffect,
    host: MainHost,
    viewModel: MainViewModel,
    snackbars: SnackbarHostState,
) {
    if (!host.usesSnackbars) {
        host.handle(effect)
        return
    }

    when (effect) {
        MainEffect.UpToDate -> snackbars.showMessage(getString(Res.string.up_to_date))
        MainEffect.BadChannelLink ->
            snackbars.showMessage(getString(Res.string.sb_bad_link), SnackbarDuration.Long)
        is MainEffect.UpdateFailed -> {
            val result = snackbars.showMessage(
                message = getString(Res.string.update_failed, effect.reason),
                duration = SnackbarDuration.Long,
                actionLabel = getString(Res.string.retry),
            )

            if (result == SnackbarResult.ActionPerformed) viewModel.startUpdate()
        }
        MainEffect.AskInstallPermission,
        MainEffect.OpenPromotionSettings,
        is MainEffect.Install -> host.handle(effect)
    }
}

/** Does what the app icon's [shortcut] asks. */
private suspend fun handleShortcut(
    shortcut: AppShortcut,
    host: MainHost,
    viewModel: MainViewModel,
    snackbars: SnackbarHostState,
) {
    when (shortcut) {
        AppShortcut.REFRESH -> {
            viewModel.refreshNow()

            // Without a SnackbarHost (iOS) a shown snackbar would suspend here for good.
            if (host.usesSnackbars) snackbars.showMessage(getString(Res.string.refreshing))
        }
        AppShortcut.MAP -> host.openMap()
    }
}

private suspend fun SnackbarHostState.showMessage(
    message: String,
    duration: SnackbarDuration = SnackbarDuration.Short,
    actionLabel: String? = null,
): SnackbarResult = showSnackbar(message, actionLabel, duration = duration)

@Preview(name = "Light", heightDp = 2100)
@Preview(name = "Light Fold", device = FOLDABLE)
@Preview(name = "Dark", heightDp = 2100, uiMode = UI_MODE_NIGHT_YES)
@Composable
private fun MainScreenSinglePlacePreview() = SvitlografTheme {
    MainScreenContent(MainScreenFakes.singlePlace, MainScreenFakes.actions)
}

@Preview(name = "Light", heightDp = 2100)
@Preview(name = "Dark", heightDp = 2100, uiMode = UI_MODE_NIGHT_YES)
@Composable
private fun MainScreenManyPlacesPreview() = SvitlografTheme {
    MainScreenContent(MainScreenFakes.manyPlaces, MainScreenFakes.actions)
}

@Preview(name = "Light", heightDp = 2300)
@Preview(name = "Dark", heightDp = 2300, uiMode = UI_MODE_NIGHT_YES)
@Composable
private fun MainScreenUpdateAndPermissionsPreview() = SvitlografTheme {
    MainScreenContent(MainScreenFakes.updateAndPermissions, MainScreenFakes.actions)
}

@Preview(name = "Light", heightDp = 3000)
@Preview(name = "Dark", heightDp = 3000, uiMode = UI_MODE_NIGHT_YES)
@Composable
private fun MainScreenLiveCountdownAndLooksPreview() = SvitlografTheme {
    MainScreenContent(MainScreenFakes.liveAndLooks, MainScreenFakes.actions)
}
