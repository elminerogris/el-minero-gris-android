plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

android {
    namespace = "com.elminerogris.agente"
    compileSdk = 36

    defaultConfig {
        applicationId = "com.grissystems.minergris"
        minSdk = 24
        targetSdk = 36
        versionCode = System.getenv("AUTO_VERSION_CODE")?.toIntOrNull() ?: 5
        versionName = System.getenv("AUTO_VERSION_NAME") ?: "1.4"
    }

    buildFeatures {
        buildConfig = true
        compose = true
    }

    composeOptions {
        kotlinCompilerExtensionVersion = "1.5.14"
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
    val composeBom = platform("androidx.compose:compose-bom:2024.06.00")
    implementation(composeBom)
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.ui:ui-graphics")
    implementation("androidx.compose.foundation:foundation")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.activity:activity-compose:1.9.0")
}
