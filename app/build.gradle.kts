plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

android {
    namespace = "com.intelectus.app"
    compileSdk = 35

    defaultConfig {
        applicationId = "com.intelectus.app"
        minSdk = 26
        targetSdk = 35
        versionCode = 2
        versionName = "1.1"
    }

    // Chave de assinatura fixa: assim cada nova versão instala por cima da anterior
    // sem perder suas configurações.
    signingConfigs {
        create("intelectus") {
            storeFile = file("intelectus.jks")
            storePassword = "intelectus123"
            keyAlias = "intelectus"
            keyPassword = "intelectus123"
        }
    }

    buildTypes {
        getByName("release") {
            isMinifyEnabled = false
            signingConfig = signingConfigs.getByName("intelectus")
        }
        getByName("debug") {
            signingConfig = signingConfigs.getByName("intelectus")
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    kotlinOptions {
        jvmTarget = "17"
    }

    lint {
        checkReleaseBuilds = false
        abortOnError = false
    }
}
