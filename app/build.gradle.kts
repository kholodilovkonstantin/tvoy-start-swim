// Сборка с платежами RuStore («Без рекламы навсегда»): gradle bundleRelease -PrustorePay=true
val rustorePay = providers.gradleProperty("rustorePay").orNull == "true"

// Ключ подписи для магазинов. Берётся из переменных окружения (в облаке — из секретов GitHub).
// Без них APK подписывается отладочным ключом: ставится на телефон, но для магазина не годится.
val releaseStore = System.getenv("SIGNING_STORE_FILE")?.let { file(it) }?.takeIf { it.exists() }

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
}

android {
    // Пакет кода общий с «Твой старт» (лёгкая атлетика), а applicationId свой:
    // оба приложения ставятся на один телефон рядом.
    namespace = "ru.tvoystart"
    compileSdk = 37

    defaultConfig {
        applicationId = "ru.tvoystart.swim"
        minSdk = 26          // Android 8.0 и новее
        targetSdk = 37       // Android 17
        versionCode = (System.getenv("VERSION_CODE")?.toIntOrNull() ?: 2)
        versionName = "1.1.1"
        // ID рекламного блока РСЯ (вида R-M-1234567-1) — переменная репозитория AD_UNIT_ID; без неё демо-блок.
        val adUnit = System.getenv("AD_UNIT_ID")?.takeIf { it.isNotBlank() } ?: "demo-banner-yandex"
        buildConfigField("String", "AD_UNIT", "\"$adUnit\"")
        // Сборка для магазина (подписана ключом релиза): демо-реклама в ней не показывается.
        buildConfigField("boolean", "STORE_BUILD", (releaseStore != null).toString())
        // ID приложения из RuStore Консоли (для покупки) — переменная репозитория RUSTORE_APP_ID.
        resValue("string", "rustore_console_app_id", System.getenv("RUSTORE_APP_ID")?.takeIf { it.isNotBlank() } ?: "0")
    }

    signingConfigs {
        if (releaseStore != null) create("release") {
            storeFile = releaseStore
            storeType = "pkcs12"
            storePassword = System.getenv("SIGNING_STORE_PASSWORD")
            keyAlias = System.getenv("SIGNING_KEY_ALIAS")
            keyPassword = System.getenv("SIGNING_STORE_PASSWORD")
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = false
            isShrinkResources = false
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            signingConfig = signingConfigs.findByName("release") ?: signingConfigs.getByName("debug")
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    buildFeatures {
        compose = true
        buildConfig = true
        resValues = true
    }

    testOptions {
        unitTests.isIncludeAndroidResources = true
        unitTests.all {
            it.maxHeapSize = "2g"
        }
    }
}

// Код оплаты RuStore. В AGP 9 sourceSets.java.srcDir молча пропускает Kotlin-файлы,
// поэтому каталог подключается через Variant API.
androidComponents {
    onVariants { variant ->
        if (rustorePay) {
            variant.sources.kotlin?.addStaticSourceDirectory("src/rustore/java")
            variant.sources.java?.addStaticSourceDirectory("src/rustore/java")
        }
    }
}

dependencies {
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.activity.compose)
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.material3)
    implementation(libs.androidx.compose.material.icons.core)
    implementation(libs.androidx.work.runtime.ktx)
    implementation(libs.androidx.glance.appwidget)
    implementation(libs.yandex.mobileads)
    if (rustorePay) {
        implementation(platform("ru.rustore.sdk:bom:2026.08.01"))
        implementation("ru.rustore.sdk:pay")
    }

    testImplementation("junit:junit:4.13.2")
    testImplementation("org.robolectric:robolectric:4.14.1")
    testImplementation(platform(libs.androidx.compose.bom))
    testImplementation("androidx.compose.ui:ui-test-junit4")
    debugImplementation("androidx.compose.ui:ui-test-manifest")
}
