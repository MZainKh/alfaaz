import java.util.Properties

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.kotlin.serialization)
    alias(libs.plugins.ksp)
}

// The release key: from the ALFAAZ_KEYSTORE* environment variables in the release workflow, otherwise
// from a gitignored keystore.properties. Without either the release build stays unsigned.
val keystore = providers.environmentVariable("ALFAAZ_KEYSTORE").orNull?.let { path ->
    Properties().apply {
        setProperty("storeFile", path)
        setProperty("storePassword", providers.environmentVariable("ALFAAZ_KEYSTORE_PASSWORD").get())
        setProperty("keyAlias", providers.environmentVariable("ALFAAZ_KEY_ALIAS").get())
        setProperty("keyPassword", providers.environmentVariable("ALFAAZ_KEY_PASSWORD").get())
    }
} ?: rootProject.file("keystore.properties").takeIf { it.exists() }
    ?.let { file -> Properties().apply { file.inputStream().use(::load) } }

// Opt-in modes of the lyrics eval that talk to lrclib.net: record, record-all or live.
val lyricsEval = providers.gradleProperty("lyricsEval").orNull
require(lyricsEval in setOf(null, "record", "record-all", "live")) { "lyricsEval must be record, record-all or live" }

tasks.withType<Test>().configureEach {
    if (lyricsEval != null) {
        systemProperty("alfaaz.lyricsEval", lyricsEval)
        filter.includeTestsMatching("*.LyricsEvalTest")
        doNotTrackState("talks to lrclib.net")
    }
}

android {
    namespace = "io.github.mzainkh.alfaaz"
    // 37.1 is required by the AndroidX libraries in use; targetSdk stays at 36.
    compileSdk {
        version = release(37) { minorApiLevel = 1 }
    }

    defaultConfig {
        applicationId = "io.github.mzainkh.alfaaz"
        minSdk = 26
        targetSdk = 36
        versionCode = 9
        versionName = "0.9.0"
    }

    signingConfigs {
        keystore?.let { props ->
            create("release") {
                storeFile = rootProject.file(props.getProperty("storeFile"))
                storePassword = props.getProperty("storePassword")
                keyAlias = props.getProperty("keyAlias")
                keyPassword = props.getProperty("keyPassword")
            }
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"))
            signingConfig = signingConfigs.findByName("release")
        }
        // A package of its own, so a development build sits beside the published app on one phone.
        debug {
            applicationIdSuffix = ".debug"
            versionNameSuffix = "-debug"
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    // Lists English, Urdu and Arabic for Android 13+'s per-app language setting; see res/resources.properties.
    androidResources { generateLocaleConfig = true }

    // The dependency list Google encrypts for Play; outside Play it is unreadable weight.
    dependenciesInfo {
        includeInApk = false
        includeInBundle = false
    }

    buildFeatures {
        compose = true
        buildConfig = true
    }

    // The card tests draw with Android's own graphics, which needs the app's resources.
    testOptions { unitTests { isIncludeAndroidResources = true } }
}

// Room writes each database version's schema here, to keep a record for writing migrations. The migration
// test relies on Room's own check of the migrated database against the current entities.
ksp { arg("room.schemaLocation", "$projectDir/schemas") }

dependencies {
    implementation(libs.androidx.core)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(platform(libs.compose.bom))
    implementation(libs.compose.material3)
    implementation(libs.androidx.palette)
    implementation(libs.material.kolor)
    implementation(libs.room.runtime)
    ksp(libs.room.compiler)
    implementation(libs.retrofit)
    implementation(libs.retrofit.serialization)
    implementation(libs.okhttp)
    implementation(libs.serialization.json)
    implementation(libs.coroutines.android)

    testImplementation(libs.junit)
    testImplementation(libs.coroutines.test)
    testImplementation(libs.okhttp.mockwebserver)
    testImplementation(libs.robolectric)
}
