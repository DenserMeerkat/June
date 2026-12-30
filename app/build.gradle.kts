import com.mikepenz.aboutlibraries.plugin.DuplicateMode
import com.mikepenz.aboutlibraries.plugin.DuplicateRule
import java.util.Properties
import java.io.FileInputStream
import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.ksp)
    alias(libs.plugins.kotlin.serialization)
    alias(libs.plugins.aboutLibraries)
    // alias(libs.plugins.hotswan.compiler)
}

val appName = "June"
val appId = "com.denser.june"
val appNamespace = "com.denser.june"
val apkNamePrefix = "june"

// Format: M mm pp b
val appVersionCode = 204000
val appVersionName = "2.4.0"

val keystorePropertiesFile = rootProject.file("keystore.properties")
val keystoreProperties = Properties()
if (keystorePropertiesFile.exists()) {
    keystoreProperties.load(FileInputStream(keystorePropertiesFile))
}

val localProperties = Properties()
val localPropertiesFile = rootProject.file("local.properties")
if (localPropertiesFile.exists()) {
    localProperties.load(FileInputStream(localPropertiesFile))
}

val fossStoreFile = System.getenv("RELEASE_STORE_FILE") ?: keystoreProperties["storeFile"] as String?
val fossStorePassword = System.getenv("RELEASE_STORE_PASSWORD") ?: keystoreProperties["storePassword"] as String?
val fossKeyAlias = System.getenv("RELEASE_KEY_ALIAS") ?: keystoreProperties["keyAlias"] as String?
val fossKeyPassword = System.getenv("RELEASE_KEY_PASSWORD") ?: keystoreProperties["keyPassword"] as String?

val playStoreFile = System.getenv("PLAY_RELEASE_STORE_FILE") ?: keystoreProperties["playStoreFile"] as String?
val playStorePassword = System.getenv("PLAY_RELEASE_STORE_PASSWORD") ?: keystoreProperties["playStorePassword"] as String?
val playKeyAlias = System.getenv("PLAY_RELEASE_KEY_ALIAS") ?: keystoreProperties["playKeyAlias"] as String?
val playKeyPassword = System.getenv("PLAY_RELEASE_KEY_PASSWORD") ?: keystoreProperties["playKeyPassword"] as String?

val isBuildingBundle = project.gradle.startParameter.taskNames.any { it.contains("Bundle", ignoreCase = true) }
val enableAbiSplits = project.hasProperty("enableAbiSplits") && project.property("enableAbiSplits").toString().toBoolean()

android {
    namespace = appNamespace
    compileSdk = 36

    defaultConfig {
        applicationId = appId
        minSdk = 28
        targetSdk = 36
        versionCode = appVersionCode
        versionName = appVersionName
        buildConfigField("String", "HYPHEN_VERSION", "\"${libs.versions.hyphen.get()}\"")

        if (!enableAbiSplits) {
            ndk {
                abiFilters += listOf("arm64-v8a")
            }
        }

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
        vectorDrawables {
            useSupportLibrary = true
        }
    }

    signingConfigs {
        create("release") {
            if (!fossStoreFile.isNullOrEmpty()) {
                keyAlias = fossKeyAlias
                keyPassword = fossKeyPassword
                storePassword = fossStorePassword
                storeFile = file(fossStoreFile)
            }
        }
        create("playRelease") {
            if (!playStoreFile.isNullOrEmpty()) {
                keyAlias = playKeyAlias
                keyPassword = playKeyPassword
                storePassword = playStorePassword
                storeFile = file(playStoreFile)
            }
        }
    }

val revenueCatApiKey = (localProperties["REVENUECAT_API_KEY"] ?: System.getenv("REVENUECAT_API_KEY") ?: "") as String

    flavorDimensions += "distribution"

    productFlavors {
        create("foss") {
            dimension = "distribution"
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules-foss.pro"
            )
            signingConfigs.findByName("release")?.let {
                if (it.storeFile?.exists() == true) {
                    signingConfig = it
                }
            }
        }
        create("play") {
            dimension = "distribution"
            applicationIdSuffix = ".play"
            versionNameSuffix = "-play"
            isDefault = true
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules-play.pro"
            )
            buildConfigField("String", "REVENUECAT_API_KEY", "\"$revenueCatApiKey\"")
            signingConfigs.findByName("playRelease")?.let {
                if (it.storeFile?.exists() == true) {
                    signingConfig = it
                }
            }
        }
    }

    splits {
        abi {
            isEnable = enableAbiSplits
            if (enableAbiSplits) {
                reset()
                include("armeabi-v7a", "arm64-v8a", "x86", "x86_64")
                isUniversalApk = true
            }
        }
    }

    buildTypes {
        release {
            resValue("string", "app_name", appName)
            isMinifyEnabled = true
            isShrinkResources = true
        }

        create("beta") {
            initWith(getByName("release"))
            matchingFallbacks += listOf("release")
            applicationIdSuffix = ".beta"
            resValue("string", "app_name", appName)
            versionNameSuffix = "-beta"
            isMinifyEnabled = true
            isShrinkResources = true
        }

        debug {
            signingConfigs.findByName("debug")?.let {
                signingConfig = it
            }
            applicationIdSuffix = ".debug"
            resValue("string", "app_name", appName)
            versionNameSuffix = "-dev"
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

    packaging {
        resources {
            excludes += "/META-INF/{AL2.0,LGPL2.1}"
        }
        jniLibs {
            keepDebugSymbols.add("**/*.so")
        }
    }

    dependenciesInfo {
        includeInApk = false
        includeInBundle = false
    }
}

kotlin {
    compilerOptions {
        jvmTarget.set(JvmTarget.JVM_17)
    }
}

configurations.all {
    exclude(group = "org.jetbrains", module = "annotations-java5")
    // MapLibre Compose 0.13.0 depends on android-sdk (Vulkan-only); exclude it so the
    // OpenGL ES artifact below is the only MapLibre native renderer in the APK.
    exclude(group = "org.maplibre.gl", module = "android-sdk")
}



dependencies {
    // Core
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.appcompat)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.kotlinx.serialization.json)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.ui)
    implementation(libs.androidx.ui.graphics)
    implementation(libs.androidx.ui.tooling.preview)
    implementation(libs.androidx.material3)
    implementation(libs.androidx.material3.window.size)


    implementation(libs.androidx.navigation3.ui)


    implementation(libs.androidx.material3.adaptive)
    implementation(libs.androidx.material3.adaptive.layout)
    implementation(libs.androidx.material3.adaptive.navigation)
    implementation(libs.androidx.material3.adaptive.navigation.suite)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.lifecycle.runtime.compose)
    testImplementation(libs.junit)
    androidTestImplementation(libs.androidx.junit)


    // Essential
    implementation(project(":core"))
    implementation(libs.koin.core)
    implementation(libs.koin.compose)
    implementation(libs.koin.compose.viewmodel)
    implementation(libs.koin.compose.viewmodel.navigation)
    implementation(libs.materialKolor)           
    implementation(libs.wavy.slider)             
    implementation(libs.composeIcons.fontAwesome)
    implementation(libs.androidx.core.splashscreen) 
    implementation(libs.aboutLibraries)          
    implementation(libs.aboutLibraries.compose.m3)
    implementation(libs.kotlinx.serialization.json)


    // June
    implementation(libs.maplibre.compose)
    implementation(libs.maplibre.android.opengl)
    implementation(libs.osmdroid)
    implementation(libs.coil.compose)
    implementation(libs.coil.video)
    implementation(libs.telephoto.zoomable.coil)
    implementation(libs.media3.exoplayer)
    implementation(libs.media3.ui)
    implementation(libs.media3.common)
    implementation(libs.androidx.palette)
    implementation(libs.androidx.biometric)
    implementation(libs.androidx.ui.text.google.fonts)
    implementation(libs.hyphen)

    // Play
    "playImplementation"(libs.gms.location)
    "playImplementation"(libs.kotlinx.coroutines.play.services)
    "playImplementation"(libs.play.app.update)
    "playImplementation"(libs.gms.auth)
    "playImplementation"(libs.google.api.services.drive) {
        exclude(group = "org.apache.httpcomponents", module = "httpclient")
        exclude(group = "org.apache.httpcomponents", module = "httpcore")
    }
    "playImplementation"(libs.google.api.client.android) {
        exclude(group = "org.apache.httpcomponents", module = "httpclient")
        exclude(group = "org.apache.httpcomponents", module = "httpcore")
    }
    "playImplementation"(libs.google.http.client.gson) {
        exclude(group = "org.json", module = "json")
        exclude(group = "org.apache.httpcomponents", module = "httpclient")
        exclude(group = "org.apache.httpcomponents", module = "httpcore")
    }
    "playImplementation"(libs.revenuecat.purchases)
    "playImplementation"(libs.revenuecat.purchases.ui)

}
aboutLibraries {
    export.excludeFields.add("generated")
    library {
        duplicationMode = DuplicateMode.MERGE
        duplicationRule = DuplicateRule.SIMPLE
    }
}