package app.svitlograf.ui.component

import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import app.svitlograf.ui.label
import app.svitlograf.ui.system.AppPermission
import org.jetbrains.compose.resources.stringResource

@Composable
actual fun PermissionButtons(permissions: List<AppPermission>, onAllow: (AppPermission) -> Unit) {
    val colors = MaterialTheme.colorScheme

    permissions.forEachIndexed { index, permission ->
        Button(
            onClick = { onAllow(permission) },
            colors = ButtonDefaults.buttonColors(
                containerColor = colors.tertiary,
                contentColor = colors.onTertiary
            ),
            modifier = Modifier.padding(top = if (index == 0) 12.dp else 4.dp),
        ) { Text(stringResource(permission.label)) }
    }
}
