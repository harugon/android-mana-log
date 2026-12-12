plugins {
    alias(libs.plugins.android.library)
    alias(libs.plugins.kotlin.serialization)
}

android {
    namespace = "com.harugon.updater"
    // 組み込むアプリが Android 17 のマイナー SDK 37.1 でコンパイルしていても使えるよう、37.1 に合わせる
    // （37.2 の API は使っていない。ライブラリの compileSdk はアプリ以下にする必要がある）
    compileSdk {
        version = release(37) {
            minorApiLevel = 1
        }
    }

    defaultConfig {
        // 仕様書 7.1 の例に合わせ API 26 から使えるようにする（組み込むアプリの minSdk がこれ以上なら可）
        minSdk = 26
        consumerProguardFiles("consumer-rules.pro")
    }

    // 組み込むアプリが Java 11 のバイトコードでビルドしていても使えるよう、11 に合わせる
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_11
        targetCompatibility = JavaVersion.VERSION_11
    }

    testOptions {
        unitTests.isReturnDefaultValues = true
    }
}

dependencies {
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.datastore.preferences)
    api(libs.androidx.work.runtime.ktx)
    api(libs.kotlinx.coroutines.android)
    implementation(libs.kotlinx.serialization.json)

    testImplementation(libs.junit)
    testImplementation(libs.kotlinx.coroutines.test)
}
