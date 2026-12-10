package ru.tvoystart.monetization

// Реализация через RuStore Pay SDK. Подключается только при сборке с -PrustorePay=true
// (см. app/build.gradle.kts). Приложение находит этот класс по имени в Billing.create().
//
// Сверено с Pay SDK 11.1.0 (BOM 2026.08.01): getPurchases возвращает List<Purchase>,
// разовый товар — ProductPurchase со статусом ProductPurchaseStatus.

import android.app.Activity
import android.content.Context
import android.content.Intent
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import ru.rustore.sdk.core.tasks.Task
import ru.rustore.sdk.pay.RuStorePayClient
import ru.rustore.sdk.pay.model.ProductId
import ru.rustore.sdk.pay.model.ProductPurchase
import ru.rustore.sdk.pay.model.ProductPurchaseParams
import ru.rustore.sdk.pay.model.ProductPurchaseStatus
import ru.rustore.sdk.pay.model.ProductType
import ru.rustore.sdk.pay.model.PurchaseAvailabilityResult
import ru.rustore.sdk.pay.model.RuStorePaymentException
import ru.rustore.sdk.pay.model.SdkTheme
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

class RuStoreBilling(@Suppress("unused") private val context: Context) : Billing {
    private val client get() = RuStorePayClient.instance
    private val productId = ProductId(MonetizationConfig.NO_ADS_PRODUCT)

    // Все обращения к SDK — вне главного потока и с ограничением по времени,
    // чтобы приложение не зависало, если RuStore не отвечает или не установлен.
    override suspend fun priceLabel(): String? = sdk {
        client.getProductInteractor().getProducts(listOf(productId)).await()
            .firstOrNull()?.amountLabel?.value
    }

    override suspend fun buy(activity: Activity): BuyResult {
        val available = sdk { client.getPurchaseInteractor().getPurchaseAvailability().await() }
        if (available !is PurchaseAvailabilityResult.Available) return BuyResult.Unavailable
        // Товар должен быть активен в RuStore Консоли — иначе окно оплаты не открываем.
        sdk { client.getProductInteractor().getProducts(listOf(productId)).await().firstOrNull() }
            ?: return BuyResult.Error("товар «Без рекламы» пока недоступен в RuStore (не одобрен или нет связи)")
        return try {
            // Окно оплаты SDK открывает само; вызываем его вне главного потока, чтобы экран не зависал.
            withContext(Dispatchers.IO) {
                client.getPurchaseInteractor()
                    .purchase(params = ProductPurchaseParams(productId = productId), sdkTheme = SdkTheme.LIGHT)
                    .await()
            }
            BuyResult.Success
        } catch (e: RuStorePaymentException.ProductPurchaseCancelled) {
            BuyResult.Cancelled
        } catch (e: Throwable) {
            BuyResult.Error(e.message ?: "ошибка оплаты")
        }
    }

    override suspend fun owned(): Boolean? = sdk {
        client.getPurchaseInteractor()
            .getPurchases(productType = ProductType.NON_CONSUMABLE_PRODUCT)
            .await()
            .filterIsInstance<ProductPurchase>()
            .any { it.productId == productId && (it.status == ProductPurchaseStatus.PAID || it.status == ProductPurchaseStatus.CONFIRMED) }
    }

    /** Обрабатываем только возврат из банковского приложения (tvoystartswim://...), обычный запуск SDK не трогает. */
    override fun handleIntent(intent: Intent) {
        if (intent.data?.scheme != MonetizationConfig.PAY_SCHEME) return
        runCatching { client.getIntentInteractor().proceedIntent(intent, SdkTheme.LIGHT) }
    }
}

private suspend fun <T> sdk(block: suspend () -> T): T? = runCatching {
    withTimeoutOrNull(15_000) { withContext(Dispatchers.IO) { block() } }
}.getOrNull()

private suspend fun <T> Task<T>.await(): T = suspendCancellableCoroutine { cont ->
    addOnSuccessListener { if (cont.isActive) cont.resume(it) }
    addOnFailureListener { if (cont.isActive) cont.resumeWithException(it) }
}
