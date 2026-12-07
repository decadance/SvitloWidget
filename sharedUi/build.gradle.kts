import org.jetbrains.kotlin.gradle.dsl.JvmTarget
import org.jetbrains.kotlin.gradle.plugin.mpp.KotlinNativeTarget

plugins {
    alias(libs.plugins.kotlin.multiplatform)
    alias(libs.plugins.android.kotlin.multiplatform.library)
    alias(libs.plugins.android.lint)
    alias(libs.plugins.compose.multiplatform)
    alias(libs.plugins.kotlin.compose)
}

kotlin {
    android {
        namespace = "app.svitlograf.sharedui"
        compileSdk {
            version = release(37) { minorApiLevel = 1 }
        }
        minSdk = 26
        withHostTest {}
        // Compose resources are packed as Android assets.
        androidResources { enable = true }
        compilerOptions { jvmTarget.set(JvmTarget.JVM_17) }
    }
    listOf(iosArm64(), iosSimulatorArm64()).forEach { target ->
        target.binaries.framework {
            baseName = "SvitlografUi"
            isStatic = true
            binaryOption("bundleId", "app.svitlograf.ui")
            binaryOption("objcExportSuspendFunctionLaunchThreadRestriction", "none")
            export(project(":shared"))
        }
    }

    sourceSets {
        commonMain.dependencies {
            api(project(":shared"))
            implementation(libs.compose.mp.runtime)
            implementation(libs.compose.mp.foundation)
            implementation(libs.compose.mp.ui)
            implementation(libs.compose.mp.material3)
            implementation(libs.compose.mp.resources)
            implementation(libs.compose.mp.ui.tooling.preview)
            implementation(libs.jetbrains.lifecycle.viewmodel.compose)
            implementation(libs.jetbrains.lifecycle.runtime.compose)
        }
        androidMain.dependencies {
            implementation(libs.androidx.activity.compose)
        }
        getByName("androidHostTest").dependencies {
            implementation(libs.junit)
        }
    }

    // The iOS actuals call UIKit and Foundation through cinterop.
    targets.withType<KotlinNativeTarget>().configureEach {
        compilerOptions {
            optIn.addAll("kotlinx.cinterop.ExperimentalForeignApi", "kotlinx.cinterop.BetaInteropApi")
        }
    }
}

compose.resources {
    publicResClass = true
    packageOfResClass = "app.svitlograf.sharedui.resources"
}

dependencies {
    // Android Studio previews only; the app does not ship the tooling.
    "androidRuntimeClasspath"(platform(libs.androidx.compose.bom))
    "androidRuntimeClasspath"(libs.androidx.compose.ui.tooling)
}
