import java.util.Properties

plugins {
    alias(libs.plugins.android.application)
}

// Social sign-in keys. google-services.json comes from the Firebase console; the Facebook App ID and
// Client Token go in local.properties (not committed). Without them the app still builds, and each
// sign-in button explains what is missing.
if (file("google-services.json").exists()) {
    apply(plugin = "com.google.gms.google-services")
}
val localProps = Properties().apply {
    rootProject.file("local.properties").takeIf { it.exists() }?.inputStream()?.use { load(it) }
}
val facebookAppId: String = localProps.getProperty("facebook.appId", "").trim()
val facebookClientToken: String = localProps.getProperty("facebook.clientToken", "").trim()

android {
    namespace = "com.example.notekeeper"
    compileSdk {
        version = release(37)
    }

    defaultConfig {
        applicationId = "com.example.notekeeper"
        minSdk = 27
        targetSdk = 37
        versionCode = 1
        versionName = "1.0"

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"

        buildConfigField("String", "FACEBOOK_APP_ID", "\"$facebookAppId\"")
        resValue("string", "facebook_app_id", facebookAppId)
        resValue("string", "facebook_client_token", facebookClientToken)
        // Used by the Facebook browser login redirect (fb<APP_ID>://authorize).
        manifestPlaceholders["facebookScheme"] = "fb${facebookAppId.ifEmpty { "0" }}"
    }

    buildFeatures {
        buildConfig = true
        resValues = true
    }

    buildTypes {
        release {
            optimization {
                enable = false
            }
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_11
        targetCompatibility = JavaVersion.VERSION_11
    }
}

dependencies {
    implementation("androidx.core:core-ktx:1.13.1")
    implementation("androidx.appcompat:appcompat:1.7.0")
    implementation("com.google.android.material:material:1.12.0")
    implementation("androidx.recyclerview:recyclerview:1.3.2")
    implementation("androidx.fragment:fragment-ktx:1.8.5")
    // Fingerprint / face sign-in (BiometricPrompt)
    implementation("androidx.biometric:biometric:1.1.0")

    // Lab 7: coroutines + lifecycleScope
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.7.3")
    implementation("androidx.lifecycle:lifecycle-runtime-ktx:2.6.2")
    implementation("androidx.lifecycle:lifecycle-viewmodel-ktx:2.6.2")

    // Week 12: REST API. Retrofit makes the requests over OkHttp; Moshi turns JSON into Kotlin objects.
    implementation("com.squareup.retrofit2:retrofit:2.11.0")
    implementation("com.squareup.retrofit2:converter-moshi:2.11.0")
    implementation("com.squareup.okhttp3:okhttp:4.12.0")
    implementation("com.squareup.moshi:moshi-kotlin:1.15.1")

    // Social sign-in: Firebase Auth for all three providers
    implementation(platform("com.google.firebase:firebase-bom:34.19.0"))
    implementation("com.google.firebase:firebase-auth")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-play-services:1.7.3")
    // Google: Credential Manager + Google ID token
    implementation("androidx.credentials:credentials:1.6.0")
    implementation("androidx.credentials:credentials-play-services-auth:1.6.0")
    implementation("com.google.android.libraries.identity.googleid:googleid:1.1.1")
    // Facebook: Login SDK gives the access token that Firebase exchanges
    implementation("com.facebook.android:facebook-login:19.0.1")

    // Testing
    testImplementation("junit:junit:4.13.2")
    testImplementation("com.squareup.okhttp3:mockwebserver:4.12.0")
    testImplementation("org.jetbrains.kotlinx:kotlinx-coroutines-test:1.7.3")
    androidTestImplementation("androidx.test.ext:junit:1.2.1")
    androidTestImplementation("androidx.test:rules:1.6.1")
    androidTestImplementation("androidx.test.espresso:espresso-core:3.6.1")
    androidTestImplementation("androidx.test.espresso:espresso-contrib:3.6.1")
}