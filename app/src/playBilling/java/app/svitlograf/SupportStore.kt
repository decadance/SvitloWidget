package app.svitlograf

import android.app.Activity
import android.content.Context
import android.os.Handler
import android.os.Looper
import com.android.billingclient.api.AcknowledgePurchaseParams
import com.android.billingclient.api.BillingClient
import com.android.billingclient.api.BillingClientStateListener
import com.android.billingclient.api.BillingFlowParams
import com.android.billingclient.api.BillingResult
import com.android.billingclient.api.PendingPurchasesParams
import com.android.billingclient.api.ProductDetails
import com.android.billingclient.api.Purchase
import com.android.billingclient.api.QueryProductDetailsParams
import com.android.billingclient.api.QueryPurchasesParams

/**
 * Google Play support purchases: three one-time, non-consumable products. Any of them opens the whole wardrobe
 * ([Unlocks]). Purchases are acknowledged (never consumed), cached in prefs for offline use and re-checked with Play
 * on every start, so a refund closes the wardrobe again.
 */
object SupportStore {
    const val CAN_SELL = true
    val PRODUCTS = listOf("support_49", "support_99", "support_199")

    enum class Result { OK, CANCELED, PENDING, UNAVAILABLE, ERROR }

    private val main = Handler(Looper.getMainLooper())
    private var client: BillingClient? = null
    private var appCtx: Context? = null
    private val details = HashMap<String, ProductDetails>()
    private var listener: (() -> Unit)? = null
    private var pendingBuy: ((Result) -> Unit)? = null

    fun start(ctx: Context, onChange: () -> Unit) {
        appCtx = ctx.applicationContext
        listener = onChange
        connect { ok -> if (ok) refresh(null) }
    }

    fun price(productId: String): String? = details[productId]?.oneTimePurchaseOfferDetails?.formattedPrice

    fun buy(activity: Activity, productId: String, onResult: (Result) -> Unit) {
        connect { ok ->
            if (!ok) return@connect onResult(Result.UNAVAILABLE)
            val pd = details[productId]
            if (pd == null) {
                queryDetails { main.post { details[productId]?.let { launch(activity, it, onResult) } ?: onResult(Result.UNAVAILABLE) } }
            } else {
                launch(activity, pd, onResult)
            }
        }
    }

    fun restore(ctx: Context, onDone: (Result) -> Unit) {
        appCtx = ctx.applicationContext
        connect { ok -> if (ok) refresh(onDone) else onDone(Result.UNAVAILABLE) }
    }

    private fun launch(activity: Activity, pd: ProductDetails, onResult: (Result) -> Unit) {
        val params = BillingFlowParams.newBuilder()
            .setProductDetailsParamsList(listOf(BillingFlowParams.ProductDetailsParams.newBuilder().setProductDetails(pd).build()))
            .build()
        pendingBuy = onResult
        val r = client?.launchBillingFlow(activity, params)
        if (r == null || r.responseCode != BillingClient.BillingResponseCode.OK) {
            pendingBuy = null
            onResult(if (r?.responseCode == BillingClient.BillingResponseCode.ITEM_ALREADY_OWNED) Result.OK else Result.UNAVAILABLE)
            if (r?.responseCode == BillingClient.BillingResponseCode.ITEM_ALREADY_OWNED) refresh(null)
        }
    }

    private fun connect(then: (Boolean) -> Unit) {
        val ctx = appCtx ?: return then(false)
        val c = client ?: BillingClient.newBuilder(ctx)
            .setListener { result, purchases -> main.post { onPurchases(result, purchases) } }
            .enablePendingPurchases(PendingPurchasesParams.newBuilder().enableOneTimeProducts().build())
            .enableAutoServiceReconnection()
            .build()
            .also { client = it }
        if (c.isReady) return then(true)
        c.startConnection(object : BillingClientStateListener {
            override fun onBillingSetupFinished(result: BillingResult) {
                val ok = result.responseCode == BillingClient.BillingResponseCode.OK
                main.post {
                    if (ok) queryDetails { main.post { notifyChange() } }
                    then(ok)
                }
            }

            override fun onBillingServiceDisconnected() = Unit
        })
    }

    private fun queryDetails(done: () -> Unit) {
        val c = client ?: return done()
        val params = QueryProductDetailsParams.newBuilder()
            .setProductList(
                PRODUCTS.map {
                    QueryProductDetailsParams.Product.newBuilder()
                        .setProductId(it)
                        .setProductType(BillingClient.ProductType.INAPP)
                        .build()
                },
            )
            .build()
        c.queryProductDetailsAsync(params) { result, found ->
            if (result.responseCode == BillingClient.BillingResponseCode.OK) {
                found.productDetailsList.forEach { details[it.productId] = it }
            }
            done()
        }
    }

    /** Re-reads owned purchases from Play and updates the cached flag. */
    private fun refresh(onDone: ((Result) -> Unit)?) {
        val c = client ?: return run { onDone?.invoke(Result.UNAVAILABLE) }
        c.queryPurchasesAsync(QueryPurchasesParams.newBuilder().setProductType(BillingClient.ProductType.INAPP).build()) { result, purchases ->
            main.post {
                if (result.responseCode != BillingClient.BillingResponseCode.OK) {
                    onDone?.invoke(Result.ERROR)
                    return@post
                }
                val owned = handle(purchases)
                onDone?.invoke(if (owned) Result.OK else Result.CANCELED)
            }
        }
    }

    private fun onPurchases(result: BillingResult, purchases: List<Purchase>?) {
        val cb = pendingBuy
        pendingBuy = null
        when (result.responseCode) {
            BillingClient.BillingResponseCode.OK -> {
                val list = purchases.orEmpty()
                val owned = handle(list, onlyAdd = true)
                val pending = list.any { it.purchaseState == Purchase.PurchaseState.PENDING }
                cb?.invoke(if (owned) Result.OK else if (pending) Result.PENDING else Result.ERROR)
            }
            BillingClient.BillingResponseCode.USER_CANCELED -> cb?.invoke(Result.CANCELED)
            BillingClient.BillingResponseCode.ITEM_ALREADY_OWNED -> {
                refresh(null)
                cb?.invoke(Result.OK)
            }
            else -> cb?.invoke(Result.ERROR)
        }
    }

    /** Acknowledges new support purchases and stores whether any is owned. Returns that flag. */
    private fun handle(purchases: List<Purchase>, onlyAdd: Boolean = false): Boolean {
        val ctx = appCtx ?: return false
        val support = purchases.filter { p -> p.products.any { it in PRODUCTS } && p.purchaseState == Purchase.PurchaseState.PURCHASED }
        support.filterNot { it.isAcknowledged }.forEach { p ->
            client?.acknowledgePurchase(AcknowledgePurchaseParams.newBuilder().setPurchaseToken(p.purchaseToken).build()) { }
        }
        val owned = support.isNotEmpty()
        if (owned || !onlyAdd) {
            val was = Unlocks.isSupporter(ctx)
            Unlocks.setSupporter(ctx, owned)
            if (was != owned) notifyChange()
        }
        return owned
    }

    private fun notifyChange() { listener?.invoke() }
}
