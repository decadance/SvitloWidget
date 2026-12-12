package app.svitlograf

import android.app.Activity
import android.view.Gravity
import android.view.ViewGroup
import android.widget.LinearLayout
import android.widget.TextView
import com.google.android.material.bottomsheet.BottomSheetBehavior
import com.google.android.material.bottomsheet.BottomSheetDialog
import com.google.android.material.button.MaterialButton
import com.google.android.material.color.MaterialColors

/**
 * «Підтримати Світлограф»: three one-time amounts, any of which opens the whole wardrobe, plus «Відновити покупки».
 * Only the Play build opens it ([SupportStore.CAN_SELL]).
 */
object SupportSheet {
    /** Shown when Play has not returned a price yet (no connection, or a build not installed from Play). */
    private val FALLBACK = mapOf("support_49" to "49 ₴", "support_99" to "99 ₴", "support_199" to "199 ₴")
    private val LABELS = mapOf(
        "support_49" to R.string.support_tier_small,
        "support_99" to R.string.support_tier_mid,
        "support_199" to R.string.support_tier_big,
    )

    fun show(activity: Activity, onUnlocked: () -> Unit) {
        if (!Unlocks.selling) return
        val ctx = activity
        val dp = ctx.resources.displayMetrics.density
        fun d(v: Float) = (v * dp).toInt()
        val root = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(d(24f), d(8f), d(24f), d(24f))
        }
        fun col(attr: Int) = MaterialColors.getColor(root, attr)
        root.addView(TextView(ctx).apply {
            setText(R.string.support_title)
            setTextAppearance(com.google.android.material.R.style.TextAppearance_Material3_TitleLarge)
            setPadding(0, d(8f), 0, d(8f))
        })
        root.addView(TextView(ctx).apply {
            setText(if (Unlocks.isSupporter(ctx)) R.string.support_body_owned else R.string.support_body)
            setTextAppearance(com.google.android.material.R.style.TextAppearance_Material3_BodyMedium)
            setPadding(0, 0, 0, d(16f))
        })
        val status = TextView(ctx).apply {
            setTextAppearance(com.google.android.material.R.style.TextAppearance_Material3_BodySmall)
            gravity = Gravity.CENTER
            setPadding(0, d(4f), 0, d(4f))
        }
        lateinit var dialog: BottomSheetDialog
        val buttons = ArrayList<MaterialButton>()
        fun busy(on: Boolean) = buttons.forEach { it.isEnabled = !on }
        fun report(r: SupportStore.Result) {
            busy(false)
            when (r) {
                SupportStore.Result.OK -> {
                    onUnlocked()
                    android.widget.Toast.makeText(ctx, R.string.support_thanks, android.widget.Toast.LENGTH_LONG).show()
                    dialog.dismiss()
                }
                SupportStore.Result.CANCELED -> status.text = ""
                SupportStore.Result.PENDING -> status.setText(R.string.support_pending)
                SupportStore.Result.UNAVAILABLE -> status.setText(R.string.support_unavailable)
                SupportStore.Result.ERROR -> status.setText(R.string.support_error)
            }
        }
        SupportStore.PRODUCTS.forEachIndexed { i, id ->
            val style = if (i == 1) com.google.android.material.R.attr.materialButtonStyle else com.google.android.material.R.attr.materialButtonTonalStyle
            val btn = MaterialButton(ctx, null, style).apply {
                text = ctx.getString(LABELS.getValue(id), SupportStore.price(id) ?: FALLBACK.getValue(id))
                setOnClickListener {
                    busy(true)
                    status.text = ""
                    SupportStore.buy(activity, id) { report(it) }
                }
            }
            buttons += btn
            root.addView(btn, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, d(52f)).apply { bottomMargin = d(8f) })
        }
        root.addView(status)
        val restore = MaterialButton(ctx, null, com.google.android.material.R.attr.materialButtonOutlinedStyle).apply {
            setText(R.string.support_restore)
            setOnClickListener {
                busy(true)
                status.text = ""
                SupportStore.restore(ctx) { r ->
                    if (r == SupportStore.Result.CANCELED) {
                        busy(false)
                        status.setText(R.string.support_restore_none)
                    } else {
                        report(r)
                    }
                }
            }
        }
        buttons += restore
        root.addView(restore, LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
            gravity = Gravity.CENTER_HORIZONTAL
        })
        root.addView(TextView(ctx).apply {
            setText(R.string.support_note)
            setTextAppearance(com.google.android.material.R.style.TextAppearance_Material3_BodySmall)
            setTextColor(col(com.google.android.material.R.attr.colorOnSurfaceVariant))
            gravity = Gravity.CENTER
            setPadding(0, d(8f), 0, 0)
        })
        dialog = BottomSheetDialog(ctx).apply {
            setContentView(root)
            behavior.state = BottomSheetBehavior.STATE_EXPANDED
            behavior.skipCollapsed = true
        }
        dialog.show()
    }
}
