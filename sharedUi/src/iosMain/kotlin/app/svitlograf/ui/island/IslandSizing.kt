package app.svitlograf.ui.island

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

/** The height in points a native view's content needs, reported by Swift for [NativeIsland]. */
class IslandSizing {
    internal var reportedHeight: Double? by mutableStateOf(null)
        private set

    /** An empty content reports 0; only the layout before the first real one is ignored. */
    fun report(height: Double) {
        if (height > 0 || reportedHeight != null) reportedHeight = height
    }
}
