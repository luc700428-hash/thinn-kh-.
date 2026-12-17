package io.atmos.weather.support

import android.app.Activity
import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.android.billingclient.api.AcknowledgePurchaseParams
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
import com.android.billingclient.api.acknowledgePurchase
import com.android.billingclient.api.consumePurchase
import com.android.billingclient.api.queryProductDetails
import com.android.billingclient.api.queryPurchasesAsync
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlin.coroutines.resume

/**
 * Sponsorship through Google Play Billing. Each way of supporting is a product created in Play
 * Console under the same id: five one-time tips (consumable, so they can be given again) and one
 * monthly subscription. Play shows the price, takes the payment and sends the receipt; the app never
 * sees card details. Sponsoring unlocks nothing: every feature stays free.
 */
object Sponsor {
    /** [productId] is the Play Console product id; [amount] the NT$ price set there (shown until Play answers). */
    data class Tier(val id: String, val productId: String, val title: String, val detail: String, val amount: Int, val monthly: Boolean)

    const val MONTHLY_PLAN = "monthly"

    val tiers = listOf(
        Tier("coffee", "sponsor_coffee", "一杯咖啡", "請開發者喝杯咖啡", 100, false),
        Tier("snack", "sponsor_snack", "一份點心", "讓深夜修 bug 有點力氣", 200, false),
        Tier("feed", "sponsor_monthly", "定期餵食計畫", "開發者的每月固定支持", 299, true),
        Tier("meal", "sponsor_meal", "一餐好料", "支撐推播與資料服務", 500, false),
        Tier("build", "sponsor_build", "持續開發", "讓新功能持續推出", 1000, false),
        Tier("big", "sponsor_big", "持續運行與開發", "大力支持伺服器與開發", 2000, false),
    )
    val defaultTier: Tier get() = tiers.first()

    /** NT$100 or NT$299／月, before Play's own localized price arrives. */
    fun price(t: Tier): String = "NT\$${String.format(java.util.Locale.US, "%,d", t.amount)}" + if (t.monthly) "／月" else ""

    enum class Status { CONNECTING, READY, UNAVAILABLE }
    sealed interface Outcome {
        data object Thanked : Outcome
        data object Pending : Outcome
        data object Cancelled : Outcome
        data class Failed(val message: String) : Outcome
    }

    var status by mutableStateOf(Status.CONNECTING); private set
    /** Localized prices from Play by tier id (e.g. "NT$100.00"). */
    var prices by mutableStateOf<Map<String, String>>(emptyMap()); private set
    var outcome by mutableStateOf<Outcome?>(null)
    /** What was just given, for the thank-you celebration. */
    var thankedTier by mutableStateOf<Tier?>(null)
    /** Whether the monthly plan is active on this Google account. */
    var subscribed by mutableStateOf(false); private set

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var client: BillingClient? = null
    private val details = HashMap<String, ProductDetails>()

    private fun client(ctx: Context): BillingClient = client ?: BillingClient.newBuilder(ctx.applicationContext)
        .setListener { result, purchases -> onPurchases(result, purchases) }
        .enablePendingPurchases(PendingPurchasesParams.newBuilder().enableOneTimeProducts().build())
        .enableAutoServiceReconnection()
        .build().also { client = it }

    /** Connects to Play, loads prices and finishes any purchase left open (e.g. paid while the app was closed). */
    fun start(ctx: Context) {
        val c = runCatching { client(ctx) }.getOrElse { status = Status.UNAVAILABLE; return }
        scope.launch {
            val ok = if (c.isReady) true else suspendCancellableCoroutine { cont ->
                runCatching {
                    c.startConnection(object : BillingClientStateListener {
                        override fun onBillingSetupFinished(result: BillingResult) {
                            if (cont.isActive) cont.resume(result.responseCode == BillingClient.BillingResponseCode.OK)
                        }
                        override fun onBillingServiceDisconnected() { if (cont.isActive) cont.resume(false) }
                    })
                }.onFailure { if (cont.isActive) cont.resume(false) }
            }
            if (!ok) { status = Status.UNAVAILABLE; return@launch }
            runCatching { load(c) }.onFailure { status = Status.UNAVAILABLE }
        }
    }

    private suspend fun load(c: BillingClient) {
        val inapp = tiers.filter { !it.monthly }.map { product(it.productId, BillingClient.ProductType.INAPP) }
        val subs = tiers.filter { it.monthly }.map { product(it.productId, BillingClient.ProductType.SUBS) }
        val found = c.queryProductDetails(QueryProductDetailsParams.newBuilder().setProductList(inapp).build()).productDetailsList.orEmpty() +
            c.queryProductDetails(QueryProductDetailsParams.newBuilder().setProductList(subs).build()).productDetailsList.orEmpty()
        details.clear(); found.forEach { details[it.productId] = it }
        prices = tiers.mapNotNull { t -> details[t.productId]?.let { d -> formatted(t, d)?.let { t.id to it } } }.toMap()
        status = if (details.isEmpty()) Status.UNAVAILABLE else Status.READY
        // Anything bought but not yet finished: consume tips, acknowledge the plan.
        val open = c.queryPurchasesAsync(QueryPurchasesParams.newBuilder().setProductType(BillingClient.ProductType.INAPP).build()).purchasesList +
            c.queryPurchasesAsync(QueryPurchasesParams.newBuilder().setProductType(BillingClient.ProductType.SUBS).build()).purchasesList
        subscribed = open.any { p -> p.purchaseState == Purchase.PurchaseState.PURCHASED && p.products.any { id -> tiers.any { it.monthly && it.productId == id } } }
        open.forEach { finish(c, it, announce = false) }
    }

    private fun product(id: String, type: String) = QueryProductDetailsParams.Product.newBuilder().setProductId(id).setProductType(type).build()

    private fun formatted(t: Tier, d: ProductDetails): String? =
        if (t.monthly) d.subscriptionOfferDetails?.firstOrNull { it.basePlanId == MONTHLY_PLAN && it.offerId == null }
            ?.pricingPhases?.pricingPhaseList?.lastOrNull()?.let { tidy(it.priceAmountMicros, it.priceCurrencyCode, it.formattedPrice) }?.let { "$it／月" }
        else (oneTime(d) ?: d.oneTimePurchaseOfferDetails)?.let { tidy(it.priceAmountMicros, it.priceCurrencyCode, it.formattedPrice) }

    /**
     * Google Play writes Taiwan dollars as 「$100.00」, which reads like US dollars. Say NT$100 (and
     * HK$ / RM / S$ the same way), with no ".00" on whole amounts.
     */
    internal fun tidy(micros: Long, currency: String, fallback: String): String {
        val prefix = when (currency) { "TWD" -> "NT$"; "HKD" -> "HK$"; "MYR" -> "RM"; "SGD" -> "S$"; "JPY" -> "¥"; else -> return fallback }
        val amount = micros / 1_000_000.0
        val text = if (amount % 1.0 == 0.0) "%,d".format(amount.toLong()) else "%,.2f".format(amount)
        return prefix + text
    }

    /** The plain "buy" option of a one-time product (Play Console's purchase options), without discounts. */
    private fun oneTime(d: ProductDetails): ProductDetails.OneTimePurchaseOfferDetails? = runCatching {
        d.oneTimePurchaseOfferDetailsList?.let { list -> list.firstOrNull { it.offerId == null } ?: list.firstOrNull() }
    }.getOrNull()

    fun available(t: Tier): Boolean = details.containsKey(t.productId)

    /** Opens Play's purchase sheet for [t]. */
    fun buy(activity: Activity, t: Tier): Boolean {
        val c = client ?: return false
        val d = details[t.productId] ?: return false
        val params = BillingFlowParams.ProductDetailsParams.newBuilder().setProductDetails(d).apply {
            if (t.monthly) {
                val offer = d.subscriptionOfferDetails?.firstOrNull { it.basePlanId == MONTHLY_PLAN && it.offerId == null }
                    ?: d.subscriptionOfferDetails?.firstOrNull() ?: return false
                setOfferToken(offer.offerToken)
            } else oneTime(d)?.offerToken?.let { setOfferToken(it) }
        }.build()
        val result = c.launchBillingFlow(activity, BillingFlowParams.newBuilder().setProductDetailsParamsList(listOf(params)).build())
        return result.responseCode == BillingClient.BillingResponseCode.OK
    }

    private fun onPurchases(result: BillingResult, purchases: List<Purchase>?) {
        when (result.responseCode) {
            BillingClient.BillingResponseCode.OK -> {
                val c = client ?: return
                purchases.orEmpty().forEach { p -> scope.launch { finish(c, p, announce = true) } }
            }
            BillingClient.BillingResponseCode.USER_CANCELED -> outcome = Outcome.Cancelled
            BillingClient.BillingResponseCode.ITEM_ALREADY_OWNED -> outcome = Outcome.Failed("你已經是每月贊助者了，謝謝你！")
            else -> outcome = Outcome.Failed("Google Play 目前無法完成付款，請稍後再試。")
        }
    }

    private suspend fun finish(c: BillingClient, p: Purchase, announce: Boolean) {
        when (p.purchaseState) {
            Purchase.PurchaseState.PENDING -> if (announce) outcome = Outcome.Pending
            Purchase.PurchaseState.PURCHASED -> {
                val plan = p.products.any { id -> tiers.any { it.monthly && it.productId == id } }
                if (plan) {
                    subscribed = true
                    if (!p.isAcknowledged) c.acknowledgePurchase(AcknowledgePurchaseParams.newBuilder().setPurchaseToken(p.purchaseToken).build())
                } else {
                    // Consumed, so the same tip can be given again.
                    c.consumePurchase(ConsumeParams.newBuilder().setPurchaseToken(p.purchaseToken).build())
                }
                if (announce) {
                    thankedTier = tiers.firstOrNull { t -> p.products.any { it == t.productId } } ?: defaultTier
                    outcome = Outcome.Thanked
                }
            }
            else -> Unit
        }
    }
}
