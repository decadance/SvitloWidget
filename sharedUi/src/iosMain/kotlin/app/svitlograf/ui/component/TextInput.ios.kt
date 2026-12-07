package app.svitlograf.ui.component

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Modifier
import app.svitlograf.ui.island.NativeTextField
import app.svitlograf.ui.island.TextInputSpec

@Composable
actual fun TextInput(
    value: String,
    onValueChange: (String) -> Unit,
    config: TextInputConfig,
    modifier: Modifier,
    focus: TextInputFocus,
) {
    val spec = TextInputSpec(value, config, focus, onValueChange)

    LaunchedEffect(focus.requestKey) { if (focus.requested) focus.onHandled() }

    NativeTextField(spec, modifier)
}
