package app.svitlograf.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.dp

// Segmented list cards (Android 16+ settings look): big outer corners, small inner ones.

val SegSingle: Shape = RoundedCornerShape(28.dp)
val SegTop: Shape = segShape(index = 0, count = 2)
val SegMid: Shape = RoundedCornerShape(6.dp)
val SegBottom: Shape = segShape(index = 1, count = 2)

/** The shape of card [index] in a segmented list of [count] cards. */
fun segShape(index: Int, count: Int): Shape {
    val top = if (index == 0) 28.dp else 6.dp
    val bottom = if (index == count - 1) 28.dp else 6.dp

    return RoundedCornerShape(
        topStart = top,
        topEnd = top,
        bottomEnd = bottom,
        bottomStart = bottom
    )
}
