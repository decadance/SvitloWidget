package app.svitlograf.ui.preview

import android.content.Context
import android.content.ContextWrapper
import android.util.AttributeSet
import android.view.LayoutInflater
import android.view.View

/**
 * [base] whose [LayoutInflater] makes plain platform views. Android Studio previews (layoutlib) of
 * an AppCompat-themed app swap in AppCompat views, whose setters RemoteViews refuses (e.g.
 * `AppCompatImageView.setImageResource`); RemoteViews applied with this context inflate with this
 * inflater instead. For previews only: on a device the application context does the same.
 */
class PlatformViewsContext(base: Context) : ContextWrapper(base) {
    private val inflater by lazy { PlatformInflater(this) }

    override fun getSystemService(name: String): Any? =
        if (name == LAYOUT_INFLATER_SERVICE) inflater else super.getSystemService(name)

    /** Makes `<ImageView>` and the like from the platform packages, as a device's inflater does. */
    private class PlatformInflater(ctx: Context) : LayoutInflater(ctx) {
        override fun cloneInContext(newContext: Context): LayoutInflater =
            PlatformInflater(newContext)

        override fun onCreateView(name: String, attrs: AttributeSet): View =
            PREFIXES.firstNotNullOfOrNull { prefix ->
                runCatching { createView(name, prefix, attrs) }.getOrNull()
            } ?: super.onCreateView(name, attrs)

        private companion object {
            /** Where unqualified tags are looked up before `android.view.`. */
            val PREFIXES = listOf("android.widget.", "android.webkit.", "android.app.")
        }
    }
}
