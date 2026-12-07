package app.svitlograf.ui.component

/** What a [TextInput] edits, which picks its keyboard. */
enum class TextInputKind {
    /** Free text, capitalised by sentence. */
    Name,

    /** A web address or channel name. */
    Link,
}

/**
 * How a [TextInput] is set up: the [label] and [placeholder] it shows, the [kind] of text it takes
 * and what [onDone] does when the user presses Done.
 */
class TextInputConfig(
    val label: String,
    val placeholder: String,
    val kind: TextInputKind,
    val onDone: () -> Unit,
)

/**
 * How a [TextInput] takes focus and reports focus changes: it takes focus once per [requestKey]
 * while [requested], then calls [onHandled]; [onFocusChange] gets every focus change.
 */
class TextInputFocus(
    val requestKey: Any?,
    val requested: Boolean,
    val onHandled: () -> Unit,
    val onFocusChange: (Boolean) -> Unit,
) {
    companion object {
        val NONE = TextInputFocus(
            requestKey = null,
            requested = false,
            onHandled = {},
            onFocusChange = {},
        )
    }
}
