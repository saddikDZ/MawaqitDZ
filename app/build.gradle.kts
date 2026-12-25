plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
}

android {
    namespace = "dz.beziousoft.mawaqit"
    compileSdk = 36
    defaultConfig {
        applicationId = "dz.beziousoft.mawaqit"
        minSdk = 26
        targetSdk = 36
        versionCode = 12
        versionName = "0.12"
    }
    signingConfigs {
        // مفتاح تجريبي ثابت: يسمح بتحديث النسخة التجريبية دون حذفها. لا يُستعمل للنشر.
        getByName("debug") {
            storeFile = file("test.keystore")
            storePassword = "android"
            keyAlias = "test"
            keyPassword = "android"
        }
        // مفتاح النشر لا يُحفظ في المستودع: يأتي من GitHub Secrets.
        val releaseStore = System.getenv("RELEASE_STORE_FILE")
        if (!releaseStore.isNullOrEmpty()) {
            create("release") {
                storeFile = file(releaseStore)
                storePassword = System.getenv("RELEASE_PASSWORD")
                keyAlias = "upload"
                keyPassword = System.getenv("RELEASE_PASSWORD")
            }
        }
    }
    buildTypes {
        release { signingConfig = signingConfigs.findByName("release") }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions { jvmTarget = "17" }
    buildFeatures { compose = true }
}

dependencies {
    implementation(platform("androidx.compose:compose-bom:2025.06.01"))
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.foundation:foundation")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.activity:activity-compose:1.10.1")
    implementation("androidx.core:core-ktx:1.16.0")
    testImplementation("junit:junit:4.13.2")
}
