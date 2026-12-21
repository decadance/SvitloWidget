package app.svitlograf

import android.content.Context
import android.util.AttributeSet
import android.util.TypedValue
import android.view.View
import android.widget.LinearLayout
import androidx.appcompat.widget.AppCompatTextView
import kotlin.math.roundToInt

class HeroColumns(context: Context, attrs: AttributeSet) : LinearLayout(context, attrs) {
    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val mascot = findViewById<View>(R.id.hero_mascot)
        if (mascot != null && mascot.visibility != GONE) {
            val dp = resources.displayMetrics.density
            val width = MeasureSpec.getSize(widthMeasureSpec)
            val params = mascot.layoutParams as LayoutParams
            params.marginStart = (8 * dp).roundToInt()
            params.width = minOf(width * .39f, 160 * dp).roundToInt()
            params.height = (params.width * 1.62f).roundToInt()
        }
        super.onMeasure(widthMeasureSpec, heightMeasureSpec)
    }
}

class HeroCountdown(context: Context, attrs: AttributeSet) : AppCompatTextView(context, attrs) {
    private val maxSize = textSize

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val available = MeasureSpec.getSize(widthMeasureSpec) - compoundPaddingLeft - compoundPaddingRight
        if (available > 2 && text.isNotEmpty()) {
            val size = minOf(maxSize, textSize * (available - 2) / paint.measureText(text.toString()))
            if (kotlin.math.abs(size - textSize) > .5f) setTextSize(TypedValue.COMPLEX_UNIT_PX, size)
        }
        super.onMeasure(widthMeasureSpec, heightMeasureSpec)
    }
}
