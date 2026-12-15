plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

android {
    namespace = "com.elminerogris.agente"
    compileSdk = 34

    defaultConfig {
        applicationId = "com.grissystems.minergris"
        minSdk = 24
        targetSdk = 34
        versionCode = System.getenv("AUTO_VERSION_CODE")?.toIntOrNull() ?: 5
        versionName = System.getenv("AUTO_VERSION_NAME") ?: "1.4"
    }

    buildFeatures {
        buildConfig = true
    }

    flavorDimensions += "distribucion"
    productFlavors {
        create("play") {
            dimension = "distribucion"
            buildConfigField("boolean", "ES_GOOGLE_PLAY", "true")
        }
        create("direct") {
            dimension = "distribucion"
            buildConfigField("boolean", "ES_GOOGLE_PLAY", "false")
        }
    }

    signingConfigs {
        create("release") {
            val ksFile = listOf("keystore.jks", "grissystems-upload.jks")
                .map(::file)
                .firstOrNull { it.exists() }
            if (ksFile != null) {
                storeFile = ksFile
                storePassword = System.getenv("KEYSTORE_PASSWORD") ?: ""
                keyAlias = System.getenv("KEY_ALIAS") ?: "elminerogris"
                keyPassword = System.getenv("KEY_PASSWORD") ?: ""
            }
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
            signingConfig = signingConfigs.getByName("release")
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions { jvmTarget = "17" }
}

dependencies {
    implementation("androidx.core:core-ktx:1.13.1")
    implementation("androidx.appcompat:appcompat:1.7.0")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.8.1")
    implementation("com.squareup.okhttp3:okhttp:4.12.0")
    implementation("androidx.work:work-runtime-ktx:2.9.1")
}
