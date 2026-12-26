package app.svitlograf

import android.app.Activity
import android.content.Context
import android.graphics.drawable.GradientDrawable
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.*
import com.google.android.material.R.attr
import com.google.android.material.button.MaterialButton
import com.google.android.material.button.MaterialButtonToggleGroup
import com.google.android.material.color.MaterialColors
import kotlin.math.roundToInt

internal fun Context.px(dp: Int) = (resources.displayMetrics.density * dp).roundToInt()
internal fun View.tone(key: Int) = MaterialColors.getColor(this, key)
internal fun Context.rounded(fill: Int, radius: Int) = GradientDrawable().apply {
    cornerRadius = px(radius).toFloat()
    setColor(fill)
}
internal fun Context.caption(label: Int, size: Int = 14, bold: Boolean = false) = TextView(this).apply {
    setText(label)
    textSize = size.toFloat()
    setTextColor(tone(if (bold) attr.colorOnSurface else attr.colorOnSurfaceVariant))
    if (bold) setTypeface(android.graphics.Typeface.create("sans-serif-medium", android.graphics.Typeface.NORMAL))
}
internal fun Context.action(label: Int, style: Int = attr.materialButtonTonalStyle) =
    MaterialButton(this, null, style).apply {
        setText(label)
        minWidth = 0
        minimumHeight = px(48)
    }

// MaterialButtonToggleGroup resets ellipsize when adding a child. Size the finished
// group, and stack choices if the longest label cannot fit its share of the row.
internal fun MaterialButtonToggleGroup.fitLabels() {
    if (childCount == 0) return
    val buttons = List(childCount) { getChildAt(it) as MaterialButton }
    val needed = buttons.maxOf {
        it.paint.measureText(it.text.toString()) + it.paddingStart + it.paddingEnd
    } * childCount
    buttons.forEach { it.setSingleLine(false); it.ellipsize = null }
    addOnLayoutChangeListener { _, left, _, right, _, _, _, _, _ ->
        val width = right - left - paddingStart - paddingEnd
        if (width <= 0) return@addOnLayoutChangeListener
        val stack = needed > width
        val target = if (stack) LinearLayout.VERTICAL else LinearLayout.HORIZONTAL
        if (orientation != target) {
            orientation = target
            buttons.forEach {
                it.layoutParams = LinearLayout.LayoutParams(if (stack) -1 else 0, -2, if (stack) 0f else 1f)
            }
        }
    }
}

internal fun Activity.options(labels: List<Int>, selected: Int, changed: (Int) -> Unit) =
    MaterialButtonToggleGroup(this).apply {
        isSingleSelection = true
        isSelectionRequired = true
        isSaveFromParentEnabled = false
        labels.forEach { label ->
            val button = layoutInflater.inflate(R.layout.item_toggle, this, false) as MaterialButton
            button.id = View.generateViewId()
            button.setText(label)
            addView(button)
        }
        fitLabels()
        check(getChildAt(selected).id)
        addOnButtonCheckedListener { group, id, checked ->
            if (checked) changed(group.indexOfChild(group.findViewById(id)))
        }
    }

internal fun Context.landscape() = ImageView(this).apply {
    scaleType = ImageView.ScaleType.CENTER_CROP
    setImageResource(R.drawable.look_meadow)
}

internal fun Context.lookBanner() = FrameLayout(this).apply {
    background = rounded(tone(attr.colorSurfaceContainer), 24)
    clipToOutline = true
    addView(landscape(), -1, -1)
}
