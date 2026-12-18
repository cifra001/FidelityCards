package com.fidelity.cards.billing

import android.app.Activity
import android.content.Context
import com.android.billingclient.api.BillingClient
import com.android.billingclient.api.BillingClientStateListener
import com.android.billingclient.api.BillingFlowParams
import com.android.billingclient.api.BillingResult
import com.android.billingclient.api.ConsumeParams
import com.android.billingclient.api.PendingPurchasesParams
import com.android.billingclient.api.ProductDetails
import com.android.billingclient.api.Purchase
import com.android.billingclient.api.PurchasesUpdatedListener
import com.android.billingclient.api.QueryProductDetailsParams
import com.android.billingclient.api.QueryPurchasesParams

/**
 * "Buy me a coffee" through Google Play Billing (Play Billing Library 8).
 *
 * Every coffee is a one-time product that is CONSUMED right after the purchase, so the
 * same product can be bought again. Consuming also acknowledges the purchase: a purchase
 * that is not acknowledged within 3 days is refunded automatically by Google Play.
 *
 * All BillingClient callbacks arrive on the main thread.
 */
class CoffeeBilling(
    context: Context,
    private val productIds: List<String>
) : PurchasesUpdatedListener {

    enum class Event { THANK_YOU, PENDING, CANCELLED, FAILED }

    /** Receives the outcome of a purchase started with [buy]. */
    var onEvent: ((Event) -> Unit)? = null

    private var connecting = false

    private val client: BillingClient = BillingClient.newBuilder(context.applicationContext)
        .setListener(this)
        .enablePendingPurchases(PendingPurchasesParams.newBuilder().enableOneTimeProducts().build())
        .enableAutoServiceReconnection()
        .build()

    // ── Connection ─────────────────────────────────────────────────────────

    /** Connects to Google Play if needed, then runs [onReady]; runs [onUnavailable] if Play cannot be used. */
    fun connect(onReady: () -> Unit, onUnavailable: () -> Unit) {
        if (client.isReady) { onReady(); return }
        if (connecting) return
        connecting = true
        var answered = false
        client.startConnection(object : BillingClientStateListener {
            override fun onBillingSetupFinished(result: BillingResult) {
                connecting = false
                if (answered) return
                answered = true
                if (result.responseCode == BillingClient.BillingResponseCode.OK) {
                    onReady()
                    consumeLeftovers()
                } else {
                    onUnavailable()
                }
            }

            override fun onBillingServiceDisconnected() {
                connecting = false // automatic reconnection is enabled on the client
            }
        })
    }

    /** Call from Activity.onDestroy. */
    fun release() {
        onEvent = null
        if (client.isReady) client.endConnection()
    }

    // ── Products ───────────────────────────────────────────────────────────

    /** Loads the coffee products from Google Play, ordered like [productIds]. Empty list on any problem. */
    fun queryProducts(onResult: (List<ProductDetails>) -> Unit) {
        val products = productIds.map { id ->
            QueryProductDetailsParams.Product.newBuilder()
                .setProductId(id)
                .setProductType(BillingClient.ProductType.INAPP)
                .build()
        }
        val params = QueryProductDetailsParams.newBuilder().setProductList(products).build()
        client.queryProductDetailsAsync(params) { result, queryResult ->
            val list = if (result.responseCode == BillingClient.BillingResponseCode.OK) {
                @Suppress("DEPRECATION")
                queryResult.productDetailsList.filter { it.oneTimePurchaseOfferDetails != null }
            } else {
                emptyList()
            }
            onResult(list.sortedBy { productIds.indexOf(it.productId) })
        }
    }

    /** Opens the Google Play purchase sheet. The outcome arrives through [onEvent]. */
    fun buy(activity: Activity, product: ProductDetails) {
        // One-time products carry an offer token: Google asks to pass it to the billing flow
        @Suppress("DEPRECATION")
        val offerToken = product.oneTimePurchaseOfferDetails?.offerToken
        val productParams = BillingFlowParams.ProductDetailsParams.newBuilder()
            .setProductDetails(product)
            .apply { if (!offerToken.isNullOrEmpty()) setOfferToken(offerToken) }
            .build()
        val params = BillingFlowParams.newBuilder()
            .setProductDetailsParamsList(listOf(productParams))
            .build()
        val result = client.launchBillingFlow(activity, params)
        if (result.responseCode != BillingClient.BillingResponseCode.OK) {
            onEvent?.invoke(Event.FAILED)
        }
    }

    // ── Purchase results ───────────────────────────────────────────────────

    override fun onPurchasesUpdated(result: BillingResult, purchases: MutableList<Purchase>?) {
        when (result.responseCode) {
            BillingClient.BillingResponseCode.OK ->
                purchases?.forEach { handle(it, notify = true) }
            BillingClient.BillingResponseCode.USER_CANCELED ->
                onEvent?.invoke(Event.CANCELLED)
            BillingClient.BillingResponseCode.ITEM_ALREADY_OWNED ->
                // An earlier coffee was paid but never consumed: consume it now so the
                // product becomes purchasable again.
                consumeLeftovers(notify = true)
            else ->
                onEvent?.invoke(Event.FAILED)
        }
    }

    private fun handle(purchase: Purchase, notify: Boolean) {
        when (purchase.purchaseState) {
            Purchase.PurchaseState.PURCHASED -> consume(purchase, notify)
            Purchase.PurchaseState.PENDING -> if (notify) onEvent?.invoke(Event.PENDING)
            else -> Unit
        }
    }

    private fun consume(purchase: Purchase, notify: Boolean) {
        val params = ConsumeParams.newBuilder().setPurchaseToken(purchase.purchaseToken).build()
        client.consumeAsync(params) { result, _ ->
            if (notify) {
                onEvent?.invoke(
                    if (result.responseCode == BillingClient.BillingResponseCode.OK) Event.THANK_YOU
                    else Event.FAILED
                )
            }
        }
    }

    /**
     * Consumes coffees that were paid but not consumed yet (app closed during the purchase,
     * or a pending payment that has just been completed).
     */
    private fun consumeLeftovers(notify: Boolean = false) {
        val params = QueryPurchasesParams.newBuilder()
            .setProductType(BillingClient.ProductType.INAPP)
            .build()
        client.queryPurchasesAsync(params) { result, purchases ->
            if (result.responseCode == BillingClient.BillingResponseCode.OK) {
                purchases
                    .filter { p -> p.products.any { it in productIds } }
                    .forEach { handle(it, notify) }
            }
        }
    }
}
