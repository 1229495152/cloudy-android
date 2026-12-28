plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.plugin.compose")
}

// 墨水屏定制版（独立立项）：独立 applicationId，可与主力版 / 兼容版同时安装。
// 复用 app 模块的 Compose 源码与资源；EInk.enabled 在运行时提供高对比浅色、静态界面、无封面图等优化。
android {
    namespace = "com.cloudy.music"
    compileSdk = 37

    defaultConfig {
        applicationId = "com.cloudy.music.eink"
        minSdk = 23
        targetSdk = 37
        versionCode = 21
        versionName = "2.1.28-eink"
    }

    buildFeatures {
        compose = true
        buildConfig = true
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    packaging {
        resources.excludes += setOf("META-INF/LICENSE*", "META-INF/NOTICE*")
    }

    signingConfigs {
        create("legacy") {
            storeFile = file("../cloudy-legacy.jks")
            storePassword = "cloudy123"
            keyAlias = "cloudy-legacy"
            keyPassword = "cloudy123"
        }
    }

    buildTypes {
        release {
            signingConfig = signingConfigs.getByName("legacy")
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "../app/proguard-rules.pro",
            )
        }
    }

    sourceSets {
        getByName("main") {
            java.srcDirs("../app/src/main/java")
            kotlin.srcDirs("../app/src/main/java")
            res.srcDirs("../app/src/main/res")
            manifest.srcFile("src/main/AndroidManifest.xml")
        }
    }
}

dependencies {
    val composeBom = platform("androidx.compose:compose-bom:2026.08.00")
    implementation(composeBom)

    implementation("androidx.core:core-ktx:1.19.0")
    implementation("androidx.activity:activity-compose:1.13.0")
    implementation("androidx.lifecycle:lifecycle-runtime-ktx:2.10.0")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.10.0")
    implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.10.0")
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.ui:ui-tooling-preview")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-icons-extended")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.10.2")
    implementation("androidx.media3:media3-exoplayer:1.11.1")
    implementation("com.google.zxing:core:3.5.3")
}
