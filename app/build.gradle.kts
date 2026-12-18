plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.ksp)
}

android {
    namespace = "app.sift.sms"
    compileSdk = 36

    defaultConfig {
        applicationId = "com.vstechlabs.sift" // Play Store ID (code package stays app.sift.sms)
        minSdk = 26
        targetSdk = 36
        versionCode = 62
        versionName = "1.10.0"
        // Keep library UI text only in English (+ Malayalam for the planned translation); drops ~80 unused languages.
        @Suppress("DEPRECATION")
        resourceConfigurations += listOf("en", "ml")
    }

    signingConfigs {
        // Fixed development key from the DEV_KEYSTORE_BASE64 repo secret, so every CI build can be
        // installed as an update over the previous one. Falls back to the default debug key if absent.
        System.getenv("DEV_KEYSTORE")?.let { path ->
            getByName("debug") {
                storeFile = file(path)
                storePassword = "siftdev123"
                keyAlias = "sift"
                keyPassword = "siftdev123"
            }
        }
        create("release") {
            System.getenv("SIGNING_STORE_FILE")?.let { storeFile = file(it) }
            storePassword = System.getenv("SIGNING_STORE_PASSWORD")
            keyAlias = System.getenv("SIGNING_KEY_ALIAS")
            keyPassword = System.getenv("SIGNING_KEY_PASSWORD")
        }
    }

    buildTypes {
        release {
            if (System.getenv("SIGNING_STORE_FILE") != null) signingConfig = signingConfigs.getByName("release")
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions { jvmTarget = "17" }
    buildFeatures { compose = true }
}

dependencies {
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.profileinstaller) // installs the startup (baseline) profile below
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.activity.compose)
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.ui)
    implementation(libs.androidx.ui.tooling.preview)
    implementation(libs.androidx.material3)
    implementation(libs.androidx.material.icons.extended)
    implementation(libs.androidx.navigation.compose)
    implementation(libs.androidx.room.runtime)
    implementation(libs.androidx.room.ktx)
    ksp(libs.androidx.room.compiler)
    implementation(libs.androidx.work.runtime.ktx)
    implementation(libs.androidx.biometric)
    // biometric 1.1.0 pulls fragment 1.2.5, whose FragmentActivity rejects the large request codes used by
    // Activity Result APIs (crash: "Can only use lower 16 bits for requestCode"). Force a current version.
    implementation(libs.androidx.fragment.ktx)
    debugImplementation(libs.androidx.ui.tooling)
    testImplementation(libs.junit)
}
