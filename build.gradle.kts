import java.util.Properties

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
}

val localProps = Properties().apply {
    val f = rootProject.file("local.properties")
    if (f.exists()) f.inputStream().use { load(it) }
}
val clashKey: String = localProps.getProperty("CLASH_API_KEY") ?: System.getenv("CLASH_API_KEY") ?: ""
val releaseKeystore: String? = System.getenv("KEYSTORE_PATH")?.takeIf { it.isNotBlank() }
val releaseStorePassword: String? = System.getenv("KEYSTORE_PASSWORD")?.takeIf { it.isNotBlank() }
val releaseKeyAlias: String? = System.getenv("KEY_ALIAS")?.takeIf { it.isNotBlank() }
val releaseKeyPassword: String? = System.getenv("KEY_PASSWORD")?.takeIf { it.isNotBlank() }

android {
    namespace = "com.example.clashapp"
    compileSdk = 35

    defaultConfig {
        applicationId = "com.example.clashapp"
        minSdk = 24
        targetSdk = 35
        // the release workflow passes these in; local builds fall back to the defaults
        versionCode = System.getenv("VERSION_CODE")?.toIntOrNull() ?: 13
        versionName = System.getenv("VERSION_NAME") ?: "13.0"
        buildConfigField("String", "CLASH_API_KEY", "\"$clashKey\"")
    }

    // Release signing must always use the permanent release key, never the debug key.
    signingConfigs {
        create("release") {
            if (releaseKeystore != null) storeFile = file(releaseKeystore)
            storePassword = releaseStorePassword
            keyAlias = releaseKeyAlias
            keyPassword = releaseKeyPassword
        }
    }

    buildTypes {
        getByName("debug") {
            // run like a release build (the debuggable flag makes apps noticeably slower and heavier)
            isDebuggable = false
        }
        getByName("release") {
            isMinifyEnabled = false
            signingConfig = signingConfigs.getByName("release")
        }
    }

    buildFeatures {
        compose = true
        buildConfig = true
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions { jvmTarget = "17" }
}

// Validate only when release packaging is requested. Debug builds and IDE syncs do not
// require release credentials.
val verifyReleaseConfig = tasks.register("verifyReleaseConfig") {
    doLast {
        check(clashKey.isNotBlank()) {
            "CLASH_API_KEY is missing. Set the GitHub Actions secret or local.properties value."
        }
        check(releaseKeystore != null && file(releaseKeystore).isFile) {
            "KEYSTORE_PATH must point to the decoded release keystore."
        }
        check(releaseStorePassword != null && releaseKeyAlias != null && releaseKeyPassword != null) {
            "KEYSTORE_PASSWORD, KEY_ALIAS, and KEY_PASSWORD must all be configured."
        }
    }
}
tasks.configureEach {
    if (name == "packageRelease" || name == "packageReleaseBundle") {
        dependsOn(verifyReleaseConfig)
    }
}

dependencies {
    implementation(platform("androidx.compose:compose-bom:2024.12.01"))
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.activity:activity-compose:1.9.3")
    implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.8.7")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.8.7")
    implementation("androidx.work:work-runtime-ktx:2.9.1")
    implementation("androidx.core:core-ktx:1.13.1")
    implementation("com.squareup.retrofit2:retrofit:2.11.0")
    implementation("com.squareup.retrofit2:converter-gson:2.11.0")
    implementation("com.squareup.okhttp3:okhttp:4.12.0")
    implementation("io.coil-kt:coil-compose:2.7.0")
}
