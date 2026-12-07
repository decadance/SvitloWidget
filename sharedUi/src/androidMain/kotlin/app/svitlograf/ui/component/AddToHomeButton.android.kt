package app.svitlograf.ui.component

import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import app.svitlograf.model.WidgetSizeClass
import app.svitlograf.sharedui.resources.Res
import app.svitlograf.sharedui.resources.ic_add
import app.svitlograf.sharedui.resources.looks_add
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.stringResource

@Composable
actual fun AddToHomeButton(size: WidgetSizeClass, onClick: () -> Unit, modifier: Modifier) {
    Button(onClick = onClick, modifier = modifier) {
        Icon(painterResource(Res.drawable.ic_add), contentDescription = null)

        Spacer(Modifier.width(ButtonDefaults.IconSpacing))

        Text(stringResource(Res.string.looks_add))
    }
}
