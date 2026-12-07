package app.svitlograf.ui.component

import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import app.svitlograf.sharedui.resources.Res
import app.svitlograf.sharedui.resources.add_widget
import app.svitlograf.sharedui.resources.delete_place
import app.svitlograf.sharedui.resources.ic_add
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.stringResource

@Composable
actual fun PlaceButtonRow(
    showDelete: Boolean,
    onAddWidget: () -> Unit,
    onDeleteClick: () -> Unit,
) {
    Row(
        Modifier
            .padding(top = 8.dp)
            .fillMaxWidth()
    ) {
        FilledTonalButton(
            onAddWidget,
            Modifier
                .weight(1f)
                .height(52.dp)
                .padding(end = 6.dp)
        ) {
            Icon(
                painterResource(Res.drawable.ic_add),
                null,
                Modifier.size(ButtonDefaults.IconSize)
            )
            Spacer(Modifier.width(ButtonDefaults.IconSpacing))
            Text(stringResource(Res.string.add_widget))
        }

        if (showDelete) {
            TextButton(
                onClick = onDeleteClick,
                colors = ButtonDefaults.textButtonColors(
                    contentColor = MaterialTheme.colorScheme.error
                ),
                modifier = Modifier
                    .weight(1f)
                    .height(52.dp)
                    .padding(start = 6.dp),
            ) { Text(stringResource(Res.string.delete_place)) }
        } else {
            // Keeps "Add widget" at half width, as the old INVISIBLE button did.
            Spacer(Modifier.weight(1f))
        }
    }
}
