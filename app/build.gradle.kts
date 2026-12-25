import java.util.Properties

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.ksp)
}

android {
    // Lists the translated languages for Android 13+ per-app language settings.
    androidResources {
        generateLocaleConfig = true
        // Dlora's 13 languages; the browser module brings ~20 more that the rest of the app has no text for.
        localeFilters += listOf("en", "ar", "de", "es", "fr", "hi", "in", "ja", "pt-rBR", "ru", "tr", "vi", "zh-rCN")
    }
    namespace = "com.amitdevstudio.dlora"
    compileSdk {
        version = release(37) { minorApiLevel = 1 }
    }

    defaultConfig {
        applicationId = "com.amitdevstudio.dlora"
        minSdk = 24
        targetSdk = 36
        versionCode = 7
        versionName = "0.2.5"
        // F-Droid builds (-Pfdroid) leave updates to F-Droid.
        buildConfigField("boolean", "SELF_UPDATE", (!project.hasProperty("fdroid")).toString())
    }

    // full: GitHub / F-Droid build with every feature. play: Google Play build without the permissions Play restricts.
    flavorDimensions += "store"
    productFlavors {
        create("full") {
            dimension = "store"
            buildConfigField("boolean", "PLAY", "false")
        }
        create("play") {
            dimension = "store"
            buildConfigField("boolean", "PLAY", "true")
            buildConfigField("boolean", "SELF_UPDATE", "false")
        }
    }

    // No Google-encrypted dependency list in the APK: F-Droid rejects it.
    dependenciesInfo {
        includeInApk = false
        includeInBundle = false
    }

    val keystoreProps = Properties().apply {
        val f = rootProject.file("keystore.properties")
        if (f.exists()) f.inputStream().use { load(it) }
    }
    signingConfigs {
        if (keystoreProps.getProperty("storeFile") != null) {
            create("release") {
                storeFile = rootProject.file(keystoreProps.getProperty("storeFile"))
                storePassword = keystoreProps.getProperty("storePassword")
                keyAlias = keystoreProps.getProperty("keyAlias")
                keyPassword = keystoreProps.getProperty("keyPassword")
            }
        }
    }

    buildTypes {
        release {
            signingConfig = signingConfigs.findByName("release")
            // ./gradlew -PsideBySide ...: a copy that installs next to the Play one, for checks on a phone that runs it.
            if (project.hasProperty("sideBySide")) applicationIdSuffix = ".check"
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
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

    // One APK per CPU type (libtorrent's native code is most of the size) plus a universal one.
    splits {
        abi {
            // Per-ABI APKs for GitHub/F-Droid; a Play bundle splits by itself and cannot be built with them on.
            isEnable = gradle.startParameter.taskNames.none { it.contains("bundle", ignoreCase = true) }
            reset()
            include("arm64-v8a", "armeabi-v7a", "x86_64")
            isUniversalApk = true
        }
    }

    packaging {
        resources.excludes += setOf("/META-INF/{AL2.0,LGPL2.1}", "META-INF/versions/9/OSGI-INF/MANIFEST.MF")
    }
}

kotlin { jvmToolchain(17) }

ksp {
    arg("room.generateKotlin", "true")
    // Exported schemas let migrations be checked, so an update never wipes the download list.
    arg("room.schemaLocation", "$projectDir/schemas")
}

dependencies {
    implementation(project(":engine"))
    implementation(project(":browser"))

    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.lifecycle.process)
    implementation(platform(libs.compose.bom))
    implementation(libs.compose.ui)
    implementation(libs.compose.material3)
    implementation(libs.compose.icons)
    implementation(libs.compose.ui.tooling.preview)
    implementation(libs.coroutines.android)
    implementation(libs.room.runtime)
    implementation(libs.room.ktx)
    ksp(libs.room.compiler)
    implementation(libs.okhttp)
    implementation(libs.okhttp.doh)
    // Separate cookie profile for incognito tabs.
    implementation(libs.webkit)
    // Unpacking 7z and tar archives after download.
    implementation(libs.commons.compress)
    implementation(libs.xz)
    // Joins separate audio and video and turns .ts into .mp4 without re-encoding.
    implementation(libs.media3.transformer)
    implementation(libs.media3.exoplayer)
    // Built-in player: play downloads and stream found media (HLS/DASH too).
    implementation(libs.media3.ui)
    implementation(libs.media3.exoplayer.hls)
    implementation(libs.media3.exoplayer.dash)
    // Torrents: libtorrent through libtorrent4j (MIT); native code for phones (arm) and emulators (x86_64).
    implementation(libs.libtorrent4j)
    implementation(libs.libtorrent4j.arm64)
    implementation(libs.libtorrent4j.arm)
    implementation(libs.libtorrent4j.x64)
    // QR codes: scan a link with the camera, read one from a picture, show a link as a code.
    implementation(libs.zxing.embedded)
    // ftp:// and ftps:// downloads.
    implementation(libs.commons.net)

    debugImplementation(libs.compose.ui.tooling)

    testImplementation(libs.junit)
    // Android's own org.json is a stub on the JVM; the real one lets parsers be unit-tested.
    testImplementation("org.json:json:20250517")
}
