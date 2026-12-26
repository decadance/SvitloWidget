package app.svitlograf

import android.content.Context
import android.util.AttributeSet
import android.util.TypedValue
import androidx.appcompat.widget.AppCompatTextView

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
