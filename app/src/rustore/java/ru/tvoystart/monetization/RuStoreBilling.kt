package ru.tvoystart.monetization

// Реализация через RuStore Pay SDK. Подключается только при сборке с -PrustorePay=true
// (см. app/build.gradle.kts). Приложение находит этот класс по имени в Billing.create().
//
// ВНИМАНИЕ: этот файл написан по документации Pay SDK 11.x и ещё не компилировался —
// репозиторий RuStore был недоступен из среды сборки. При первой сборке с SDK
// сверить имена пакетов в import'ах.

import android.app.Activity
import android.content.Context
import android.content.Intent
import kotlinx.coroutines.suspendCancellableCoroutine
import ru.rustore.sdk.core.tasks.Task
import ru.rustore.sdk.pay.RuStorePayClient
import ru.rustore.sdk.pay.model.ProductId
import ru.rustore.sdk.pay.model.ProductPurchaseParams
import ru.rustore.sdk.pay.model.ProductType
import ru.rustore.sdk.pay.model.PurchaseAvailabilityResult
import ru.rustore.sdk.pay.model.PurchaseStatus
import ru.rustore.sdk.pay.model.RuStorePaymentException
import ru.rustore.sdk.pay.model.SdkTheme
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

class RuStoreBilling(@Suppress("unused") private val context: Context) : Billing {
    private val client get() = RuStorePayClient.instance
    private val productId = ProductId(MonetizationConfig.NO_ADS_PRODUCT)

    override suspend fun priceLabel(): String? =
        client.getProductInteractor().getProducts(listOf(productId)).await()
            .firstOrNull()?.amountLabel?.value

    override suspend fun buy(activity: Activity): BuyResult {
        val available = runCatching { client.getPurchaseInteractor().getPurchaseAvailability().await() }.getOrNull()
        if (available !is PurchaseAvailabilityResult.Available) return BuyResult.Unavailable
        return try {
            client.getPurchaseInteractor()
                .purchase(params = ProductPurchaseParams(productId = productId), sdkTheme = SdkTheme.LIGHT)
                .await()
            BuyResult.Success
        } catch (e: RuStorePaymentException.ProductPurchaseCancelled) {
            BuyResult.Cancelled
        } catch (e: Throwable) {
            BuyResult.Error(e.message ?: "ошибка оплаты")
        }
    }

    override suspend fun owned(): Boolean? = runCatching {
        client.getPurchaseInteractor()
            .getPurchases(productType = ProductType.NON_CONSUMABLE_PRODUCT)
            .await()
            .any { it.productId == productId && (it.status == PurchaseStatus.PAID || it.status == PurchaseStatus.CONFIRMED) }
    }.getOrNull()

    override fun handleIntent(intent: Intent) {
        client.getIntentInteractor().proceedIntent(intent, SdkTheme.LIGHT)
    }
}

private suspend fun <T> Task<T>.await(): T = suspendCancellableCoroutine { cont ->
    addOnSuccessListener { cont.resume(it) }
    addOnFailureListener { cont.resumeWithException(it) }
}
