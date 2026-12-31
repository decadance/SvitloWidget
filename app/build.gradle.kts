import java.util.Properties

plugins {
    id("com.android.application")
    id("com.google.gms.google-services") version "4.6.0" apply false
    id("com.google.firebase.crashlytics") version "3.0.8" apply false
}

val firebase = file("google-services.json").isFile && !project.hasProperty("noFirebase") && !project.hasProperty("v2")
if (firebase) {
    apply(plugin = "com.google.gms.google-services")
    apply(plugin = "com.google.firebase.crashlytics")
}

// Release signing comes from keystore.properties (not in git). Missing credentials leave local release artifacts unsigned.
val signingFile = rootProject.file(providers.gradleProperty("releaseSigningFile").getOrElse("keystore.properties"))
val signing = Properties().apply {
    signingFile.takeIf { it.exists() }?.inputStream()?.use { load(it) }
}

val appCode = 38

android {
    namespace = "app.svitlograf"
    compileSdk = 37

    defaultConfig {
        applicationId = "app.svitlograf"
        minSdk = 26
        targetSdk = 37
        versionCode = appCode
        versionName = "2.3.1"
        manifestPlaceholders["appLabel"] = "@string/app_name"
        manifestPlaceholders["appIcon"] = "@mipmap/ic_launcher"
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

    buildFeatures { buildConfig = true }

    flavorDimensions += "dist"
    productFlavors {
        // Sideloaded APK with self-updates from the Mac mini.
        create("github") {
            buildConfigField("boolean", "PUBLIC_PLAY", "false")
            dimension = "dist"
            buildConfigField("String", "UPDATES_URL", "\"https://beta.decadance.me/svitlograf\"")
            buildConfigField("boolean", "DIRECT_BATTERY_REQUEST", "true")
        }
        // Google Play: no self-updates, no restricted permissions.
        create("play") {
            buildConfigField("boolean", "PUBLIC_PLAY", "false")
            dimension = "dist"
            buildConfigField("String", "UPDATES_URL", "\"\"")
            buildConfigField("boolean", "DIRECT_BATTERY_REQUEST", "false")
        }
    }

    sourceSets.getByName("test").kotlin.directories += "src/widgetTest/java"

    sourceSets.getByName("main") {
        kotlin.directories += if (firebase) "src/connected/java" else "src/localOnly/java"
    }

    androidResources {
        localeFilters += listOf("en", "uk")
    }

    bundle {
        language { enableSplit = false }
    }

    signingConfigs {
        if (signing.isNotEmpty()) create("release") {
            storeFile = signingFile.parentFile.resolve(signing.getProperty("storeFile"))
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
            signingConfig = signingConfigs.findByName("release")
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
    if (firebase) {
        implementation(platform("com.google.firebase:firebase-bom:34.7.0"))
        implementation("com.google.firebase:firebase-crashlytics")
        implementation("com.google.firebase:firebase-perf")
        implementation("com.google.firebase:firebase-auth")
    }
    implementation("androidx.work:work-runtime:2.11.2")
    implementation("androidx.appcompat:appcompat:1.7.1")
    implementation("androidx.activity:activity:1.13.0")
    implementation("com.google.android.material:material:1.14.0")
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
    systemProperty("robolectric.dependency.repo.url", "https://maven-central.storage-download.googleapis.com/maven2/")
    systemProperty("robolectric.dependency.repo.id", "gcs-central")
}
