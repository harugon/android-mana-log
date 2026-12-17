import java.net.URI
import java.util.Properties

// Kotlin は AGP 9 の内蔵 Kotlin（built-in Kotlin）を使う。
// KGP のバージョンは Compose コンパイラープラグイン（libs.versions.toml の kotlin）に揃う
plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.ksp)
}

// リリース署名：環境変数（GitHub Secrets など）があれば優先し、なければリポジトリ管理の keystore.properties を使う
val keystoreProps = Properties().apply {
    val f = rootProject.file("keystore/keystore.properties")
    if (f.exists()) f.inputStream().use { load(it) }
}
fun signingValue(env: String, key: String): String? = System.getenv(env)?.takeIf { it.isNotBlank() } ?: keystoreProps.getProperty(key)

// 自動アップデートの配信 Worker のベース URL（例: https://<Worker の名前>.<サブドメイン>.workers.dev）。この下の /manalog.json・/manalog.apk を使う。
// CI では Variables の MANALOG_UPDATE_BASE_URL、手元では gradle プロパティ manalog.updateBaseUrl で渡す。
// 空なら自動アップデートは動かず、どこへも通信しない（下の network_security_config）
val updateBaseUrl: String = (providers.gradleProperty("manalog.updateBaseUrl").orNull
    ?: providers.environmentVariable("MANALOG_UPDATE_BASE_URL").orNull ?: "").trim()
val manalogUpdateHost: String = if (updateBaseUrl.isEmpty()) "" else {
    val uri = URI(updateBaseUrl)
    require(uri.scheme == "https" && uri.port == -1 && uri.userInfo == null) { "update base URL must be https without port or user info" }
    val host = uri.host.orEmpty().lowercase()
    require(Regex("^[a-z0-9]([a-z0-9-]*[a-z0-9])?(\\.[a-z0-9]([a-z0-9-]*[a-z0-9])?)+$").matches(host)) { "invalid update host: $host" }
    host
}

// ローカル設定を優先し、なければ CI の環境変数を使う。空ならクラッシュ報告しない
val localProps = Properties().apply {
    val f = rootProject.file("local.properties")
    if (f.exists()) f.inputStream().use { load(it) }
}
val sentryDsn = (localProps.getProperty("sentry.dsn") ?: providers.environmentVariable("SENTRY_DSN").orNull ?: "").trim()
val sentryDsnHost = if (sentryDsn.isEmpty()) "" else {
    val uri = URI(sentryDsn)
    val host = uri.host.orEmpty().lowercase()
    require(uri.scheme == "https" && uri.port == -1 && Regex("^[a-z0-9]([a-z0-9-]*[a-z0-9])?(\\.[a-z0-9]([a-z0-9-]*[a-z0-9])?)+$").matches(host)) {
        "Sentry DSN must use https and a valid host without a port"
    }
    host
}
fun buildConfigString(value: String): String = "\"" + value.replace("\\", "\\\\").replace("\"", "\\\"").replace("\n", "\\n").replace("\r", "\\r") + "\""

/**
 * 通信してよい宛先を、配信コントローラーと Sentry のホストに絞る（network_security_config.xml を作る）。
 *
 * base-config の信頼する証明書を空にするので、ほかの宛先との暗号化通信（HTTPS）はすべて失敗する。
 * 暗号化しない通信（HTTP）も許さない。ML Kit などのライブラリが INTERNET 権限で送ろうとしても届かない。
 * どちらの設定もないビルドでは、どこへも通信できない。
 */
abstract class UpdateNetworkConfigTask : DefaultTask() {
    @get:Input abstract val updateHost: Property<String>
    @get:Input abstract val sentryHost: Property<String>
    @get:OutputDirectory abstract val outputDir: DirectoryProperty

    @TaskAction
    fun write() {
        val dir = outputDir.get().asFile.resolve("xml")
        dir.mkdirs()
        val domains = listOf(updateHost.get(), sentryHost.get()).filter { it.isNotEmpty() }.distinct().joinToString("") { host -> """
    <!-- 設定されたホストだけ、端末に入っている証明書を信頼する -->
    <domain-config cleartextTrafficPermitted="false">
        <domain includeSubdomains="false">$host</domain>
        <trust-anchors>
            <certificates src="system" />
        </trust-anchors>
    </domain-config>""" }
        dir.resolve("network_security_config.xml").writeText(
            """<?xml version="1.0" encoding="utf-8"?>
<!-- app/build.gradle.kts の UpdateNetworkConfigTask が作る（手で直さない） -->
<network-security-config>
    <!-- ほかの宛先は信頼する証明書がないので、暗号化通信がすべて失敗する -->
    <base-config cleartextTrafficPermitted="false">
        <trust-anchors />
    </base-config>$domains
</network-security-config>
"""
        )
    }
}

// CI ではビルド番号とタグからバージョンを決める（例：タグ v1.2.0 → versionName 1.2.0）
val ciVersionCode = System.getenv("VERSION_CODE")?.toIntOrNull()
val ciVersionName = System.getenv("VERSION_NAME")?.takeIf { it.isNotBlank() }

android {
    namespace = "com.harugon.manalog"
    // Compose 1.13 以降は Android 17 のマイナー SDK（37.1）でのコンパイルが必要
    compileSdk {
        version = release(37) {
            minorApiLevel = 1
        }
    }

    defaultConfig {
        applicationId = "com.harugon.manalog.app"
        minSdk = 37
        targetSdk = 37
        versionCode = ciVersionCode ?: 1
        versionName = ciVersionName ?: "1.0.0"
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
        buildConfigField("String", "UPDATE_BASE_URL", buildConfigString(updateBaseUrl))
        buildConfigField("String", "SENTRY_DSN", buildConfigString(sentryDsn))
        // 配信 Worker の APP_MAP に登録したアプリ ID（/manalog.json・/manalog.apk の manalog）
        buildConfigField("String", "UPDATE_APP_ID", "\"manalog\"")
    }

    signingConfigs {
        create("release") {
            val storePath = signingValue("RELEASE_STORE_FILE", "storeFile")
            if (storePath != null) {
                storeFile = rootProject.file(storePath)
                storePassword = signingValue("RELEASE_STORE_PASSWORD", "storePassword")
                keyAlias = signingValue("RELEASE_KEY_ALIAS", "keyAlias")
                keyPassword = signingValue("RELEASE_KEY_PASSWORD", "keyPassword")
            }
        }
    }

    buildTypes {
        release {
            signingConfig = signingConfigs.getByName("release").takeIf { it.storeFile?.exists() == true }
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
        }
        debug {
            applicationIdSuffix = ".debug"
            versionNameSuffix = "-debug"
            // debug ビルド（単体テスト含む）には配信 URL を入れない。入れると起動時に WorkManager を触り、
            // WorkManager を自前で初期化するテストが落ちる（MANALOG_UPDATE_BASE_URL を設定したとき）
            buildConfigField("String", "UPDATE_BASE_URL", "\"\"")
            // 単体・画面テストでも Sentry を初期化しない
            buildConfigField("String", "SENTRY_DSN", "\"\"")
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    buildFeatures {
        compose = true
        // 自動アップデートの設定（UPDATE_BASE_URL など）
        buildConfig = true
    }
    sourceSets {
        // マイグレーションテスト（Robolectric）で Room のスキーマ（app/schemas）を読むため debug のアセットに含める。
        // release には含まれない
        getByName("debug").assets.srcDirs(files("$projectDir/schemas"))
    }
    testOptions {
        unitTests.isReturnDefaultValues = true
        unitTests.isIncludeAndroidResources = true
        unitTests.all {
            // 画面検証用のスクリーンショット出力先
            it.systemProperty("manalog.screenshotDir", layout.buildDirectory.dir("screenshots").get().asFile.absolutePath)
            it.maxHeapSize = "3g"
            // RobolectricでComposeの描画結果（RenderNode）を取得するため
            it.systemProperty("robolectric.pixelCopyRenderMode", "hardware")
        }
    }
}

androidComponents {
    onVariants { variant ->
        val task = tasks.register<UpdateNetworkConfigTask>("generate${variant.name.replaceFirstChar { it.uppercase() }}NetworkConfig") {
            updateHost.set(manalogUpdateHost)
            sentryHost.set(if (variant.buildType == "debug") "" else sentryDsnHost)
        }
        variant.sources.res?.addGeneratedSourceDirectory(task, UpdateNetworkConfigTask::outputDir)
    }
}

kotlin {
    compilerOptions {
        jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17)
        // Material 3 Expressive（形・動き・波形プログレスなど）の API をアプリ全体で使う
        optIn.add("androidx.compose.material3.ExperimentalMaterial3ExpressiveApi")
    }
}

ksp {
    arg("room.schemaLocation", "$projectDir/schemas")
    arg("room.generateKotlin", "true")
}

dependencies {
    implementation(libs.sentry.android)
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.lifecycle.process)
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.ui.graphics)
    implementation(libs.androidx.compose.ui.tooling.preview)
    implementation(libs.androidx.compose.material3)
    implementation(libs.androidx.compose.material3.adaptive.navigation.suite)
    implementation(libs.androidx.compose.material.icons.extended)
    implementation(libs.androidx.navigation.compose)
    implementation(libs.androidx.room.runtime)
    implementation(libs.androidx.room.ktx)
    ksp(libs.androidx.room.compiler)
    implementation(libs.androidx.work.runtime.ktx)
    implementation(libs.androidx.datastore.preferences)
    implementation(libs.kotlinx.coroutines.android)
    // 自動アップデート（配信コントローラーの URL を渡したビルドだけで動く）
    implementation(project(":updater"))
    // 端末内 Gemini Nano（ML Kit GenAI Prompt API）。1.0.0（正式版）は Kotlin 2.0 以上で使える
    implementation(libs.mlkit.genai.prompt)
    debugImplementation(libs.androidx.compose.ui.tooling)
    debugImplementation(libs.androidx.compose.ui.test.manifest)

    testImplementation(libs.junit)
    testImplementation(libs.kotlinx.coroutines.test)
    testImplementation(libs.robolectric)
    // Android 17 で削除された内部APIを参照しない版を明示
    testImplementation(libs.androidx.test.espresso.core)
    testImplementation(libs.androidx.test.core)
    testImplementation(libs.androidx.work.testing)
    testImplementation(libs.androidx.room.testing)
    testImplementation(platform(libs.androidx.compose.bom))
    testImplementation(libs.androidx.compose.ui.test.junit4)
}
