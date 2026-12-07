package app.svitlograf.ui.island

import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import app.svitlograf.ui.component.TextInputFocus
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** The keyboard's slide-in animation: it has to finish before the field is scrolled into view. */
private const val KEYBOARD_DELAY_MS = 300L

/**
 * The text-input island. Native fields don't make Compose scroll, so focusing one scrolls the
 * island above the keyboard by itself.
 */
@Composable
internal fun NativeTextField(spec: TextInputSpec, modifier: Modifier = Modifier) {
    val bringIntoView = remember { BringIntoViewRequester() }
    val scope = rememberCoroutineScope()
    val scrollingFocus = TextInputFocus(
        requestKey = spec.focus.requestKey,
        requested = spec.focus.requested,
        onHandled = spec.focus.onHandled,
        onFocusChange = { focused ->
            spec.focus.onFocusChange(focused)

            if (focused) {
                scope.launch {
                    delay(KEYBOARD_DELAY_MS)
                    bringIntoView.bringIntoView()
                }
            }
        },
    )
    val scrolling = TextInputSpec(
        value = spec.value,
        config = spec.config,
        focus = scrollingFocus,
        onValueChange = spec.onValueChange,
    )

    NativeIsland(
        spec = scrolling,
        make = { components, sizing -> components.textInput(scrolling, sizing) },
        modifier = modifier.bringIntoViewRequester(bringIntoView),
    )
}
