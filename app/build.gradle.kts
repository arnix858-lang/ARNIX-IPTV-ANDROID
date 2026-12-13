plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

android {
    namespace = "com.arnix.iptv"
    compileSdk = 35

    defaultConfig {
        applicationId = "com.arnix.iptv"
        minSdk = 23
        targetSdk = 35
        versionCode = 3
        versionName = "1.1.0"
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    kotlinOptions {
        jvmTarget = "17"
    }
}

dependencies {
    implementation("androidx.core:core-ktx:1.15.0")
    implementation("androidx.appcompat:appcompat:1.7.0")
    implementation("androidx.media3:media3-exoplayer:1.5.1")
    implementation("androidx.media3:media3-exoplayer-hls:1.5.1")
    implementation("androidx.media3:media3-ui:1.5.1")
}

// The release key is supplied securely by GitHub Actions; never commit it to the repository.
val releaseKeystore = file("release-key.jks")
if (releaseKeystore.exists()) {
    android.signingConfigs.create("release") {
        storeFile = releaseKeystore
        storePassword = System.getenv("ANDROID_KEYSTORE_PASSWORD") ?: ""
        keyAlias = System.getenv("ANDROID_KEY_ALIAS") ?: ""
        keyPassword = System.getenv("ANDROID_KEY_PASSWORD") ?: ""
    }
    android.buildTypes.getByName("release").signingConfig = android.signingConfigs.getByName("release")
}
