package app.svitlograf.ui.component

import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import app.svitlograf.sharedui.resources.Res
import app.svitlograf.sharedui.resources.check_updates
import app.svitlograf.sharedui.resources.privacy_policy
import org.jetbrains.compose.resources.stringResource

@Composable
actual fun FooterLinks(onCheckUpdates: (() -> Unit)?, onOpenPrivacy: () -> Unit) {
    Row(Modifier.padding(top = 4.dp)) {
        onCheckUpdates?.let { TextButton(it) { Text(stringResource(Res.string.check_updates)) } }
        TextButton(onOpenPrivacy) { Text(stringResource(Res.string.privacy_policy)) }
    }
}
