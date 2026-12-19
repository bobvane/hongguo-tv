plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
}

android {
    namespace = "com.bobvane.hongguotv"
    compileSdk = 35

    defaultConfig {
        applicationId = "com.bobvane.hongguotv"
        minSdk = 21
        targetSdk = 34
        versionCode = (System.getenv("VERSION_CODE") ?: "1").toInt()
        // tag 形如 v0.3.1：去掉前导 v，manifest 里就是 0.3.1（系统「应用信息」显示干净）
        versionName = (System.getenv("VERSION_NAME") ?: "0.1.0").removePrefix("v")
        ndk {
            // 三种 ABI 打进同一个通用 APK：arm64-v8a（新手机/新盒子）、armeabi-v7a（Z1000 Pro 等 32 位老电视）、x86_64（模拟器）
            abiFilters += listOf("armeabi-v7a", "arm64-v8a", "x86_64")
        }
    }

    signingConfigs {
        create("release") {
            // 固定发布签名：优先环境变量；否则用仓库内 keystore/（个人自用项目，保证每次覆盖安装同签名）
            val envKs = System.getenv("KEYSTORE_PATH")
            val repoKs = rootProject.file("keystore/hongguo-tv-release.jks")
            val ks = when {
                envKs != null && File(envKs).exists() -> File(envKs)
                repoKs.exists() -> repoKs
                else -> null
            }
            if (ks != null) {
                storeFile = ks
                storePassword = System.getenv("KS_PASSWORD") ?: "CQgXKZG2mpBKCMMQ"
                keyAlias = System.getenv("KEY_ALIAS") ?: "hongguotv"
                keyPassword = System.getenv("KEY_PASSWORD") ?: "CQgXKZG2mpBKCMMQ"
            }
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = false
            signingConfig = signingConfigs.getByName("release")
        }
    }

    lint {
        // release 构建不跑 lint 检查（避免 CI 拉 lint 依赖，之前因镜像 502 导致发布失败）
        checkReleaseBuilds = false
        abortOnError = false
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    buildFeatures {
        compose = true
        buildConfig = true
    }
    packaging {
        resources {
            excludes += setOf("/META-INF/{AL2.0,LGPL2.1}", "META-INF/*.kotlin_module")
        }
    }
}

kotlin {
    compilerOptions {
        jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17)
    }
}

dependencies {
    implementation(files("libs/openhongguo-core.aar"))

    implementation("androidx.core:core-ktx:1.13.1")
    implementation("androidx.activity:activity-compose:1.9.3")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.8.7")
    implementation(platform("androidx.compose:compose-bom:2024.10.01"))
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.foundation:foundation")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.ui:ui-tooling-preview")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.9.0")
    implementation("io.coil-kt:coil-compose:2.7.0")
    implementation("androidx.media3:media3-exoplayer:1.4.1")
    implementation("androidx.media3:media3-ui:1.4.1")

    debugImplementation("androidx.compose.ui:ui-tooling")
}
