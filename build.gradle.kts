plugins {
    alias(libs.plugins.android.application) apply false
    alias(libs.plugins.kotlin.compose) apply false
    alias(libs.plugins.kotlin.serialization) apply false
    alias(libs.plugins.kotlin.multiplatform) apply false
    alias(libs.plugins.android.kotlin.multiplatform.library) apply false
    alias(libs.plugins.compose.multiplatform) apply false
    alias(libs.plugins.android.lint) apply false
    alias(libs.plugins.detekt)
}

detekt {
    buildUponDefaultConfig = true
    config.setFrom(file("config/detekt/detekt.yml"))
    source.setFrom(
        "app/src/main/java",
        "app/src/github/java",
        "app/src/play/java",
        "app/src/test/java",
        "shared/src/commonMain/kotlin",
        "shared/src/androidMain/kotlin",
        "shared/src/appleMain/kotlin",
        "shared/src/commonTest/kotlin",
        "sharedUi/src/commonMain/kotlin",
        "sharedUi/src/androidMain/kotlin",
        "sharedUi/src/iosMain/kotlin",
        "sharedUi/src/androidHostTest/kotlin",
    )
    parallel = true
}

