plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.plugin.compose")
}

android {
    namespace = "com.fanhua.camera"
    // SoftGlass / NexioUI 与 Compose 1.13 的 AAR 元数据要求 compileSdk ≥ 37.1
    compileSdk {
        version = release(37) {
            minorApiLevel = 1
        }
    }
    buildToolsVersion = "37.0.0"

    defaultConfig {
        applicationId = "com.fanhua.camera"
        minSdk = 26
        targetSdk = 34
        versionCode = 45
        versionName = "0.2.0-beta"
        vectorDrawables {
            useSupportLibrary = true
        }
        // 必须显式列出 zh-rCN：只写 "zh" 会让 AAPT 过滤掉 values-zh-rCN，
        // 导致简体设备找不到精确匹配而回退到 zh-rTW（显示繁体）。
        resourceConfigurations += listOf(
            "zh", "zh-rCN", "zh-rTW", "en", "ja", "ko", "es", "fr", "de", "ru"
        )
    }

    signingConfigs {
        create("release") {
            storeFile = rootProject.file("signing/fanhua-release.p12")
            // 口令不硬编码：CI 从 secrets 注入，本地回落默认值保证构建可用
            storePassword = System.getenv("SIGNING_STORE_PASSWORD")?.takeIf { it.isNotBlank() } ?: "fanhua2026"
            keyAlias = System.getenv("SIGNING_KEY_ALIAS")?.takeIf { it.isNotBlank() } ?: "fanhua"
            keyPassword = System.getenv("SIGNING_KEY_PASSWORD")?.takeIf { it.isNotBlank() } ?: "fanhua2026"
        }
    }

    buildTypes {
        debug {
            // 与正式包并存：调试包使用独立 applicationId，便于和已安装的 release 版同时调试
            applicationIdSuffix = ".debug"
            versionNameSuffix = "-debug"
        }
        release {
            // 开启 R8 代码压缩与资源压缩：可去掉未使用的 Compose / CameraX 代码路径，
            // 显著缩小 APK 体积。
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
            signingConfig = signingConfigs.getByName("release")
            ndk {
                abiFilters += listOf("arm64-v8a")
            }
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    buildFeatures {
        compose = true
    }

    packaging {
        resources {
            excludes += "/META-INF/{AL2.0,LGPL2.1}"
            excludes += "/META-INF/DEPENDENCIES"
            excludes += "/META-INF/INDEX.LIST"
        }
    }

    testOptions {
        unitTests.isReturnDefaultValues = true
    }

    lint {
        abortOnError = false
        checkReleaseBuilds = false
    }
}

dependencies {
    val cameraxVersion = "1.4.2"

    implementation("androidx.core:core-ktx:1.13.1")
    implementation("androidx.appcompat:appcompat:1.7.0")
    implementation("androidx.activity:activity-compose:1.9.2")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.8.6")
    implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.8.6")

    // Compose 1.13（与 SoftGlass / NexioUI 的编译基线一致）
    val composeVersion = "1.13.0"
    implementation("androidx.compose.ui:ui:$composeVersion")
    implementation("androidx.compose.ui:ui-graphics:$composeVersion")
    implementation("androidx.compose.ui:ui-tooling-preview:$composeVersion")
    implementation("androidx.compose.foundation:foundation:$composeVersion")
    implementation("androidx.compose.material3:material3:1.5.0")
    implementation("androidx.compose.animation:animation:$composeVersion")
    debugImplementation("androidx.compose.ui:ui-tooling:$composeVersion")

    implementation("androidx.camera:camera-core:$cameraxVersion")
    implementation("androidx.camera:camera-camera2:$cameraxVersion")
    implementation("androidx.camera:camera-lifecycle:$cameraxVersion")
    implementation("androidx.camera:camera-video:$cameraxVersion")
    implementation("androidx.camera:camera-view:$cameraxVersion")
    implementation("androidx.camera:camera-effects:$cameraxVersion")

    implementation("com.google.mlkit:face-detection:16.1.7")

    implementation("androidx.datastore:datastore-preferences:1.1.1")
    implementation("androidx.exifinterface:exifinterface:1.3.7")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.8.1")

    implementation("org.tensorflow:tensorflow-lite:2.16.1")

    // 液态玻璃：SoftGlass 负责采样 / G2 连续圆角 / 模糊折射着色器，NexioUI 提供 HyperOS 风格玻璃控件
    implementation("com.github.HaoZai000.SoftGlass:softglass:0.1.12")
    implementation("com.github.HaoZai000.NexioUI:nexioui:0.2.2")
    testImplementation("junit:junit:4.13.2")
    // 单元测试里 Android 的 org.json 是桩实现，需用真实实现替换
    testImplementation("org.json:json:20240303")
}
