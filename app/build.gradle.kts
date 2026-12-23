import java.util.Properties

plugins {
    id("com.android.application")
}

// Release signing comes from keystore.properties (not in git). Without it, release falls back to debug signing.
val signing = Properties().apply {
    rootProject.file("keystore.properties").takeIf { it.exists() }?.inputStream()?.use { load(it) }
}

// `-Pbilling`: the Play build with support purchases (Гардероб paywall, SupportStore in src/playBilling).
// Off for now: the closed alpha has every item free, no billing library and no BILLING permission.
val alphaOnly = project.hasProperty("alphaOnly")
val billing = project.hasProperty("billing") || alphaOnly

android {
    namespace = "app.svitlograf"
    compileSdk = 37

    defaultConfig {
        applicationId = "app.svitlograf"
        minSdk = 26
        targetSdk = 37
        buildConfigField("boolean", "PUBLIC_PLAY", project.hasProperty("publicPlay").toString())
        versionCode = 29
        versionName = "2.2.6"
        manifestPlaceholders["appLabel"] = "@string/app_name"
        manifestPlaceholders["appIcon"] = "@mipmap/ic_launcher"
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

    buildFeatures { buildConfig = true }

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
            buildConfigField("boolean", "ALPHA_ONLY", alphaOnly.toString())
            dimension = "dist"
            buildConfigField("String", "UPDATES_URL", "\"\"")
            buildConfigField("boolean", "DIRECT_BATTERY_REQUEST", "false")
        }
    }

    // Ліхтарик, Іскра and the Гардероб live in src/play (code, art, rigs); the GitHub build has no mascots.
    sourceSets.getByName("play") {
        val store = if (billing) "src/playBilling/java" else "src/playFree/java"
        java.directories += store
        kotlin.directories += store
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
                manifestPlaceholders["appLabel"] = "Світлограф Test"
            }
            // `-Pv2`: the 2.0 test build, next to the real app, with its own name and navy icon.
            if (project.hasProperty("v2")) {
                applicationIdSuffix = ".v2"
                versionNameSuffix = "-2.0"
                manifestPlaceholders["appLabel"] = "Світлограф 2.0"
                manifestPlaceholders["appIcon"] = "@mipmap/ic_launcher_v2"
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
    implementation("androidx.work:work-runtime:2.11.2")
    implementation("androidx.appcompat:appcompat:1.7.1")
    implementation("androidx.activity:activity:1.13.0")
    implementation("com.google.android.material:material:1.14.0")
    if (billing) {
        "playImplementation"("com.android.billingclient:billing:9.2.1")
    }

    testImplementation("junit:junit:4.13.2")
    testImplementation("org.json:json:20240303")
    testImplementation("org.robolectric:robolectric:4.17")
    testImplementation("androidx.test:core:1.6.1")
    testImplementation("androidx.work:work-testing:2.11.2")

    // On-device UI tests (QA): `connectedPlayDebugAndroidTest`, or `am instrument` against the installed debug build.
    androidTestImplementation("androidx.test:runner:1.6.2")
    androidTestImplementation("androidx.test:rules:1.6.1")
    androidTestImplementation("androidx.test.ext:junit:1.2.1")
    androidTestImplementation("androidx.test.uiautomator:uiautomator:2.3.0")
}

tasks.withType<Test>().configureEach {
    maxHeapSize = "1536m"
    systemProperty("svitlograf.billing", billing.toString())
    systemProperty("svitlograf.alphaOnly", alphaOnly.toString())
    systemProperty("robolectric.dependency.repo.url", "https://maven-central.storage-download.googleapis.com/maven2/")
    systemProperty("robolectric.dependency.repo.id", "gcs-central")
}
