import java.util.Properties

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
}

val releaseVersion = Properties().apply {
    rootProject.file("version.properties").inputStream().use { load(it) }
}
val releaseName = releaseVersion.getProperty("versionName").orEmpty()
val releaseCode = releaseVersion.getProperty("versionCode")?.toIntOrNull()
require(releaseName.matches(Regex("[0-9]+[.][0-9]+[.][0-9]+")) && releaseCode != null && releaseCode in 1..2_100_000_000) {
    "Set a valid versionName and versionCode in version.properties."
}

val signingNames = mapOf(
    "storeFile" to "LETTERPRESS_STORE_FILE",
    "storePassword" to "LETTERPRESS_STORE_PASSWORD",
    "keyAlias" to "LETTERPRESS_KEY_ALIAS",
    "keyPassword" to "LETTERPRESS_KEY_PASSWORD",
)
val environmentSigning = signingNames.mapValues { (_, env) -> providers.environmentVariable(env).orNull }
val signingValues = if (environmentSigning.values.any { it != null }) {
    environmentSigning
} else {
    val local = Properties().apply {
        rootProject.file("keystore.properties").takeIf { it.isFile }?.inputStream()?.use { load(it) }
    }
    signingNames.mapValues { (name, _) -> local.getProperty(name) }
}
val missingSigning = signingNames.keys.filter { signingValues[it].isNullOrBlank() }
val releaseKeyFile = signingValues["storeFile"]?.takeIf { it.isNotBlank() }?.let { rootProject.file(it) }
val releaseSigningReady = missingSigning.isEmpty() && releaseKeyFile?.isFile == true

android {
    namespace = "com.alkeyboard"
    compileSdk { version = release(37) { minorApiLevel = 1 } }
    buildToolsVersion = "36.0.0"

    defaultConfig {
        applicationId = "com.alkeyboard"
        minSdk = 29
        targetSdk = 37
        versionCode = releaseCode!!
        versionName = releaseName
        // ML Kit Translate ships native code for four ABIs, about 60 MB in all. Every current Samsung phone is arm64.
        ndk { abiFilters += "arm64-v8a" }
    }

    signingConfigs {
        if (releaseSigningReady) {
            create("release") {
                storeFile = releaseKeyFile
                storePassword = signingValues["storePassword"]
                keyAlias = signingValues["keyAlias"]
                keyPassword = signingValues["keyPassword"]
            }
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            signingConfigs.findByName("release")?.let { signingConfig = it }
            // Lets a release build sit beside the debug install for testing: -PidSuffix=.r8check
            providers.gradleProperty("idSuffix").orNull?.let { applicationIdSuffix = it }
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    buildFeatures {
        compose = true
        buildConfig = true
    }

    testOptions {
        unitTests {
            isIncludeAndroidResources = true
        }
    }

    lint {
        abortOnError = true
        warningsAsErrors = false
    }
}

// Release tasks must not quietly produce an unsigned artifact. Debug builds need no release key.
val requireReleaseSigning = tasks.register("requireReleaseSigning") {
    doLast {
        check(missingSigning.isEmpty()) {
            "Release signing is incomplete. Set ${missingSigning.joinToString()} in keystore.properties or the release environment."
        }
        check(releaseSigningReady) { "Release keystore not found. Check storeFile without exposing the key or passwords." }
    }
}
tasks.matching { it.name in setOf("preReleaseBuild", "assembleRelease", "packageRelease", "bundleRelease", "signReleaseBundle") }
    .configureEach { dependsOn(requireReleaseSigning) }

dependencies {
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.ui.graphics)
    implementation(libs.androidx.compose.foundation)
    implementation(libs.androidx.compose.material3)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.lifecycle.runtime)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.lifecycle.viewmodel)
    implementation(libs.androidx.savedstate)
    implementation(libs.androidx.datastore.preferences)
    implementation(libs.androidx.emoji2.emojipicker)
    implementation(libs.mlkit.translate)
    implementation(libs.mlkit.language.id)
    implementation(libs.kotlinx.coroutines.android)

    constraints {
        // ML Kit asks for OkHttp 3.0.0, which has known certificate validation flaws (GHSA-3cqm-mf7h-prrj, GHSA-4hc2-jh7r-wrc3).
        implementation(libs.okhttp) { because("fixes known certificate validation advisories in the version ML Kit requests") }
    }

    debugImplementation(libs.androidx.compose.ui.tooling)
    debugImplementation(libs.androidx.compose.ui.test.manifest)

    testImplementation(platform(libs.androidx.compose.bom))
    testImplementation(libs.junit)
    testImplementation(libs.robolectric)
    testImplementation(libs.androidx.test.core)
    testImplementation(libs.androidx.test.ext.junit)
    testImplementation(libs.androidx.compose.ui.test.junit4)
    testImplementation(libs.kotlinx.coroutines.test)
}
