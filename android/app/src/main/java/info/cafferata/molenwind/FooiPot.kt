package info.cafferata.molenwind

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
import com.android.billingclient.api.consumePurchase
import com.android.billingclient.api.queryProductDetails
import com.android.billingclient.api.queryPurchasesAsync
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/**
 * Fooienpot: vrijwillige donaties via Google Play Billing (verbruiksartikelen), net als de IAP-fooien op iOS.
 * Productcodes zijn gelijk aan iOS. Zolang ze niet in Play Console bestaan, toont de app "binnenkort".
 */
class FooiPot(context: Context) {
    data class Soort(val id: String, val titel: Int, val uitleg: Int, val symbool: String)

    companion object {
        val soorten = listOf(
            Soort("info.cafferata.molenwind.fooi.koffie", R.string.fooi_koffie, R.string.fooi_koffie_uitleg, "☕"),
            Soort("info.cafferata.molenwind.fooi.meel", R.string.fooi_meel, R.string.fooi_meel_uitleg, "🌾"),
            Soort("info.cafferata.molenwind.fooi.zeil", R.string.fooi_zeil, R.string.fooi_zeil_uitleg, "⛵"),
            Soort("info.cafferata.molenwind.fooi.molensteen", R.string.fooi_steen, R.string.fooi_steen_uitleg, "🪨"),
        )
        const val MOLENS_STEUNEN_URL = "https://www.molens.nl/steun-molens"
    }

    private val app = context.applicationContext
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)

    var producten by mutableStateOf<List<ProductDetails>>(emptyList()); private set
    var laden by mutableStateOf(true); private set
    var bezig by mutableStateOf<String?>(null); private set
    var melding by mutableStateOf<String?>(null)

    private val client: BillingClient = BillingClient.newBuilder(app)
        .setListener { resultaat, aankopen -> verwerk(resultaat, aankopen) }
        .enablePendingPurchases(PendingPurchasesParams.newBuilder().enableOneTimeProducts().build())
        .enableAutoServiceReconnection()
        .build()

    fun start() {
        client.startConnection(object : BillingClientStateListener {
            override fun onBillingSetupFinished(result: BillingResult) {
                if (result.responseCode != BillingClient.BillingResponseCode.OK) { laden = false; return }
                scope.launch {
                    val params = QueryProductDetailsParams.newBuilder().setProductList(
                        soorten.map {
                            QueryProductDetailsParams.Product.newBuilder()
                                .setProductId(it.id).setProductType(BillingClient.ProductType.INAPP).build()
                        }
                    ).build()
                    val r = client.queryProductDetails(params)
                    producten = (r.productDetailsList ?: emptyList())
                        .sortedBy { it.oneTimePurchaseOfferDetails?.priceAmountMicros ?: 0 }
                    laden = false
                    // Fooien die eerder zijn betaald maar nog niet verwerkt (bijv. pas later goedgekeurd).
                    val open = client.queryPurchasesAsync(
                        QueryPurchasesParams.newBuilder().setProductType(BillingClient.ProductType.INAPP).build()
                    )
                    open.purchasesList.forEach { verbruik(it, toonDank = false) }
                }
            }

            override fun onBillingServiceDisconnected() {}
        })
    }

    fun stop() = client.endConnection()

    fun geef(activity: Activity, product: ProductDetails) {
        bezig = product.productId
        val params = BillingFlowParams.newBuilder().setProductDetailsParamsList(
            listOf(BillingFlowParams.ProductDetailsParams.newBuilder().setProductDetails(product).build())
        ).build()
        val r = client.launchBillingFlow(activity, params)
        if (r.responseCode != BillingClient.BillingResponseCode.OK) bezig = null
    }

    private fun verwerk(resultaat: BillingResult, aankopen: List<Purchase>?) {
        when (resultaat.responseCode) {
            BillingClient.BillingResponseCode.OK -> aankopen?.forEach { verbruik(it, toonDank = true) }
            BillingClient.BillingResponseCode.USER_CANCELED -> {}
            else -> melding = app.getString(R.string.fooi_fout, resultaat.debugMessage.ifEmpty { "${resultaat.responseCode}" })
        }
        bezig = null
    }

    private fun verbruik(aankoop: Purchase, toonDank: Boolean) {
        when (aankoop.purchaseState) {
            Purchase.PurchaseState.PURCHASED -> scope.launch {
                client.consumePurchase(ConsumeParams.newBuilder().setPurchaseToken(aankoop.purchaseToken).build())
                if (toonDank) melding = app.getString(R.string.fooi_dank)
            }
            Purchase.PurchaseState.PENDING -> if (toonDank) melding = app.getString(R.string.fooi_wacht)
            else -> {}
        }
    }
}
