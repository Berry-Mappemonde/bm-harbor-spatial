plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.compose.compiler)
    alias(libs.plugins.kotlin.serialization)
}

// Release signing reads ONLY these environment variables. No keystore, password or signed properties file
// is ever committed (see .gitignore). A release build fails if one is missing; it never falls back to debug signing.
val releaseSigningEnvVars = listOf(
    "ANDROID_KEYSTORE_PATH",
    "ANDROID_KEYSTORE_PASSWORD",
    "ANDROID_KEY_ALIAS",
    "ANDROID_KEY_PASSWORD",
)
fun signingEnv(name: String): String? = System.getenv(name)?.takeIf { it.isNotBlank() }

android {
    namespace = "org.berrymappemonde.harborspatial"
    compileSdk = 35

    defaultConfig {
        applicationId = "org.berrymappemonde.harborspatial"
        minSdk = 26
        targetSdk = 35
        versionCode = 1
        versionName = "0.1.0"
        ndk { abiFilters.add("arm64-v8a") }
    }

    signingConfigs {
        create("release") {
            signingEnv("ANDROID_KEYSTORE_PATH")?.let { storeFile = file(it) }
            storePassword = signingEnv("ANDROID_KEYSTORE_PASSWORD")
            keyAlias = signingEnv("ANDROID_KEY_ALIAS")
            keyPassword = signingEnv("ANDROID_KEY_PASSWORD")
        }
    }

    buildTypes {
        release {
            signingConfig = signingConfigs.getByName("release")
            isMinifyEnabled = false
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_11
        targetCompatibility = JavaVersion.VERSION_11
    }
    kotlinOptions { jvmTarget = "11" }
    buildFeatures { compose = true }
    sourceSets["main"].assets.srcDir("../../shared/evidence_lab")
    sourceSets["test"].resources.srcDir("../../shared/evidence_lab")
    testOptions { unitTests.isReturnDefaultValues = true }
}

dependencies {
    // PICO Spatial SDK 6.3.4 (same set as the official WelcomeSpace sample)
    implementation(platform(libs.spatial.bom))
    implementation(libs.spatial.core)
    implementation(libs.spatial.foundation)
    implementation(libs.spatial.tracking)
    implementation(libs.spatial.sense)
    implementation(libs.spatial.ui.foundation)
    implementation(libs.spatial.ui.platform)
    implementation(libs.spatial.ui.design)

    implementation(libs.androidx.core.ktx)
    implementation(libs.lifecycle.runtime.ktx)
    implementation(libs.lifecycle.runtime.compose)
    implementation(libs.activity.compose)
    implementation(libs.androidx.annotation)
    implementation(libs.androidx.appcompat)
    implementation(libs.kotlinx.serialization.json)

    testImplementation(libs.junit)
}

// Fail clearly, before any release task runs, when a signing variable is missing or the keystore file does not exist.
val verifyReleaseSigning by tasks.registering {
    group = "verification"
    description = "Checks the release signing environment variables (no debug-signing fallback)."
    doLast {
        val missing = releaseSigningEnvVars.filter { signingEnv(it) == null }
        if (missing.isNotEmpty()) {
            throw GradleException(
                "Release signing is not configured: missing environment variable(s) ${missing.joinToString(", ")}. " +
                    "Set all of ${releaseSigningEnvVars.joinToString(", ")} (keystore kept outside Git). " +
                    "Refusing to build a release APK; there is no fallback to debug signing."
            )
        }
        val store = file(signingEnv("ANDROID_KEYSTORE_PATH")!!)
        if (!store.isFile) {
            throw GradleException("Release signing: ANDROID_KEYSTORE_PATH does not point to an existing file.")
        }
    }
}
tasks.matching { it.name == "preReleaseBuild" }.configureEach { dependsOn(verifyReleaseSigning) }

// Same exclusions as the WelcomeSpace sample: the PICO UI artifacts ship their own Compose UI/foundation.
configurations.all {
    resolutionStrategy {
        exclude("androidx.compose.ui", "ui")
        exclude("androidx.compose.ui", "ui-graphics")
        exclude("androidx.compose.ui", "ui-text")
        exclude("androidx.compose.foundation", "foundation")
    }
}
