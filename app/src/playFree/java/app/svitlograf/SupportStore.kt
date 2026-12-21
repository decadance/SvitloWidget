package app.svitlograf

import android.app.Activity
import android.content.Context

/** The Play build without `-Pbilling` (closed alpha): no billing library, nothing to buy, every item free. */
object SupportStore {
    const val CAN_SELL = false
    val PRODUCTS: List<String> = emptyList()

    enum class Result { OK, EMPTY, CANCELED, PENDING, UNAVAILABLE, ERROR }

    fun start(ctx: Context, onChange: () -> Unit) = Unit
    fun detach(listener: () -> Unit) = Unit
    fun prepare(ctx: Context, done: (Result) -> Unit) = done(Result.UNAVAILABLE)
    fun price(productId: String): String? = null
    fun buy(activity: Activity, productId: String, onResult: (Result) -> Unit) = onResult(Result.UNAVAILABLE)
}
