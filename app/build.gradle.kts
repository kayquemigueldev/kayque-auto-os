plugins {
    alias(libs.plugins.android.application)
}

android {
    namespace = "dev.kayquemiguel.autoos"
    compileSdk {
        version = release(37)
    }

    defaultConfig {
        applicationId = "dev.kayquemiguel.autoos"
        minSdk = 23
        targetSdk = 37
        versionCode = 7
        versionName = "2.0.0-rc6"

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

    buildTypes {
        release {
            optimization {
                // Pilot: scoped R8 optimization caused Kotlin linkage errors in OkHttp
                // when loading map tiles on API 27. Re-enable only after signed APK acceptance.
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
    implementation(libs.activity.ktx)
    implementation(libs.appcompat)
    implementation(libs.constraintlayout)
    implementation(libs.material)
    implementation("com.google.zxing:core:3.5.3")
    implementation("com.squareup.okhttp3:okhttp:4.12.0")
    testImplementation(libs.junit)
    androidTestImplementation(libs.espresso.core)
    androidTestImplementation(libs.ext.junit)
}