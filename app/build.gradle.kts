plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}
android {
    namespace = "com.ezflexz.browser"
    compileSdk = 35
    defaultConfig {
        applicationId = "com.ezflexz.browser"
        minSdk = 23
        targetSdk = 35
        versionCode = 31
        versionName = "1.2.23"
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions { jvmTarget = "17" }
    packaging {
        resources {
            excludes += "META-INF/versions/9/OSGI-INF/MANIFEST.MF"
        }
    }
}
dependencies {
    implementation("androidx.core:core-splashscreen:1.0.1")
    implementation("androidx.webkit:webkit:1.15.0")
    implementation("androidx.biometric:biometric:1.1.0")
    implementation("org.bouncycastle:bcprov-jdk18on:1.83")
}
// Build audit refresh: rebuild the current default-branch source for APK verification.


// Optional stable CI debug signing. Each repository must have its own Android signing key in Actions Secrets.
val persistentDebugStoreFile = System.getenv("ANDROID_KEYSTORE_PATH")
val persistentDebugStorePassword = System.getenv("ANDROID_KEYSTORE_PASSWORD")
val persistentDebugKeyAlias = System.getenv("ANDROID_KEY_ALIAS")
val persistentDebugKeyPassword = System.getenv("ANDROID_KEY_PASSWORD")
val hasPersistentDebugSigning = !persistentDebugStoreFile.isNullOrBlank() &&
    !persistentDebugStorePassword.isNullOrBlank() &&
    !persistentDebugKeyAlias.isNullOrBlank() &&
    !persistentDebugKeyPassword.isNullOrBlank() &&
    file(persistentDebugStoreFile!!).isFile

android {
    if (hasPersistentDebugSigning) {
        signingConfigs.create("persistentDebug") {
            storeFile = file(persistentDebugStoreFile!!)
            storePassword = persistentDebugStorePassword
            keyAlias = persistentDebugKeyAlias
            keyPassword = persistentDebugKeyPassword
        }
        buildTypes.getByName("debug").signingConfig = signingConfigs.getByName("persistentDebug")
    }
}
