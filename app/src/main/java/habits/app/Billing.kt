package habits.app

import android.app.Activity
import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.android.billingclient.api.BillingClient
import com.android.billingclient.api.BillingClientStateListener
import com.android.billingclient.api.BillingFlowParams
import com.android.billingclient.api.BillingResult
import com.android.billingclient.api.ConsumeParams
import com.android.billingclient.api.PendingPurchasesParams
import com.android.billingclient.api.ProductDetails
import com.android.billingclient.api.Purchase
import com.android.billingclient.api.QueryProductDetailsParams
import com.android.billingclient.api.QueryPurchasesParams
import com.android.billingclient.api.consumePurchase
import com.android.billingclient.api.queryProductDetails
import com.android.billingclient.api.queryPurchasesAsync
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

/**
 * Optional donations through Google Play (consumable, so people can give more than once).
 * Nothing in the app is locked; the app is free with every feature (Dave, 21 Dec 2026).
 * Product ids must match the Play Console.
 */
class Billing(context: Context, private val settings: Settings, private val scope: CoroutineScope) {
    companion object {
        val DONATIONS = listOf("donate_small", "donate_medium", "donate_large")
        /** Shown until Google Play gives the real local prices. */
        val FALLBACK = mapOf("donate_small" to "£0.99", "donate_medium" to "£2.99", "donate_large" to "£4.99")
    }

    var prices by mutableStateOf<Map<String, String>>(emptyMap())
        private set
    var message by mutableStateOf<String?>(null)

    private var details: Map<String, ProductDetails> = emptyMap()

    private val client: BillingClient = BillingClient.newBuilder(context)
        .setListener { result, purchases -> if (result.responseCode == BillingClient.BillingResponseCode.OK) purchases?.forEach { handle(it, true) } else explain(result) }
        .enablePendingPurchases(PendingPurchasesParams.newBuilder().enableOneTimeProducts().build())
        .enableAutoServiceReconnection()
        .build()

    fun connect() {
        if (client.isReady) { refresh(); return }
        client.startConnection(object : BillingClientStateListener {
            override fun onBillingSetupFinished(result: BillingResult) { if (result.responseCode == BillingClient.BillingResponseCode.OK) refresh() }
            override fun onBillingServiceDisconnected() {}
        })
    }

    private fun refresh() = scope.launch {
        runCatching {
            val products = DONATIONS.map { QueryProductDetailsParams.Product.newBuilder().setProductId(it).setProductType(BillingClient.ProductType.INAPP).build() }
            val r = client.queryProductDetails(QueryProductDetailsParams.newBuilder().setProductList(products).build())
            details = r.productDetailsList.orEmpty().associateBy { it.productId }
            prices = details.mapValues { it.value.oneTimePurchaseOfferDetails?.formattedPrice ?: "" }
            client.queryPurchasesAsync(QueryPurchasesParams.newBuilder().setProductType(BillingClient.ProductType.INAPP).build())
                .purchasesList.forEach { handle(it, false) }
        }
    }

    fun price(id: String) = prices[id]?.takeIf { it.isNotBlank() } ?: FALLBACK.getValue(id)

    fun buy(activity: Activity, productId: String) {
        val d = details[productId]
        if (d == null) {
            message = "Google Play payments aren't available right now. Check your internet connection and try again."
            connect()
            return
        }
        client.launchBillingFlow(activity, BillingFlowParams.newBuilder()
            .setProductDetailsParamsList(listOf(BillingFlowParams.ProductDetailsParams.newBuilder().setProductDetails(d).build())).build())
    }

    private fun handle(p: Purchase, fromBuy: Boolean) {
        if (p.purchaseState != Purchase.PurchaseState.PURCHASED) {
            if (fromBuy && p.purchaseState == Purchase.PurchaseState.PENDING) message = "Your payment is pending with Google Play."
            return
        }
        if (p.products.none { it in DONATIONS }) return
        scope.launch {
            client.consumePurchase(ConsumeParams.newBuilder().setPurchaseToken(p.purchaseToken).build())
            settings.donated = true
            if (fromBuy) message = "Thank you for your donation. It helps keep our apps free and improving."
        }
    }

    /** Lets go of Google Play when the screen that made this goes away. */
    fun close() { runCatching { client.endConnection() } }

    private fun explain(r: BillingResult) {
        message = when (r.responseCode) {
            BillingClient.BillingResponseCode.USER_CANCELED -> null
            BillingClient.BillingResponseCode.SERVICE_UNAVAILABLE, BillingClient.BillingResponseCode.SERVICE_DISCONNECTED ->
                "Google Play couldn't be reached. Check your internet connection and try again."
            else -> "The payment didn't go through. You haven't been charged."
        }
    }
}
