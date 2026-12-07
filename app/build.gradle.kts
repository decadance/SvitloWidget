import java.util.Properties

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.kotlin.serialization)
}

// Release signing comes from keystore.properties (not in git). Without it, release falls back to debug signing.
val signing = Properties().apply {
    rootProject.file("keystore.properties").takeIf { it.exists() }?.inputStream()?.use { load(it) }
}

android {
    namespace = "app.svitlograf"
    compileSdk {
        version = release(37) { minorApiLevel = 1 }
    }

    defaultConfig {
        applicationId = "app.svitlograf"
        minSdk = 26
        targetSdk = 37
        versionCode = 12
        versionName = "1.5.1"
    }

    buildFeatures {
        buildConfig = true
        compose = true
    }

    flavorDimensions += "dist"
    productFlavors {
        // Sideloaded APK with self-updates from the Mac mini.
        create("github") {
            dimension = "dist"
            buildConfigField("String", "UPDATES_URL", "\"https://beta.decadance.me/svitlograf\"")
            buildConfigField("boolean", "DIRECT_BATTERY_REQUEST", "true")
        }
        // Google Play: no self-updates, no restricted permissions.
        create("play") {
            dimension = "dist"
            buildConfigField("String", "UPDATES_URL", "\"\"")
            buildConfigField("boolean", "DIRECT_BATTERY_REQUEST", "false")
        }
    }

    androidResources {
        localeFilters += listOf("en", "uk")
    }

    bundle {
        language { enableSplit = false }
    }

    signingConfigs {
        if (signing.isNotEmpty()) create("release") {
            storeFile = rootProject.file(signing.getProperty("storeFile"))
            storePassword = signing.getProperty("storePassword")
            keyAlias = signing.getProperty("keyAlias")
            keyPassword = signing.getProperty("keyPassword")
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            signingConfig = signingConfigs.findByName("release") ?: signingConfigs.getByName("debug")
        }
        // `-Pproto`: a debug build that installs next to the real app, for trying prototypes on a phone.
        debug {
            if (project.hasProperty("proto")) {
                applicationIdSuffix = ".proto"
                versionNameSuffix = "-proto"
            }
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    testOptions { unitTests.isIncludeAndroidResources = true }
}

dependencies {
    implementation(project(":sharedUi"))
    implementation(libs.androidx.work.runtime)
    implementation(libs.androidx.appcompat)
    implementation(libs.androidx.core.splashscreen)
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.compose.material3)
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.ui.tooling.preview)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.lifecycle.viewmodel.navigation3)
    implementation(libs.androidx.navigation3.runtime)
    implementation(libs.androidx.navigation3.ui)
    implementation(libs.kotlinx.serialization.core)
    implementation(libs.androidx.glance.appwidget)
    implementation(libs.androidx.glance.preview)
    debugImplementation(libs.androidx.compose.ui.tooling)
    debugImplementation(libs.androidx.glance.appwidget.preview)

    testImplementation(libs.junit)
    testImplementation(libs.json)
    testImplementation(libs.robolectric)
    testImplementation(libs.androidx.test.core)
    testImplementation(libs.androidx.work.testing)
}

tasks.withType<Test>().configureEach {
    systemProperty("robolectric.dependency.repo.url", "https://maven-central.storage-download.googleapis.com/maven2/")
    systemProperty("robolectric.dependency.repo.id", "gcs-central")
}
