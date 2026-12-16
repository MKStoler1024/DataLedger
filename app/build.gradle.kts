plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
}

android {
    namespace = "com.dataledger.app"
    // Compose 1.13 的 ui-android AAR 要求 minCompileSdk=37 / minCompileMinorSdk=1
    // （knowledge-base/09-Sample-Apps/PrismGallery 实证，2026-11-23）
    compileSdk = 37
    compileSdkMinor = 2

    defaultConfig {
        applicationId = "com.dataledger.app"
        // 底线：Android 9（Pie，API 28）
        minSdk = 28
        targetSdk = 37
        versionCode = 7
        versionName = "0.4.4"
        vectorDrawables { useSupportLibrary = true }
    }

    signingConfigs {
        // 发布签名从环境变量读取（密钥不入库）：本机 tools/signing.properties → 环境变量；CI → GitHub Secrets
        create("release") {
            val ksPath = System.getenv("DATALEDGER_KEYSTORE").orEmpty()
            if (ksPath.isNotBlank() && file(ksPath).exists()) {
                storeFile = file(ksPath)
                storePassword = System.getenv("DATALEDGER_KEYSTORE_PASSWORD")
                keyAlias = System.getenv("DATALEDGER_KEY_ALIAS")
                keyPassword = System.getenv("DATALEDGER_KEY_PASSWORD")
            }
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = false
            if (System.getenv("DATALEDGER_KEYSTORE").orEmpty().isNotBlank()) {
                signingConfig = signingConfigs.getByName("release")
            }
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    buildFeatures { compose = true }

    packaging {
        resources.excludes += "/META-INF/{AL2.0,LGPL2.1}"
    }
}

dependencies {
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.navigation.compose)
    // 短信接收器只入队，AI 解析交给 WorkManager 后台 Worker（避免广播超时 ANR）
    implementation(libs.androidx.work.runtime.ktx)

    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.ui.graphics)
    implementation(libs.androidx.compose.ui.tooling.preview)
    implementation(libs.androidx.compose.foundation)
    implementation(libs.androidx.compose.material3)
    // V3：图标依赖显式声明
    implementation(libs.androidx.compose.material.icons.extended)

    debugImplementation(libs.androidx.compose.ui.tooling)

    testImplementation(libs.junit)
}
