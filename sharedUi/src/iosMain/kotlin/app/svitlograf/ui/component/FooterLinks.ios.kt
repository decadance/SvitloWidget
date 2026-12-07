package app.svitlograf.ui.component

import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import app.svitlograf.sharedui.resources.Res
import app.svitlograf.sharedui.resources.check_updates
import app.svitlograf.sharedui.resources.privacy_policy
import app.svitlograf.ui.island.ButtonItem
import app.svitlograf.ui.island.ButtonRole
import app.svitlograf.ui.island.ButtonRowLayout
import app.svitlograf.ui.island.ButtonRowSpec
import app.svitlograf.ui.island.NativeIsland
import org.jetbrains.compose.resources.stringResource

@Composable
actual fun FooterLinks(onCheckUpdates: (() -> Unit)?, onOpenPrivacy: () -> Unit) {
    val updatesLabel = stringResource(Res.string.check_updates)
    val privacyLabel = stringResource(Res.string.privacy_policy)
    val spec = ButtonRowSpec(
        items = buildList {
            onCheckUpdates?.let { add(ButtonItem(updatesLabel, ButtonRole.Text, onClick = it)) }

            add(ButtonItem(privacyLabel, ButtonRole.Text, onClick = onOpenPrivacy))
        },
        layout = ButtonRowLayout.Flow,
    )

    NativeIsland(
        spec = spec,
        make = { components, sizing -> components.buttonRow(spec, sizing) },
        modifier = Modifier.padding(top = 4.dp),
    )
}
