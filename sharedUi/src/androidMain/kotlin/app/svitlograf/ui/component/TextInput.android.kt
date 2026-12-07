package app.svitlograf.ui.component

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp

@Composable
actual fun TextInput(
    value: String,
    onValueChange: (String) -> Unit,
    config: TextInputConfig,
    modifier: Modifier,
    focus: TextInputFocus,
) {
    val focusManager = LocalFocusManager.current
    val focusRequester = remember { FocusRequester() }

    LaunchedEffect(focus.requestKey) {
        if (focus.requested) {
            focusRequester.requestFocus()
            focus.onHandled()
        }
    }

    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        label = { Text(config.label) },
        placeholder = { Text(config.placeholder) },
        singleLine = true,
        shape = RoundedCornerShape(16.dp),
        keyboardOptions = config.kind.keyboardOptions(),
        keyboardActions = KeyboardActions(onDone = {
            config.onDone()
            focusManager.clearFocus()
        }),
        modifier = modifier
            .fillMaxWidth()
            .focusRequester(focusRequester)
            .onFocusChanged { focusState -> focus.onFocusChange(focusState.isFocused) },
    )
}

private fun TextInputKind.keyboardOptions(): KeyboardOptions = when (this) {
    TextInputKind.Name -> KeyboardOptions(
        capitalization = KeyboardCapitalization.Sentences,
        imeAction = ImeAction.Done
    )
    TextInputKind.Link -> KeyboardOptions(
        keyboardType = KeyboardType.Uri,
        imeAction = ImeAction.Done,
    )
}
