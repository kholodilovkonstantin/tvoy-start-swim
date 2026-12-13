package ru.tvoystart.monetization

import android.content.Context
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import com.yandex.mobile.ads.banner.BannerAdEventListener
import com.yandex.mobile.ads.banner.BannerAdSize
import com.yandex.mobile.ads.banner.BannerAdView
import com.yandex.mobile.ads.common.AdRequest
import com.yandex.mobile.ads.common.AdRequestError
import com.yandex.mobile.ads.common.ImpressionData
import com.yandex.mobile.ads.common.YandexAds
import ru.tvoystart.ui.C

object Ads {
    @Volatile private var initialized = false

    /** Неперсонализированная реклама для всех; для несовершеннолетних — с возрастным ограничением. */
    fun init(context: Context, ageRestricted: Boolean) {
        if (!MonetizationConfig.adsSupported) return
        YandexAds.setUserConsent(false)
        YandexAds.setAgeRestricted(ageRestricted)
        if (!initialized) {
            initialized = true
            YandexAds.initialize(context.applicationContext) {}
        }
    }
}

/** Баннер РСЯ внизу экрана со ссылкой «Убрать рекламу». Пока объявление не загрузилось — ничего не занимает. */
@Composable
fun AdBanner(price: String?, onRemoveAds: () -> Unit) {
    if (!MonetizationConfig.adsSupported) return
    var loaded by remember { mutableStateOf(false) }
    Column(Modifier.fillMaxWidth().background(Color.White), horizontalAlignment = Alignment.CenterHorizontally) {
        BoxWithConstraints(Modifier.fillMaxWidth()) {
            val widthDp = maxWidth.value.toInt()
            AndroidView(
                modifier = Modifier.fillMaxWidth(),
                factory = { ctx ->
                    BannerAdView(ctx).apply {
                        setAdSize(BannerAdSize.sticky(ctx, widthDp))
                        var failures = 0
                        setBannerAdEventListener(object : BannerAdEventListener {
                            override fun onAdLoaded() { loaded = true; failures = 0 }
                            override fun onAdFailedToLoad(error: AdRequestError) {
                                loaded = false
                                // Повтор через 15, 30, 45 с: у нового блока и при первом запуске объявления бывает не сразу.
                                if (failures < 3) {
                                    failures++
                                    postDelayed({
                                        if (isAttachedToWindow) loadAd(AdRequest.Builder(MonetizationConfig.BANNER_AD_UNIT).build())
                                    }, 15_000L * failures)
                                }
                            }
                            override fun onAdClicked() {}
                            override fun onImpression(impressionData: ImpressionData?) {}
                        })
                        loadAd(AdRequest.Builder(MonetizationConfig.BANNER_AD_UNIT).build())
                    }
                },
                onRelease = { it.destroy() },
            )
        }
        if (loaded && price != null) {
            Text(
                "Убрать рекламу навсегда — $price",
                fontSize = 12.sp, fontWeight = FontWeight.Bold, color = C.Sky,
                modifier = Modifier.clickable(onClick = onRemoveAds).padding(vertical = 4.dp, horizontal = 12.dp),
            )
        }
    }
}
