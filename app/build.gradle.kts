import com.android.build.api.artifact.SingleArtifact
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.Properties
import java.util.zip.ZipFile

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.kotlin.serialization)
    alias(libs.plugins.ksp)
}

// A local release key, from a gitignored keystore.properties. Without it the release build stays unsigned, as
// in CI: the release workflow signs with apksigner in a job that runs no Gradle, so the key never meets the build.
val keystore = rootProject.file("keystore.properties").takeIf { it.exists() }
    ?.let { file -> Properties().apply { file.inputStream().use(::load) } }

// Opt-in modes of the lyrics eval that talk to lrclib.net: record, record-all or live.
val lyricsEval = providers.gradleProperty("lyricsEval").orNull
require(lyricsEval in setOf(null, "record", "record-all", "live")) { "lyricsEval must be record, record-all or live" }

tasks.withType<Test>().configureEach {
    // Read by DependabotConfigTest; outside the module, so Gradle must be told it is an input.
    inputs.file(rootProject.file(".github/dependabot.yml"))
    // Read by NetworkSecurityConfigTest and BackupRulesTest.
    inputs.files("src/main/AndroidManifest.xml", "src/main/res/xml/network_security_config.xml", "src/main/res/xml/data_extraction_rules.xml")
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
        versionCode = 10
        versionName = "0.9.1"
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
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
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

/**
 * Fails if the release APK still calls Log.v, Log.d or Log.i, which proguard-rules.pro strips. It reads each dex's
 * method references: R8 writes only the ones the code uses, so a listed Log.d means a call survived.
 */
abstract class CheckReleaseLogs : DefaultTask() {
    @get:InputFiles @get:PathSensitive(PathSensitivity.NAME_ONLY) abstract val apkDir: DirectoryProperty
    @get:OutputFile abstract val report: RegularFileProperty

    @TaskAction
    fun verify() {
        val apks = apkDir.asFileTree.matching { include("*.apk") }.files
        val used = apks.flatMap { apk ->
            ZipFile(apk).use { zip ->
                zip.entries().toList().filter { it.name.matches(Regex("classes\\d*\\.dex")) }
                    .flatMap { logMethods(zip.getInputStream(it).readBytes()) }
            }
        }.toSortedSet()
        // Libraries log warnings, so an empty set means the dex reading broke, not that the logs are gone.
        check(used.isNotEmpty()) { "No android.util.Log reference found in $apks; the dex reading is broken" }
        report.get().asFile.writeText("android.util.Log methods in release code: ${used.joinToString()}\n")
        val leaked = used.intersect(setOf("v", "d", "i"))
        check(leaked.isEmpty()) { "Release code still calls Log.${leaked.joinToString(", Log.")}; see proguard-rules.pro" }
    }

    /** The names of the android.util.Log methods one dex file references, from its header's id tables. */
    private fun logMethods(dex: ByteArray): List<String> {
        val b = ByteBuffer.wrap(dex).order(ByteOrder.LITTLE_ENDIAN)
        fun string(i: Int): String {
            var p = b.getInt(b.getInt(0x3C) + 4 * i)
            while (dex[p++] < 0) Unit // skips the ULEB128 length
            var end = p
            while (dex[end] != 0.toByte()) end++
            return String(dex, p, end - p, Charsets.UTF_8)
        }
        val log = (0 until b.getInt(0x40)).indexOfFirst { string(b.getInt(b.getInt(0x44) + 4 * it)) == "Landroid/util/Log;" }
        if (log < 0) return emptyList()
        return (0 until b.getInt(0x58)).map { b.getInt(0x5C) + 8 * it }
            .filter { b.getShort(it).toInt() and 0xFFFF == log }
            .map { string(b.getInt(it + 4)) }
    }
}

androidComponents {
    onVariants(selector().withBuildType("release")) { variant ->
        tasks.register<CheckReleaseLogs>("checkReleaseLogs") {
            apkDir.set(variant.artifacts.get(SingleArtifact.APK))
            report.set(layout.buildDirectory.file("reports/release-logs.txt"))
        }
    }
}
tasks.named { it == "assembleRelease" }.configureEach { dependsOn("checkReleaseLogs") }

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
