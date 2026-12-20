plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
    kotlin("plugin.serialization")
}

android {
    namespace = "com.bhojnify.android"
    compileSdk = 35

    defaultConfig {
        applicationId = "com.bhojnify.android"
        minSdk = 26
        targetSdk = 35
        versionCode = 2
        versionName = "1.1.0"

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
        vectorDrawables {
            useSupportLibrary = true
        }
    }

    signingConfigs {
        create("release") {
            val keystorePath = project.findProperty("BHOJNIFY_RELEASE_KEYSTORE") as? String
                ?: System.getenv("BHOJNIFY_RELEASE_KEYSTORE")
            val keystorePassword = project.findProperty("BHOJNIFY_RELEASE_KEYSTORE_PASSWORD") as? String
                ?: System.getenv("BHOJNIFY_RELEASE_KEYSTORE_PASSWORD")
            val keyAlias = project.findProperty("BHOJNIFY_RELEASE_KEY_ALIAS") as? String
                ?: System.getenv("BHOJNIFY_RELEASE_KEY_ALIAS")
            val keyPassword = project.findProperty("BHOJNIFY_RELEASE_KEY_PASSWORD") as? String
                ?: System.getenv("BHOJNIFY_RELEASE_KEY_PASSWORD")

            if (keystorePath != null && file(keystorePath).exists()) {
                storeFile = file(keystorePath)
                storePassword = keystorePassword
                this.keyAlias = keyAlias
                this.keyPassword = keyPassword
            }
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            signingConfig = signingConfigs.getByName("release")
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_21
        targetCompatibility = JavaVersion.VERSION_21
    }

    kotlinOptions {
        jvmTarget = "21"
    }

    buildFeatures {
        compose = true
    }
}

gradle.taskGraph.whenReady {
    if (allTasks.any { it.path.contains("assembleRelease") || it.path.contains("bundleRelease") }) {
        val required = listOf(
            "BHOJNIFY_RELEASE_KEYSTORE", "BHOJNIFY_RELEASE_KEYSTORE_PASSWORD",
            "BHOJNIFY_RELEASE_KEY_ALIAS", "BHOJNIFY_RELEASE_KEY_PASSWORD"
        )
        val missing = required.filter { (project.findProperty(it) as? String).isNullOrBlank() && System.getenv(it).isNullOrBlank() }
        if (missing.isNotEmpty()) error("Release signing properties are missing: ${missing.joinToString()}")
    }
}

dependencies {
    implementation(project(":bhojnify-core"))

    // AndroidX & Jetpack Compose
    implementation("androidx.core:core-ktx:1.15.0")
    implementation("androidx.core:core-splashscreen:1.0.1")
    implementation("androidx.profileinstaller:profileinstaller:1.4.1")
    implementation("androidx.lifecycle:lifecycle-runtime-ktx:2.8.7")
    implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.8.7")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.8.7")
    implementation("androidx.activity:activity-compose:1.10.1")
    implementation("androidx.work:work-runtime-ktx:2.10.0")
    implementation("androidx.biometric:biometric:1.1.0")
    implementation("androidx.fragment:fragment-ktx:1.8.6")

    // Compose BOM & UI
    val composeBom = platform("androidx.compose:compose-bom:2025.02.00")
    implementation(composeBom)
    androidTestImplementation(composeBom)

    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.ui:ui-graphics")
    implementation("androidx.compose.ui:ui-tooling-preview")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material3:material3-window-size-class")
    implementation("androidx.compose.material:material-icons-extended")
    implementation("androidx.navigation:navigation-compose:2.8.8")

    // Coil for Image Loading
    implementation("io.coil-kt:coil-compose:2.7.0")

    // Coroutines & Serialization
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.10.1")
    implementation("org.jetbrains.kotlinx:kotlinx-serialization-json:1.8.0")

    debugImplementation("androidx.compose.ui:ui-tooling")
    debugImplementation("androidx.compose.ui:ui-test-manifest")
}
