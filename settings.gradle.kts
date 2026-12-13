pluginManagement {
    repositories {
        google()
        mavenCentral()
        gradlePluginPortal()
    }
}

dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories {
        google()
        mavenCentral()
        // Yandex Mobile Ads SDK: новые версии (8.7+) публикуются только здесь
        maven("https://ads.maven.yandex.net/") {
            content {
                includeGroup("com.yandex.android")
                includeGroupAndSubgroups("com.yandex.ads")
            }
        }
        // RuStore Pay SDK — нужен только для сборки с -PrustorePay=true
        maven("https://nexus-external.rustore.ru/repository/maven-rustore-exposed") {
            content { includeGroupByRegex("ru\\.rustore.*") }
        }
    }
}

rootProject.name = "TvoyStartSwim"
include(":app")
