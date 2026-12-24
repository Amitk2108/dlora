// Dlora's web browser: Lightning Browser 5.1.0 (github.com/anthonycr/Lightning-Browser, commit b64255c),
// licensed under the Mozilla Public License 2.0 (see LICENSE in this folder). Changes for Dlora: see README.md.
plugins {
    alias(libs.plugins.android.library)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.kotlin.serialization)
    alias(libs.plugins.ksp)
    id("com.anthonycr.plugins.mezzanine") version "2.5.0"
}

android {
    namespace = "acr.browser.lightning"
    compileSdk {
        version = release(37) { minorApiLevel = 1 }
    }
    defaultConfig {
        minSdk = 24
        vectorDrawables.useSupportLibrary = true
        buildConfigField("boolean", "FULL_VERSION", "true")
        consumerProguardFiles("consumer-rules.pro")
    }
    buildFeatures {
        viewBinding = true
        buildConfig = true
        compose = true
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    lint { abortOnError = false }
}

kotlin { jvmToolchain(17) }

// Turns the start page, bookmark page and page scripts into Kotlin readers at build time.
mezzanine {
    files = files(
        "src/main/html/list.html",
        "src/main/html/bookmarks.html",
        "src/main/html/homepage.html",
        "src/main/js/InvertPage.js",
        "src/main/js/TextReflow.js",
        "src/main/js/ThemeColor.js",
    )
}

dependencies {
    val dagger = "2.61"
    val datastore = "1.3.0"
    val coil = "3.6.3"
    val appcompat = "1.8.0"
    val mezzanine = "2.5.0"
    implementation(platform(libs.compose.bom))
    implementation("androidx.activity:activity-compose:1.13.0")
    // Dlora's WebActivity extends Lightning's BrowserActivity, an AppCompatActivity.
    api("androidx.appcompat:appcompat:$appcompat")
    implementation("androidx.appcompat:appcompat-resources:$appcompat")
    implementation("androidx.compose.material3:material3")
    implementation(libs.compose.icons)
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.ui:ui-tooling-preview")
    implementation("androidx.compose.foundation:foundation")
    implementation("androidx.core:core-ktx:1.19.1")
    implementation("androidx.datastore:datastore:$datastore")
    implementation("androidx.datastore:datastore-preferences:$datastore")
    implementation("androidx.fragment:fragment:1.9.1")
    implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.11.1")
    implementation("androidx.palette:palette:1.1.0")
    implementation("androidx.webkit:webkit:1.18.0")
    implementation("com.anthonycr.mezzanine:core:$mezzanine")
    implementation("com.google.android.material:material:1.14.0")
    implementation("com.google.dagger:dagger:$dagger")
    implementation("com.guolindev.permissionx:permissionx:1.8.1")
    implementation(libs.okhttp)
    implementation("io.coil-kt.coil3:coil-compose:$coil")
    implementation("io.coil-kt.coil3:coil-network-okhttp:$coil")
    implementation("javax.inject:javax.inject:1")
    implementation(libs.coroutines.android)
    implementation("org.jetbrains.kotlinx:kotlinx-serialization-json:1.13.0")
    implementation("org.jsoup:jsoup:1.24.1")
    ksp("com.anthonycr.mezzanine:processor:$mezzanine")
    ksp("com.google.dagger:dagger-compiler:$dagger")
}
