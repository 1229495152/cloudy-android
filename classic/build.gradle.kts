plugins {
    id("com.android.application")
}

android {
    namespace = "com.cloudy.music.classic"
    compileSdk = 37

    defaultConfig {
        applicationId = "com.cloudy.music.classic"
        minSdk = 19
        targetSdk = 30
        versionCode = 1
        versionName = "1.0-classic"
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    lint {
        abortOnError = false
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
            isMinifyEnabled = false
        }
    }
}

dependencies {
}
