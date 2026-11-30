package ru.tvoystart.monetization

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.os.Build

/**
 * Настройки монетизации.
 *
 * Идентификаторы задаются без правки кода — переменными репозитория GitHub (Settings → Secrets and variables →
 * Actions → Variables): AD_UNIT_ID — ID рекламного блока РСЯ (вида R-M-1234567-1), RUSTORE_APP_ID — ID приложения
 * из RuStore Консоли. Товар [NO_ADS_PRODUCT] создаётся в RuStore Консоли как «непотребляемый» с ценой 249 ₽.
 */
object MonetizationConfig {
    /** Без AD_UNIT_ID — демо-блок Яндекса: тестовая реклама, денег не приносит. */
    val BANNER_AD_UNIT: String = ru.tvoystart.BuildConfig.AD_UNIT
    private val demoUnit get() = BANNER_AD_UNIT.startsWith("demo-")
    const val NO_ADS_PRODUCT = "no_ads_forever"
    const val NO_ADS_PRICE_FALLBACK = "249 ₽"
    const val PAY_SCHEME = "tvoystartswim"

    /** В Robolectric-тестах рекламный SDK не запускаем; в сборке для магазина демо-рекламу не показываем. */
    val adsSupported: Boolean get() = Build.FINGERPRINT != "robolectric" && !(ru.tvoystart.BuildConfig.STORE_BUILD && demoUnit)
}

sealed interface BuyResult {
    data object Success : BuyResult
    data object Cancelled : BuyResult
    data object Unavailable : BuyResult
    data class Error(val message: String) : BuyResult
}

/** Покупка «Без рекламы навсегда». Реализация RuStore подключается при сборке с -PrustorePay=true. */
interface Billing {
    /** Цена из RuStore Консоли («249 ₽») или null, если магазин недоступен. */
    suspend fun priceLabel(): String?
    suspend fun buy(activity: Activity): BuyResult
    /** true — покупка найдена, false — точно нет, null — проверить не удалось (нет сети и т.п.). */
    suspend fun owned(): Boolean?
    fun handleIntent(intent: Intent) {}

    companion object {
        fun create(context: Context): Billing = runCatching {
            Class.forName("ru.tvoystart.monetization.RuStoreBilling")
                .getConstructor(Context::class.java)
                .newInstance(context.applicationContext) as Billing
        }.getOrDefault(NoBilling)
    }
}

/** Сборка без платёжного SDK: покупка недоступна, приложение работает как обычно. */
object NoBilling : Billing {
    override suspend fun priceLabel(): String? = null
    override suspend fun buy(activity: Activity) = BuyResult.Unavailable
    override suspend fun owned(): Boolean? = null
}

/** Кому показывать рекламу. */
object AdPolicy {
    const val CHILD_AGE = 14
    const val ADULT_AGE = 18

    /** Реклама не показывается после покупки и в профилях детей младше 14 лет. */
    fun showAds(adFree: Boolean, isAthlete: Boolean, athleteAge: Int?): Boolean =
        !adFree && !(isAthlete && athleteAge != null && athleteAge < CHILD_AGE)

    /** Для несовершеннолетних — реклама с возрастным ограничением. */
    fun ageRestricted(isAthlete: Boolean, athleteAge: Int?): Boolean =
        isAthlete && (athleteAge == null || athleteAge < ADULT_AGE)
}
