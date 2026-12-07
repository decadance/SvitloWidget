@file:OptIn(InternalComposeUiApi::class)

package app.svitlograf

import android.app.Activity
import android.graphics.Bitmap
import android.graphics.Canvas
import android.os.Looper
import android.view.View
import android.view.View.MeasureSpec
import android.view.ViewGroup
import androidx.compose.ui.InternalComposeUiApi
import androidx.compose.ui.platform.ViewRootForTest
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import java.io.File
import java.util.concurrent.TimeUnit
import org.robolectric.Shadows.shadowOf

/** Tallest capture, px: keeps a runaway scroll range from allocating a huge bitmap. */
private const val MAX_CAPTURE_HEIGHT = 12000

fun composeRoot(view: View): ViewRootForTest? = when (view) {
    is ViewRootForTest -> view
    is ViewGroup -> (0 until view.childCount).firstNotNullOfOrNull {
        composeRoot(view.getChildAt(it))
    }
    else -> null
}

fun semanticsNodes(activity: Activity): List<SemanticsNode> {
    val root = composeRoot(activity.window.decorView)
        ?.semanticsOwner
        ?.unmergedRootSemanticsNode
        ?: return emptyList()

    fun walk(node: SemanticsNode): List<SemanticsNode> =
        listOf(node) + node.children.flatMap(::walk)

    return walk(root)
}

fun texts(activity: Activity): List<String> = semanticsNodes(activity).flatMap { node ->
    node.config.getOrNull(SemanticsProperties.Text)?.map { it.text }.orEmpty()
}

fun maxScroll(activity: Activity): Int = semanticsNodes(activity)
    .mapNotNull { node ->
        node.config.getOrNull(SemanticsProperties.VerticalScrollAxisRange)?.maxValue?.invoke()
    }
    .maxOrNull()
    ?.toInt()
    ?: 0

/**
 * Two passes: lay out at screen height to read the scroll range, then at screen height + range
 * and draw it all.
 */
fun captureFull(activity: Activity, file: File) {
    val decor = activity.window.decorView
    val metrics = activity.resources.displayMetrics
    val width = metrics.widthPixels
    val height = metrics.heightPixels

    fun layOut(layoutHeight: Int) {
        decor.measure(
            MeasureSpec.makeMeasureSpec(width, MeasureSpec.EXACTLY),
            MeasureSpec.makeMeasureSpec(layoutHeight, MeasureSpec.EXACTLY),
        )
        decor.layout(0, 0, width, layoutHeight)
        shadowOf(Looper.getMainLooper()).idle()
    }

    layOut(height)
    val fullHeight = (height + maxScroll(activity)).coerceAtMost(MAX_CAPTURE_HEIGHT)
    layOut(fullHeight)
    layOut(fullHeight)

    val bitmap = Bitmap.createBitmap(width, fullHeight, Bitmap.Config.ARGB_8888)
    decor.draw(Canvas(bitmap))
    file.outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
}

/**
 * Lets the main looper and the background work finish: the widget previews are composed on
 * `Dispatchers.Default`, which a paused looper's `idle()` neither waits for nor advances the clock
 * for (the frames their results schedule). Sleeps, then runs the looper a little, repeatedly.
 */
fun settle() {
    repeat(SETTLE_ROUNDS) {
        Thread.sleep(SETTLE_SLEEP_MS)
        shadowOf(Looper.getMainLooper()).idleFor(SETTLE_IDLE_MS, TimeUnit.MILLISECONDS)
    }
}

private const val SETTLE_ROUNDS = 40
private const val SETTLE_SLEEP_MS = 50L
private const val SETTLE_IDLE_MS = 20L
