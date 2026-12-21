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
    const val CAN_SELL = !BuildConfig.ALPHA_ONLY
    val PRODUCTS = listOf("support_49", "support_99", "support_199")

    enum class Result { OK, EMPTY, CANCELED, PENDING, UNAVAILABLE, ERROR }

    private val main by lazy { Handler(Looper.getMainLooper()) }
    private var client: BillingClient? = null
    private var appCtx: Context? = null
    private val details = HashMap<String, ProductDetails>()
    private var listener: (() -> Unit)? = null
    private val connecting = mutableListOf<(Boolean) -> Unit>()
    private var inventoryVersion = 0L
    private var pendingBuy: ((Result) -> Unit)? = null

    fun start(ctx: Context, onChange: () -> Unit) {
        appCtx = ctx.applicationContext
        listener = onChange
        connect { ok -> if (ok) refresh(null) }
    }

    fun detach(listener: () -> Unit) {
        if (this.listener === listener) this.listener = null
    }

    private fun ProductDetails.offer() = oneTimePurchaseOfferDetails ?: oneTimePurchaseOfferDetailsList?.singleOrNull()

    fun price(productId: String): String? = details[productId]?.offer()?.formattedPrice

    fun prepare(ctx: Context, done: (Result) -> Unit) {
        restore(ctx) { state ->
            if (state != Result.EMPTY) return@restore done(state)
            queryDetails { done(if (PRODUCTS.any { price(it) != null }) state else Result.UNAVAILABLE) }
        }
    }

    fun buy(activity: Activity, productId: String, onResult: (Result) -> Unit) {
        if (!CAN_SELL || productId !in PRODUCTS) return onResult(Result.UNAVAILABLE)
        val pd = details[productId] ?: return onResult(Result.UNAVAILABLE)
        restore(activity) { state ->
            when {
                state != Result.EMPTY -> onResult(state)
                pendingBuy != null || activity.isFinishing || activity.isDestroyed -> onResult(Result.UNAVAILABLE)
                else -> launch(activity, pd, onResult)
            }
        }
    }

    private fun restore(ctx: Context, onDone: (Result) -> Unit) {
        appCtx = ctx.applicationContext
        connect { ok -> if (ok) refresh(onDone) else onDone(Result.UNAVAILABLE) }
    }

    private fun launch(activity: Activity, pd: ProductDetails, onResult: (Result) -> Unit) {
        val offer = pd.offer() ?: return onResult(Result.UNAVAILABLE)
        val product = BillingFlowParams.ProductDetailsParams.newBuilder().setProductDetails(pd)
        offer.offerToken?.takeIf { it.isNotBlank() }?.let { product.setOfferToken(it) }
        val params = BillingFlowParams.newBuilder()
            .setProductDetailsParamsList(listOf(product.build()))
            .build()
        pendingBuy = onResult
        val r = client?.launchBillingFlow(activity, params)
        if (r == null || r.responseCode != BillingClient.BillingResponseCode.OK) {
            pendingBuy = null
            if (r?.responseCode == BillingClient.BillingResponseCode.ITEM_ALREADY_OWNED) refresh(onResult)
            else onResult(Result.UNAVAILABLE)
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
        connecting += then
        if (connecting.size > 1) return
        c.startConnection(object : BillingClientStateListener {
            override fun onBillingSetupFinished(result: BillingResult) {
                val ok = result.responseCode == BillingClient.BillingResponseCode.OK
                main.post {
                    val waiting = connecting.toList()
                    connecting.clear()
                    waiting.forEach { it(ok) }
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
            main.post {
                details.clear()
                if (result.responseCode == BillingClient.BillingResponseCode.OK) {
                    found.productDetailsList.forEach { details[it.productId] = it }
                }
                done()
            }
        }
    }

    /** Re-reads owned purchases from Play and updates the cached flag. */
    private fun refresh(onDone: ((Result) -> Unit)?) {
        val c = client ?: return run { onDone?.invoke(Result.UNAVAILABLE) }
        val version = inventoryVersion
        c.queryPurchasesAsync(QueryPurchasesParams.newBuilder().setProductType(BillingClient.ProductType.INAPP).build()) { result, purchases ->
            main.post {
                if (result.responseCode != BillingClient.BillingResponseCode.OK) {
                    onDone?.invoke(Result.ERROR)
                    return@post
                }
                // A checkout completed while this snapshot was in flight.
                if (inventoryVersion != version) return@post refresh(onDone)
                val state = handle(purchases)
                onDone?.invoke(state)
            }
        }
    }

    private fun onPurchases(result: BillingResult, purchases: List<Purchase>?) {
        val cb = pendingBuy
        pendingBuy = null
        when (result.responseCode) {
            BillingClient.BillingResponseCode.OK -> {
                inventoryVersion++
                val state = handle(purchases.orEmpty(), onlyAdd = true)
                cb?.invoke(if (state == Result.EMPTY) Result.ERROR else state)
            }
            BillingClient.BillingResponseCode.USER_CANCELED -> cb?.invoke(Result.CANCELED)
            BillingClient.BillingResponseCode.ITEM_ALREADY_OWNED -> refresh(cb)
            else -> cb?.invoke(Result.ERROR)
        }
    }

    private fun handle(purchases: List<Purchase>, onlyAdd: Boolean = false): Result {
        val ctx = appCtx ?: return Result.UNAVAILABLE
        val relevant = purchases.filter { p -> p.productsList.any { it.productId in PRODUCTS || it.productId == Unlocks.ALPHA_PRODUCT } }
        val support = relevant.filter { it.purchaseState == Purchase.PurchaseState.PURCHASED }
        support.filterNot { it.isAcknowledged }.forEach { p ->
            client?.acknowledgePurchase(AcknowledgePurchaseParams.newBuilder().setPurchaseToken(p.purchaseToken).build()) { }
        }
        val old = Unlocks.access(ctx)
        val ids = support.flatMap { it.productsList }.map { it.productId }
        val next = old.inventory(
            purchased = ids.any { it in PRODUCTS },
            waiting = relevant.any { it.purchaseState == Purchase.PurchaseState.PENDING },
            incremental = onlyAdd,
            promo = Unlocks.ALPHA_PRODUCT in ids,
        )
        if (old.alpha != next.alpha || old.paid != next.paid) Unlocks.saveAccess(ctx, next)
        if (old.unlocked != next.unlocked) notifyChange()
        return when {
            next.canBuy -> Result.EMPTY
            next.unlocked -> Result.OK
            else -> Result.PENDING
        }
    }

    private fun notifyChange() { listener?.invoke() }
}
